package io.github.dsyphr.translation.xlit

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs against real INT8 assets when IT2_XLIT_DIR is set. */
class IndicXlitEngineTest {
    @Test
    fun transliteratesHindiWords() {
        val dir = System.getenv("IT2_XLIT_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
        assumeTrue("IT2_XLIT_DIR not set", dir != null)
        assumeTrue("xlit assets missing", dir!!.isDirectory)

        fun asset(bundled: String, upstream: String): File =
            File(dir, bundled).takeIf { it.isFile } ?: File(dir, upstream)

        val paths = XlitPaths(
            directory = dir,
            encoder = asset("encoder.int8.onnx", "indicxlit-encoder.int8.onnx"),
            decoder = asset("decoder.int8.onnx", "indicxlit-decoder.int8.onnx"),
            vocab = asset("vocab.txt", "indicxlit-vocab.txt"),
        )
        IndicXlitEngine(paths).use { engine ->
            assertEquals("कल", engine.transliterate("kal", "hi"))
            assertEquals("घर", engine.transliterate("ghar", "hi"))
            assertEquals("शाम", engine.transliterate("shaam", "hi"))

            // Sentence-level gate: romanized words change, English stays Latin.
            assertEquals(
                "कल meeting है",
                RomanizedText.transliterate("kal meeting hai") { word ->
                    engine.transliterate(word, "hi")
                },
            )
        }
    }
}
