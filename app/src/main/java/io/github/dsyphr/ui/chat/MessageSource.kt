package io.github.dsyphr.ui.chat

import io.github.dsyphr.translation.xlit.RomanizedText

/**
 * Classifies the *source* of a message so the UI can caveat a whole category of
 * translations instead of guessing from the decoder.
 *
 * A message was transliterated when the stored original is mostly Latin script
 * but the app produced a distinct English pivot. Native-script Indic, pure
 * English (no pivot) and identical pivots are not labelled.
 */
object MessageSource {
    private val nonWord = Regex("[^\\p{L}\\p{N}]+")

    fun isTransliterated(body: String, englishPivot: String?): Boolean {
        if (englishPivot.isNullOrBlank()) return false
        if (!RomanizedText.isRomanized(body)) return false
        return normalize(body) != normalize(englishPivot)
    }

    private fun normalize(text: String): String = nonWord.replace(text.lowercase(), " ").trim()
}
