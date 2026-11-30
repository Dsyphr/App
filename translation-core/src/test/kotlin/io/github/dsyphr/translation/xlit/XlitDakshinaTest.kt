package io.github.dsyphr.translation.xlit

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Dakshina top-1 accuracy for the engine that actually ships.
 *
 * Skipped unless IT2_XLIT_DIR points at the bundled INT8 assets and
 * IT2_DAKSHINA_DIR at the extracted `dakshina_dataset_v1.0` directory.
 */
class XlitDakshinaTest {
    @Test
    fun hindiAndTamilTop1() {
        val xlitDir = System.getenv("IT2_XLIT_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
        val dataDir = System.getenv("IT2_DAKSHINA_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
        assumeTrue("IT2_XLIT_DIR not set", xlitDir != null)
        assumeTrue("IT2_DAKSHINA_DIR not set", dataDir != null)
        assumeTrue("xlit assets missing", xlitDir!!.isDirectory)
        assumeTrue("dakshina data missing", dataDir!!.isDirectory)

        fun asset(bundled: String, upstream: String): File =
            File(xlitDir, bundled).takeIf { it.isFile } ?: File(xlitDir, upstream)

        val paths = XlitPaths(
            directory = xlitDir,
            encoder = asset("encoder.int8.onnx", "indicxlit-encoder.int8.onnx"),
            decoder = asset("decoder.int8.onnx", "indicxlit-decoder.int8.onnx"),
            vocab = asset("vocab.txt", "indicxlit-vocab.txt"),
        )

        IndicXlitEngine(paths).use { engine ->
            for ((lang, minimum) in listOf("hi" to 0.55, "ta" to 0.60)) {
                val file = File(dataDir, "$lang/lexicons/$lang.translit.sampled.test.tsv")
                val pairs = LinkedHashMap<String, MutableSet<String>>()
                file.forEachLine { line ->
                    val cols = line.split('\t')
                    if (cols.size >= 2 && cols[0].isNotBlank() && cols[1].isNotBlank()) {
                        pairs.getOrPut(cols[1].trim()) { HashSet() }.add(cols[0].trim())
                    }
                }
                var correct = 0
                var total = 0
                for ((roman, natives) in pairs) {
                    if (total >= 3000) break
                    val predicted = engine.transliterate(roman, lang)
                    if (predicted in natives) correct++
                    total++
                }
                val accuracy = correct.toDouble() / total
                println("DAKSHINA $lang top-1 $correct/$total = ${"%.2f".format(accuracy * 100)}%")
                assertTrue("$lang accuracy $accuracy", accuracy >= minimum)
            }
        }
    }
}
