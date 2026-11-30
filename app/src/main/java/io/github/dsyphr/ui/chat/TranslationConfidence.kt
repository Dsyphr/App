package io.github.dsyphr.ui.chat

import io.github.dsyphr.translation.TranslationLanguage

/**
 * Lightweight post-translation check. This is not a model probability; it
 * catches the failure modes seen in the chat evaluation: sources copied
 * through untranslated, target-script output with too much Latin text, and
 * implausible length changes.
 */
object TranslationConfidence {
    private val protectedText = Regex("(?i)\\b(?:https?://|www\\.)\\S+|\\S+@\\S+|[@#]\\w+")

    fun isLow(source: String, output: String, target: TranslationLanguage): Boolean {
        val src = source.trim()
        val out = output.trim()
        if (src.isBlank() || out.isBlank()) return true
        if (src.equals(out, ignoreCase = true)) return true

        // A dropped link, email, handle or hashtag changes the message.
        val expected = protectedText.findAll(src).map { it.value }.toList()
        if (expected.any { !out.contains(it) }) return true

        val withoutUrls = protectedText.replace(out, " ")
        val letters = withoutUrls.count { it.isLetter() }
        val latinCount = withoutUrls.count { it in 'A'..'Z' || it in 'a'..'z' }
        if (target != TranslationLanguage.ENGLISH && letters > 0 &&
            latinCount.toFloat() / letters > 0.25f
        ) {
            return true
        }
        val ratio = out.length.toFloat() / src.length.coerceAtLeast(1)
        return ratio < 0.35f || ratio > 3.0f
    }
}
