package io.github.dsyphr.translation.xlit

import io.github.dsyphr.translation.TranslationLanguage

/**
 * Decides when romanized Indic input should be converted to native script
 * before translation.
 *
 * This mirrors the evaluation gate in `docs/evaluation/xlit_prepass.py`:
 * handles, hashtags, URLs and emails are left alone, and common English words
 * stay in Latin so a mixed Hinglish message is not mangled.
 */
object RomanizedText {

    /** Languages exposed by the shipped IndicXlit export. */
    val supportedLanguages: Set<String> = setOf(
        "as", "bn", "gu", "hi", "kn", "ml", "mr", "ne", "or", "pa", "ta", "te", "ur",
    )

    private val latin = Regex("[A-Za-z]")
    private val word = Regex("[A-Za-z]+")
    private val pieces = Regex("\\s+|[^\\s]+")
    private val urlShape = Regex("[A-Za-z0-9][./@][A-Za-z0-9]")

    private val englishWords: Set<String> by lazy { load("xlit/en_words.txt") }
    private val englishShort: Set<String> by lazy { load("xlit/en_short.txt") }

    fun supports(lang: TranslationLanguage): Boolean = lang.iso in supportedLanguages

    /** True when most letters in the message are Latin script. */
    fun isRomanized(text: String): Boolean {
        var letters = 0
        var latinLetters = 0
        for (ch in text) {
            if (ch.isLetter()) {
                letters++
                if (ch.code < 0x250 && latin.matches(ch.toString())) latinLetters++
            }
        }
        return letters > 0 && latinLetters.toDouble() / letters > 0.6
    }

    /**
     * Convert romanized words with [convert], preserving whitespace,
     * punctuation, URLs, emails, handles and hashtags.
     */
    fun transliterate(text: String, convert: (String) -> String): String {
        val out = StringBuilder(text.length + 16)
        for (piece in pieces.findAll(text)) {
            val value = piece.value
            if (value.all { it.isWhitespace() } || isProtected(value)) {
                out.append(value)
            } else {
                out.append(
                    word.replace(value) { match ->
                        val token = match.value
                        if (shouldKeep(token)) token else convert(token.lowercase())
                    },
                )
            }
        }
        return out.toString()
    }

    private fun isProtected(token: String): Boolean = token.startsWith("#") ||
        token.startsWith("@") ||
        token.contains("://") ||
        urlShape.containsMatchIn(token)

    private fun shouldKeep(token: String): Boolean {
        if (token.length < 2) return true
        if (token.all { !it.isLowerCase() }) return true
        val lower = token.lowercase()
        return if (lower.length <= 3) lower in englishShort else lower in englishWords
    }

    private fun load(path: String): Set<String> {
        val stream = RomanizedText::class.java.classLoader?.getResourceAsStream(path)
            ?: return emptySet()
        return stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.map(String::trim).filter(String::isNotEmpty).toHashSet()
        }
    }
}
