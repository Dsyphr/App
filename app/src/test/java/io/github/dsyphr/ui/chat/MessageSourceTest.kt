package io.github.dsyphr.ui.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageSourceTest {
    @Test
    fun romanizedSourceWithEnglishPivotIsTransliterated() {
        assertTrue(
            MessageSource.isTransliterated(
                body = "kal shaam ghar aa jaana",
                englishPivot = "Come home tomorrow evening.",
            ),
        )
    }

    @Test
    fun nativeScriptSourceIsNotTransliterated() {
        assertFalse(
            MessageSource.isTransliterated(
                body = "कल शाम घर आ जाना",
                englishPivot = "Come home tomorrow evening.",
            ),
        )
    }

    @Test
    fun englishWithoutPivotIsNotTransliterated() {
        assertFalse(
            MessageSource.isTransliterated(
                body = "See you tomorrow",
                englishPivot = null,
            ),
        )
    }

    @Test
    fun samePivotIsNotTransliterated() {
        assertFalse(
            MessageSource.isTransliterated(
                body = "See you tomorrow!",
                englishPivot = "see you tomorrow",
            ),
        )
    }

    @Test
    fun whitespaceAndPunctuationDoNotCountAsAPivot() {
        assertFalse(
            MessageSource.isTransliterated(
                body = "Meeting at 10, okay?",
                englishPivot = "Meeting at 10 okay",
            ),
        )
    }
}
