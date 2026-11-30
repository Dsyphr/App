package io.github.dsyphr

import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.TranslationOutput
import io.github.dsyphr.translation.android.BatchProgress
import io.github.dsyphr.translation.android.ModelDownloadState
import io.github.dsyphr.translation.android.TranslationStats
import kotlinx.coroutines.flow.StateFlow

/** Presentation-facing translation boundary. */
interface TranslationProvider {
    suspend fun translate(text: String, from: TranslationLanguage, to: TranslationLanguage): Result<String>

    suspend fun translateBatch(
        texts: List<String>,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): List<Result<String>>

    /** Translation plus the decoder's token log-probability. */
    suspend fun translateWithConfidence(
        text: String,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): Result<TranslationOutput> = translate(text, from, to).map { TranslationOutput.certain(it) }

    suspend fun translateBatchWithConfidence(
        texts: List<String>,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): List<Result<TranslationOutput>> =
        translateBatch(texts, from, to).map { result -> result.map { TranslationOutput.certain(it) } }

    fun batchProgressFlow(): StateFlow<BatchProgress>

    /** On-device latency/memory stats; null when the provider does not track them. */
    val stats: StateFlow<TranslationStats>? get() = null

    fun modelState(): StateFlow<Map<TranslationDirection, ModelDownloadState>>

    /** Both model directions are already installed and verified. */
    fun hasInstalledModels(): Boolean = false

    /** Version from the packaged model manifest. */
    fun modelVersion(): String = ""
}
