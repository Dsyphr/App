package io.github.dsyphr.translation

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Manual evaluation harness; skipped unless IT2_MODEL_DIR and IT2_EVAL_INPUT are set. */
class ChatEvaluationTest {
    private fun modelsRoot(): File? = System.getenv("IT2_MODEL_DIR")?.takeIf { it.isNotBlank() }?.let(::File)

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
    fun evaluateChatSet() {
        val root = modelsRoot()
        val input = System.getenv("IT2_EVAL_INPUT")?.takeIf { it.isNotBlank() }?.let(::File)
        val output = System.getenv("IT2_EVAL_OUTPUT")?.takeIf { it.isNotBlank() }?.let(::File)
        assumeTrue("IT2_MODEL_DIR not set", root != null)
        assumeTrue("IT2_EVAL_INPUT not set", input != null)
        assumeTrue("IT2_EVAL_OUTPUT not set", output != null)
        assumeTrue("models missing", root!!.isDirectory)

        val indicEn = IndicTransEngine(TranslationDirection.INDIC_EN, paths(root, "indic-en"))
        val enIndic = IndicTransEngine(TranslationDirection.EN_INDIC, paths(root, "en-indic"))
        try {
            val lines = input!!.readLines().filter { it.isNotBlank() }
            val out = ArrayList<String>()
            out += "id\tsrc\ttgt\tstyle\tsource\treference\thypothesis\tpivot"
            lines.drop(1).forEach { line ->
                val cols = line.split('\t')
                if (cols.size < 6) return@forEach
                val id = cols[0]
                val src = cols[1]
                val tgt = cols[2]
                val style = cols[3]
                val source = cols[4]
                val reference = cols[5]
                val (hypothesis, pivot) = when {
                    src == "eng_Latn" -> enIndic.translate(source, src, tgt) to ""

                    tgt == "eng_Latn" -> indicEn.translate(source, src, tgt) to ""

                    else -> {
                        val english = indicEn.translate(source, src, "eng_Latn")
                        enIndic.translate(english, "eng_Latn", tgt) to english
                    }
                }
                println("$id\t$hypothesis")
                out += listOf(id, src, tgt, style, source, reference, hypothesis, pivot).joinToString("\t")
            }
            output!!.writeText(out.joinToString("\n") + "\n")
            assertTrue("no rows evaluated", out.size > 1)
        } finally {
            indicEn.close()
            enIndic.close()
        }
    }
}
