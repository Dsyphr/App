package io.github.dsyphr

import android.content.Context
import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.TranslationOutput
import io.github.dsyphr.translation.android.BatchProgress
import io.github.dsyphr.translation.android.IndicTranslationManager

/**
 * Chat-facing translation facade.
 *
 * The heavy lifting lives in `:translation-core` (tokenizer + ONNX engine) and
 * `:translation-android` (model download/state).  All entry points suspend and
 * run off the caller's (main) thread.
 */
class TranslationManager private constructor(context: Context) : TranslationProvider {

    companion object {
        @Volatile
        private var instance: TranslationManager? = null

        fun getInstance(context: Context): TranslationManager = instance ?: synchronized(this) {
            instance ?: TranslationManager(context.applicationContext).also {
                instance = it
            }
        }
    }

    private val manager = IndicTranslationManager(context.applicationContext)

    val batchProgress: BatchProgress
        get() = manager.batchProgress.value

    override fun batchProgressFlow() = manager.batchProgress

    override suspend fun translate(text: String, from: TranslationLanguage, to: TranslationLanguage): Result<String> =
        manager.translate(text, from, to)

    override suspend fun translateWithConfidence(
        text: String,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): Result<TranslationOutput> = manager.translateWithConfidence(text, from, to)

    override suspend fun translateBatchWithConfidence(
        texts: List<String>,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): List<Result<TranslationOutput>> = manager.translateBatchWithConfidence(texts, from, to)

    override val stats get() = manager.stats

    /**
     * Translate a list sequentially, preserving order.  Intended for the chat
     * list: cache hits are instant and progress is exposed through
     * [batchProgressFlow].
     */
    override suspend fun translateBatch(
        texts: List<String>,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): List<Result<String>> = manager.translateBatch(texts, from, to)

    /**
     * Download/load both directions needed for [language]: reading uses
     * en→indic and sending uses indic→en. English needs no model.
     */
    suspend fun prepareForLanguage(language: TranslationLanguage) {
        if (language == TranslationLanguage.ENGLISH) return
        manager.prepare(TranslationLanguage.ENGLISH, language)
        manager.prepare(language, TranslationLanguage.ENGLISH)
    }

    override fun modelState() = manager.modelState

    override fun hasInstalledModels() = manager.hasInstalledModels()

    override fun modelVersion() = manager.modelVersion()

    fun isReady(language: TranslationLanguage): Boolean = language == TranslationLanguage.ENGLISH ||
        (
            manager.isReady(TranslationDirection.EN_INDIC) &&
                manager.isReady(TranslationDirection.INDIC_EN)
            )

    suspend fun deleteAllModels() {
        manager.deleteAll()
    }

    fun close() {
        manager.close()
    }
}
