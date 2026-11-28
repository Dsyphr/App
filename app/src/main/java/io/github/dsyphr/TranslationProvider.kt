package io.github.dsyphr

import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.BatchProgress
import io.github.dsyphr.translation.android.ModelDownloadState
import kotlinx.coroutines.flow.StateFlow

/** Presentation-facing translation boundary. */
interface TranslationProvider {
    suspend fun translate(
        text: String,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): Result<String>

    suspend fun translateBatch(
        texts: List<String>,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): List<Result<String>>

    fun batchProgressFlow(): StateFlow<BatchProgress>

    fun modelState(): StateFlow<Map<TranslationDirection, ModelDownloadState>>
}
