package io.github.dsyphr

import android.content.Context
import io.github.dsyphr.screens.chat.AppLanguage
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.BatchProgress
import io.github.dsyphr.translation.android.IndicTranslationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

    suspend fun translateHindiToEnglish(text: String): Result<String> =
        translate(text, TranslationLanguage.HINDI, TranslationLanguage.ENGLISH)

    suspend fun translateEnglishToHindi(text: String): Result<String> =
        translate(text, TranslationLanguage.ENGLISH, TranslationLanguage.HINDI)

    suspend fun translateBengaliToEnglish(text: String): Result<String> =
        translate(text, TranslationLanguage.BENGALI, TranslationLanguage.ENGLISH)

    suspend fun translateEnglishToBengali(text: String): Result<String> =
        translate(text, TranslationLanguage.ENGLISH, TranslationLanguage.BENGALI)

    private suspend fun translate(
        text: String,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): Result<String> = manager.translate(text, from, to)

    /**
     * Translate a list sequentially, preserving order.  Intended for the chat
     * list: cache hits are instant and progress is exposed through
     * [batchProgressFlow].
     */
    suspend fun translateBatch(
        texts: List<String>,
        from: AppLanguage,
        to: AppLanguage,
    ): List<Result<String>> = manager.translateBatch(
        texts = texts,
        from = from.toTranslationLanguage(),
        to = to.toTranslationLanguage(),
    )

    /**
     * Download/load the directions needed for [language].  Both directions are
     * needed for a Hindi/Bengali user: reading uses en→indic and sending uses
     * indic→en.
     */
    suspend fun prepareForLanguage(language: AppLanguage) = withContext(Dispatchers.IO) {
        when (language) {
            AppLanguage.HINDI -> {
                manager.prepare(TranslationLanguage.ENGLISH, TranslationLanguage.HINDI)
                manager.prepare(TranslationLanguage.HINDI, TranslationLanguage.ENGLISH)
            }

            AppLanguage.BENGALI -> {
                manager.prepare(TranslationLanguage.ENGLISH, TranslationLanguage.BENGALI)
                manager.prepare(TranslationLanguage.BENGALI, TranslationLanguage.ENGLISH)
            }

            AppLanguage.ENGLISH -> Unit
        }
    }

    fun modelState() = manager.modelState

    fun isReady(language: AppLanguage): Boolean = when (language) {
        AppLanguage.ENGLISH -> true
        AppLanguage.HINDI -> manager.isReady(
            io.github.dsyphr.translation.TranslationDirection.EN_INDIC
        )

        AppLanguage.BENGALI -> manager.isReady(
            io.github.dsyphr.translation.TranslationDirection.EN_INDIC
        )
    }

    suspend fun deleteAllModels() {
        manager.deleteAll()
    }

    fun close() {
        manager.close()
    }
}

private fun AppLanguage.toTranslationLanguage(): TranslationLanguage = when (this) {
    AppLanguage.HINDI -> TranslationLanguage.HINDI
    AppLanguage.BENGALI -> TranslationLanguage.BENGALI
    AppLanguage.ENGLISH -> TranslationLanguage.ENGLISH
}
