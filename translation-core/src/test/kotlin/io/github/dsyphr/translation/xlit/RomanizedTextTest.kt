package io.github.dsyphr.translation.xlit

import io.github.dsyphr.translation.TranslationLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomanizedTextTest {
    private val fake: (String) -> String = { word ->
        when (word) {
            "kal" -> "कल"
            "shaam" -> "शाम"
            "ghar" -> "घर"
            "aa" -> "आ"
            "jaana" -> "जाना"
            "hai" -> "है"
            "bhej" -> "भेज"
            else -> word
        }
    }

    @Test
    fun romanizedInputIsDetected() {
        assertTrue(RomanizedText.isRomanized("kal shaam ghar aa jaana"))
        assertTrue(RomanizedText.isRomanized("Bro meeting 10 baje hai"))
        assertFalse(RomanizedText.isRomanized("कल शाम घर आ जाना"))
        assertFalse(RomanizedText.isRomanized("நாளை ஆபீஸ் போகணும்"))
    }

    @Test
    fun convertsRomanizedWords() {
        assertEquals(
            "कल शाम घर आ जाना",
            RomanizedText.transliterate("kal shaam ghar aa jaana", fake),
        )
    }

    @Test
    fun keepsEnglishWordsInLatin() {
        assertEquals(
            "meeting कल है",
            RomanizedText.transliterate("meeting kal hai", fake),
        )
        assertEquals(
            "tomorrow कल भेज",
            RomanizedText.transliterate("tomorrow kal bhej", fake),
        )
    }

    @Test
    fun protectsUrlsEmailsHandlesAndHashtags() {
        val input = "link https://example.com/x bhej @someone #pls mail test@example.com"
        assertEquals(
            "link https://example.com/x भेज @someone #pls mail test@example.com",
            RomanizedText.transliterate(input, fake),
        )
    }

    @Test
    fun nativeScriptIsUntouched() {
        val native = "कल शाम घर आ जाना"
        assertEquals(native, RomanizedText.transliterate(native, fake))
    }

    @Test
    fun onlySupportedLanguagesRun() {
        assertTrue(RomanizedText.supports(TranslationLanguage.HINDI))
        assertTrue(RomanizedText.supports(TranslationLanguage.TAMIL))
        assertTrue(RomanizedText.supports(TranslationLanguage.BENGALI))
        assertFalse(RomanizedText.supports(TranslationLanguage.BODO))
        assertFalse(RomanizedText.supports(TranslationLanguage.ENGLISH))
    }
}
