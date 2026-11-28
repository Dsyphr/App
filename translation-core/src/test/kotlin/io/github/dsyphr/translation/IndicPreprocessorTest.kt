package io.github.dsyphr.translation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicPreprocessorTest {

    private val preprocessor = IndicPreprocessor()

    @Test
    fun transliteratesDevanagariToBengali() {
        // Mechanical Unicode-offset transliteration used by IndicTrans2.
        assertEquals("হিংদী", preprocessor.transliterate("हिंदी", "hi", "bn"))
        assertEquals("बांला", preprocessor.transliterate("বাংলা", "bn", "hi"))
        assertEquals("हिंदी", preprocessor.transliterate("हिंदी", "hi", "hi"))
    }

    @Test
    fun devanagariNormalizerDecomposesNukta() {
        val pre = IndicPreprocessor()
        val result = pre.preprocess("क़", "hin_Deva", "eng_Latn").body
        assertEquals("क\u093C", result)
    }

    @Test
    fun bengaliNormalizerCanonicalizesTwoPartVowel() {
        val pre = IndicPreprocessor()
        val result = pre.preprocess("ো", "ben_Beng", "eng_Latn").body
        assertEquals("\u094B", result)
    }

    @Test
    fun punctuationAndDigitsAreNormalized() {
        val pre = IndicPreprocessor()
        val result = pre.preprocess("  नमस्ते   दुनिया  !  ", "hin_Deva", "eng_Latn").body
        assertTrue(result.startsWith("नमस्ते दुनिया"))
        assertTrue(result.contains("!"))
    }

    @Test
    fun englishTokenizationSeparatesPunctuation() {
        val pre = IndicPreprocessor()
        val body = pre.preprocess("Hello, world!", "eng_Latn", "hin_Deva").body
        assertEquals("Hello , world !", body)
    }

    @Test
    fun placeholdersAreRestored() {
        val pre = IndicPreprocessor()
        val preprocessed = pre.preprocess(
            "Visit https://example.com today or call 12345.",
            "eng_Latn",
            "hin_Deva",
        )
        assertTrue(preprocessed.body.contains("ID"))
        val restored = pre.postprocess(preprocessed.body, "eng_Latn", preprocessed.placeholders)
        assertTrue(restored.contains("https://example.com"))
        assertTrue(restored.contains("12345"))
    }

    @Test
    fun roundTripKeepsHindiText() {
        val pre = IndicPreprocessor()
        val preprocessed = pre.preprocess("यह एक परीक्षण है।", "hin_Deva", "eng_Latn")
        val post = pre.postprocess(preprocessed.body, "hin_Deva", preprocessed.placeholders)
        assertEquals("यह एक परीक्षण है।", post)
    }
}
