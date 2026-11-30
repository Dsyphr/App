package io.github.dsyphr.translation.android

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import io.github.dsyphr.translation.IndicTransEngine
import io.github.dsyphr.translation.TranslationCache
import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.TranslationOutput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Progress for a sequential multi-message translation. */
data class BatchProgress(val completed: Int, val total: Int, val active: Boolean) {
    val fraction: Float get() = if (total <= 0) 0f else completed.toFloat() / total
}

/** Latest on-device translation cost, shown in the debug diagnostics panel. */
data class TranslationStats(
    val count: Long = 0,
    val lastMs: Long = 0,
    val averageMs: Long = 0,
    val lastConfidence: Float = 0f,
    val lastMargin: Float = 0f,
    val heapUsedMb: Long = 0,
    val nativeHeapMb: Long = 0,
    val availableMb: Long = 0,
)

/**
 * High-level translation API used by the chat app and the demo.
 *
 * All model loading and inference runs on [Dispatchers.IO]/[Dispatchers.Default];
 * callers may invoke this from the main thread without blocking the UI.
 * Translating a list is deliberately sequential (one ONNX run at a time) to
 * keep peak memory flat and let the UI report progress.
 */
class IndicTranslationManager(
    context: Context,
    manifestAsset: String = "it2/manifest.json",
    private val intraOpThreads: Int = 2,
) {
    private val appContext = context.applicationContext
    private val repository = ModelRepository(appContext, manifestAsset)
    private val xlit = XlitRepository(appContext, intraOpThreads)
    private val cache = TranslationCache()
    private val engines = HashMap<TranslationDirection, IndicTransEngine>()
    private val engineMutex = Mutex()
    private val translationMutex = Mutex()

    private val _batchProgress = MutableStateFlow(BatchProgress(0, 0, false))
    val batchProgress: StateFlow<BatchProgress> = _batchProgress.asStateFlow()

    private val _stats = MutableStateFlow(TranslationStats())
    val stats: StateFlow<TranslationStats> = _stats.asStateFlow()

    val modelState: StateFlow<Map<TranslationDirection, ModelDownloadState>> = repository.state

    /** Download and load whatever the pair needs. Runs off the main thread. */
    suspend fun prepare(from: TranslationLanguage, to: TranslationLanguage) {
        withContext(Dispatchers.IO) {
            directionsFor(from, to).forEach { direction -> engineFor(direction) }
        }
    }

    suspend fun translate(text: String, from: TranslationLanguage, to: TranslationLanguage): Result<String> =
        translateWithConfidence(text, from, to).map { it.text }

    suspend fun translateWithConfidence(
        text: String,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): Result<TranslationOutput> = withContext(Dispatchers.Default) {
        translationMutex.withLock {
            val started = SystemClock.elapsedRealtime()
            translateInternal(text, from, to).also { result ->
                result.onSuccess { recordStats(it, SystemClock.elapsedRealtime() - started) }
            }
        }
    }

    /**
     * Translate [texts] one at a time, preserving order. Cache hits are
     * returned immediately without touching the model. A failure for one item
     * does not abort the rest.
     */
    suspend fun translateBatch(
        texts: List<String>,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): List<Result<String>> = translateBatchWithConfidence(texts, from, to).map { result -> result.map { it.text } }

    suspend fun translateBatchWithConfidence(
        texts: List<String>,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): List<Result<TranslationOutput>> = withContext(Dispatchers.Default) {
        if (texts.isEmpty()) return@withContext emptyList()

        translationMutex.withLock {
            val results = ArrayList<Result<TranslationOutput>>(texts.size)
            _batchProgress.value = BatchProgress(0, texts.size, true)
            try {
                texts.forEachIndexed { index, text ->
                    currentCoroutineContext().ensureActive()
                    val started = SystemClock.elapsedRealtime()
                    val result = translateInternal(text, from, to)
                    result.onSuccess { recordStats(it, SystemClock.elapsedRealtime() - started) }
                    results += result
                    _batchProgress.value = BatchProgress(index + 1, texts.size, true)
                }
            } finally {
                _batchProgress.value = BatchProgress(results.size, texts.size, false)
            }
            results
        }
    }

    private fun recordStats(output: TranslationOutput, elapsedMs: Long) {
        if (!output.hasSignal) return
        val runtime = Runtime.getRuntime()
        val heapMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val nativeMb = Debug.getNativeHeapAllocatedSize() / (1024 * 1024)
        val manager = appContext.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo()
        manager?.getMemoryInfo(memory)
        val count = _stats.value.count + 1
        val average = if (_stats.value.count == 0L) {
            elapsedMs
        } else {
            (_stats.value.averageMs * _stats.value.count + elapsedMs) / count
        }
        _stats.value = TranslationStats(
            count = count,
            lastMs = elapsedMs,
            averageMs = average,
            lastConfidence = output.confidence,
            lastMargin = output.margin,
            heapUsedMb = heapMb,
            nativeHeapMb = nativeMb,
            availableMb = memory.availMem / (1024 * 1024),
        )
        Log.i(
            "DsyphrPerf",
            "translate ms=$elapsedMs confidence=${"%.3f".format(output.confidence)} " +
                "tokens=${output.tokens} margin=${"%.3f".format(output.margin)} " +
                "heap=${heapMb}MB native=${nativeMb}MB " +
                "available=${memory.availMem / (1024 * 1024)}MB",
        )
    }

    fun isReady(direction: TranslationDirection): Boolean = repository.isReady(direction)

    fun hasInstalledModels(): Boolean = TranslationDirection.entries.all { repository.hasInstalledFiles(it) }

    fun modelVersion(): String = repository.modelVersion()

    fun deleteAll() {
        synchronized(this) {
            engines.values.forEach { runCatching { it.close() } }
            engines.clear()
            xlit.close()
        }
        repository.deleteAll()
    }

    fun close() {
        synchronized(this) {
            engines.values.forEach { runCatching { it.close() } }
            engines.clear()
            xlit.close()
        }
    }

    private suspend fun translateInternal(
        text: String,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): Result<TranslationOutput> = runCatching {
        if (text.isBlank() || from == to) return@runCatching TranslationOutput.certain(text)

        cache.get(from.flores, to.flores, text)?.let { return@runCatching it }

        // Romanized Indic input is converted to native script before the model
        // sees it. The cache key stays the original text, and the stored
        // message/eng_body are never modified.
        val input = if (from == TranslationLanguage.ENGLISH) text else xlit.prepare(text, from)

        val translated = when {
            from == TranslationLanguage.ENGLISH -> {
                val engine = engineFor(TranslationDirection.EN_INDIC)
                engine.translateWithConfidence(input, from.flores, to.flores)
            }

            to == TranslationLanguage.ENGLISH -> {
                val engine = engineFor(TranslationDirection.INDIC_EN)
                engine.translateWithConfidence(input, from.flores, to.flores)
            }

            else -> {
                // The app stores an English pivot; for indic→indic, pivot too.
                val english = translateInternal(input, from, TranslationLanguage.ENGLISH).getOrThrow()
                val final = translateInternal(english.text, TranslationLanguage.ENGLISH, to).getOrThrow()
                TranslationOutput(
                    text = final.text,
                    confidence = minOf(english.confidence, final.confidence),
                    minTokenConfidence = minOf(english.minTokenConfidence, final.minTokenConfidence),
                    margin = minOf(english.margin, final.margin),
                    minMargin = minOf(english.minMargin, final.minMargin),
                    tokens = english.tokens + final.tokens,
                )
            }
        }

        if (translated.text.isNotBlank()) cache.put(from.flores, to.flores, text, translated)
        translated
    }

    private fun directionsFor(from: TranslationLanguage, to: TranslationLanguage): List<TranslationDirection> = when {
        from == to -> emptyList()
        from == TranslationLanguage.ENGLISH -> listOf(TranslationDirection.EN_INDIC)
        to == TranslationLanguage.ENGLISH -> listOf(TranslationDirection.INDIC_EN)
        else -> listOf(TranslationDirection.INDIC_EN, TranslationDirection.EN_INDIC)
    }

    private suspend fun engineFor(direction: TranslationDirection): IndicTransEngine = engineMutex.withLock {
        engines[direction] ?: withContext(Dispatchers.IO) {
            val paths = repository.ensure(direction)
            repository.markLoading(direction)
            try {
                IndicTransEngine(direction, paths, intraOpThreads).also { engine ->
                    synchronized(this@IndicTranslationManager) { engines[direction] = engine }
                    repository.markReady(direction)
                }
            } catch (t: Throwable) {
                repository.markFailed(direction, t.message ?: "Failed to load model")
                throw t
            }
        }
    }
}
