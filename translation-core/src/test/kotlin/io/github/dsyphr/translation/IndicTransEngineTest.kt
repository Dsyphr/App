package io.github.dsyphr.translation

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * End-to-end ONNX checks.  These are skipped unless IT2_MODEL_DIR points at a
 * directory containing `indic_en/` and `en_indic/` bundles with the five
 * exported files (the same layout the app downloads).
 */
class IndicTransEngineTest {

    private fun modelsRoot(): File? =
        System.getenv("IT2_MODEL_DIR")?.takeIf { it.isNotBlank() }?.let(::File)

    private fun paths(root: File, id: String): ModelPaths {
        val dir = File(root, id)
        return ModelPaths(
            directory = dir,
            encoder = File(dir, ModelFiles.ENCODER),
            decoder = File(dir, ModelFiles.DECODER),
            decoderWithPast = File(dir, ModelFiles.DECODER_WITH_PAST),
        )
    }

    @Test
    fun hindiToEnglishAndBack() {
        val root = modelsRoot()
        assumeTrue("IT2_MODEL_DIR not set", root != null)
        assumeTrue("models missing", root!!.isDirectory && File(root, "indic_en").isDirectory)
        assumeTrue("models missing", File(root, "en_indic").isDirectory)

        val hiEn = IndicTransEngine(TranslationDirection.INDIC_EN, paths(root, "indic_en"))
        val enHi = IndicTransEngine(TranslationDirection.EN_INDIC, paths(root, "en_indic"))
        try {
            val start = System.currentTimeMillis()
            val english = hiEn.translate("यह एक परीक्षण वाक्य है।", "hin_Deva", "eng_Latn")
            val hiMs = System.currentTimeMillis() - start
            println("hi→en (${hiMs} ms): $english")
            assertTrue("empty hi→en output", english.isNotBlank())
            assertTrue("expected 'test' in $english", english.lowercase().contains("test"))

            val start2 = System.currentTimeMillis()
            val hindi = enHi.translate(english, "eng_Latn", "hin_Deva")
            val enMs = System.currentTimeMillis() - start2
            println("en→hi (${enMs} ms): $hindi")
            assertTrue("empty en→hi output", hindi.isNotBlank())
        } finally {
            hiEn.close()
            enHi.close()
        }
    }

    @Test
    fun bengaliToEnglish() {
        val root = modelsRoot()
        assumeTrue("IT2_MODEL_DIR not set", root != null)
        assumeTrue("models missing", root!!.isDirectory && File(root, "indic_en").isDirectory)

        val bnEn = IndicTransEngine(TranslationDirection.INDIC_EN, paths(root, "indic_en"))
        try {
            val english = bnEn.translate("এটি একটি পরীক্ষার বাক্য।", "ben_Beng", "eng_Latn")
            println("bn→en: $english")
            assertTrue("empty bn→en output", english.isNotBlank())
            assertTrue("expected 'test' in $english", english.lowercase().contains("test"))
        } finally {
            bnEn.close()
        }
    }

    @Test
    fun sequentialBatchIsStable() {
        val root = modelsRoot()
        assumeTrue("IT2_MODEL_DIR not set", root != null)
        assumeTrue("models missing", root!!.isDirectory && File(root, "indic_en").isDirectory)

        val sentences = listOf(
            "यह एक परीक्षण वाक्य है।",
            "मौसम आज बहुत अच्छा है।",
            "मुझे हिंदी फिल्में पसंद हैं।",
            "कृपया मेरी मदद करें।",
            "वह स्कूल गया।",
        )
        val hiEn = IndicTransEngine(TranslationDirection.INDIC_EN, paths(root, "indic_en"))
        try {
            val totalStart = System.currentTimeMillis()
            sentences.forEachIndexed { index, sentence ->
                val start = System.currentTimeMillis()
                val out = hiEn.translate(sentence, "hin_Deva", "eng_Latn")
                println("batch[$index] ${System.currentTimeMillis() - start} ms: $out")
                assertTrue("empty batch output at $index", out.isNotBlank())
            }
            println("batch total: ${System.currentTimeMillis() - totalStart} ms")
        } finally {
            hiEn.close()
        }
    }
}
