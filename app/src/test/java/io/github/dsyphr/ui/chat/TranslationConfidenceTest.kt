package io.github.dsyphr.ui.chat

import io.github.dsyphr.translation.TranslationLanguage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationConfidenceTest {
    @Test
    fun marksCopiedSourceAsLow() {
        assertTrue(
            TranslationConfidence.isLow(
                source = "kal shaam ghar aa jaana",
                output = "kal shaam ghar aa jaana",
                target = TranslationLanguage.HINDI,
            ),
        )
    }

    @Test
    fun marksLatinHeavyIndicOutputAsLow() {
        assertTrue(
            TranslationConfidence.isLow(
                source = "I have to go to the office tomorrow",
                output = "Mujhe kal office jaana hai",
                target = TranslationLanguage.HINDI,
            ),
        )
    }

    @Test
    fun keepsNativeIndicOutput() {
        assertFalse(
            TranslationConfidence.isLow(
                source = "I have to go to the office tomorrow",
                output = "मुझे कल ऑफिस जाना है।",
                target = TranslationLanguage.HINDI,
            ),
        )
    }

    @Test
    fun marksDroppedProtectedTokens() {
        assertTrue(
            TranslationConfidence.isLow(
                source = "see https://example.com/x and #launch",
                output = "इसे देखें।",
                target = TranslationLanguage.HINDI,
            ),
        )
    }

    @Test
    fun keepsProtectedTokens() {
        assertFalse(
            TranslationConfidence.isLow(
                source = "see https://example.com/x and #launch",
                output = "इसे https://example.com/x और #launch पर देखें।",
                target = TranslationLanguage.HINDI,
            ),
        )
    }

    @Test
    fun ignoresProtectedUrlsAndEmails() {
        assertFalse(
            TranslationConfidence.isLow(
                source = "Send it to test@example.com or https://example.com/docs",
                output = "इसे test@example.com या https://example.com/docs पर भेजें।",
                target = TranslationLanguage.HINDI,
            ),
        )
    }
}
