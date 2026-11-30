package io.github.dsyphr.translation

/**
 * A translation plus the decoder's own confidence.
 *
 * [confidence] is the mean log-probability of the generated tokens (<= 0;
 * closer to 0 is better). [tokens] is 0 for empty/cached-at-1f outputs, in
 * which case the score carries no signal.
 */
data class TranslationOutput(
    val text: String,
    val confidence: Float,
    val minTokenConfidence: Float,
    val margin: Float,
    val minMargin: Float,
    val tokens: Int,
) {
    val hasSignal: Boolean get() = tokens > 0

    companion object {
        fun certain(text: String): TranslationOutput = TranslationOutput(text, 1f, 1f, 0f, 0f, 0)
    }
}
