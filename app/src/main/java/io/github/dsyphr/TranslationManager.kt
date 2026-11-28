package io.github.dsyphr

import android.content.Context
import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.BatchProgress
import io.github.dsyphr.translation.android.IndicTranslationManager

/**
 * Chat-facing translation facade.
 *
 * The heavy lifting lives in `:translation-core` (tokenizer + ONNX engine) and
 * `:translation-android` (model download/state).  All entry points suspend and
 * run off the caller's (main) thread.
 */
class TranslationManager private constructor(context: Context) {

    companion object {
        @Volatile
        private var INSTANCE: TranslationManager? = null

        fun getInstance(context: Context): TranslationManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TranslationManager(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }

    private val manager = IndicTranslationManager(context.applicationContext)

    val batchProgress: BatchProgress
        get() = manager.batchProgress.value

    fun batchProgressFlow() = manager.batchProgress

    suspend fun translate(
        text: String,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): Result<String> = manager.translate(text, from, to)

    suspend fun translateHindiToEnglish(text: String): Result<String> =
        translate(text, TranslationLanguage.HINDI, TranslationLanguage.ENGLISH)

    suspend fun translateEnglishToHindi(text: String): Result<String> =
        translate(text, TranslationLanguage.ENGLISH, TranslationLanguage.HINDI)

    suspend fun translateBengaliToEnglish(text: String): Result<String> =
        translate(text, TranslationLanguage.BENGALI, TranslationLanguage.ENGLISH)

    suspend fun translateEnglishToBengali(text: String): Result<String> =
        translate(text, TranslationLanguage.ENGLISH, TranslationLanguage.BENGALI)

    /**
     * Translate a list sequentially, preserving order.  Intended for the chat
     * list: cache hits are instant and progress is exposed through
     * [batchProgressFlow].
     */
    suspend fun translateBatch(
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

    fun modelState() = manager.modelState

    fun isReady(language: TranslationLanguage): Boolean =
        language == TranslationLanguage.ENGLISH ||
            (manager.isReady(TranslationDirection.EN_INDIC) &&
                manager.isReady(TranslationDirection.INDIC_EN))

    suspend fun deleteAllModels() {
        manager.deleteAll()
    }

    fun close() {
        manager.close()
    }
}
