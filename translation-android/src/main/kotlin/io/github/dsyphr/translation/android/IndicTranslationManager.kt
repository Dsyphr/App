package io.github.dsyphr.translation.android

import android.content.Context
import io.github.dsyphr.translation.IndicTransEngine
import io.github.dsyphr.translation.TranslationCache
import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationLanguage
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
    private val repository = ModelRepository(context, manifestAsset)
    private val xlit = XlitRepository(context, intraOpThreads)
    private val cache = TranslationCache()
    private val engines = HashMap<TranslationDirection, IndicTransEngine>()
    private val engineMutex = Mutex()
    private val translationMutex = Mutex()

    private val _batchProgress = MutableStateFlow(BatchProgress(0, 0, false))
    val batchProgress: StateFlow<BatchProgress> = _batchProgress.asStateFlow()

    val modelState: StateFlow<Map<TranslationDirection, ModelDownloadState>> = repository.state

    /** Download and load whatever the pair needs. Runs off the main thread. */
    suspend fun prepare(from: TranslationLanguage, to: TranslationLanguage) {
        withContext(Dispatchers.IO) {
            directionsFor(from, to).forEach { direction -> engineFor(direction) }
        }
    }

    suspend fun translate(text: String, from: TranslationLanguage, to: TranslationLanguage): Result<String> =
        withContext(Dispatchers.Default) {
            translationMutex.withLock {
                translateInternal(text, from, to)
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
    ): List<Result<String>> = withContext(Dispatchers.Default) {
        if (texts.isEmpty()) return@withContext emptyList()

        translationMutex.withLock {
            val results = ArrayList<Result<String>>(texts.size)
            _batchProgress.value = BatchProgress(0, texts.size, true)
            try {
                texts.forEachIndexed { index, text ->
                    currentCoroutineContext().ensureActive()
                    results += translateInternal(text, from, to)
                    _batchProgress.value = BatchProgress(index + 1, texts.size, true)
                }
            } finally {
                _batchProgress.value = BatchProgress(results.size, texts.size, false)
            }
            results
        }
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
    ): Result<String> = runCatching {
        if (text.isBlank() || from == to) return@runCatching text

        cache.get(from.flores, to.flores, text)?.let { return@runCatching it }

        // Romanized Indic input is converted to native script before the model
        // sees it. The cache key stays the original text, and the stored
        // message/eng_body are never modified.
        val input = if (from == TranslationLanguage.ENGLISH) text else xlit.prepare(text, from)

        val translated = when {
            from == TranslationLanguage.ENGLISH -> {
                val engine = engineFor(TranslationDirection.EN_INDIC)
                engine.translate(input, from.flores, to.flores)
            }

            to == TranslationLanguage.ENGLISH -> {
                val engine = engineFor(TranslationDirection.INDIC_EN)
                engine.translate(input, from.flores, to.flores)
            }

            else -> {
                // The app stores an English pivot; for indic→indic, pivot too.
                val english = translateInternal(input, from, TranslationLanguage.ENGLISH).getOrThrow()
                translateInternal(english, TranslationLanguage.ENGLISH, to).getOrThrow()
            }
        }

        if (translated.isNotBlank()) cache.put(from.flores, to.flores, text, translated)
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
