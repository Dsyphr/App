package io.github.dsyphr.translation

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BpeTokenizerTest {

    private fun readLines(resource: String): List<String> {
        val stream = javaClass.classLoader!!.getResourceAsStream(resource)
            ?: error("Missing test resource $resource")
        return stream.bufferedReader(Charsets.UTF_8).readLines().filter { it.isNotBlank() }
    }

    private fun checkSource(prefix: String) {
        val tokenizer = BpeTokenizer.fromResources(prefix, "src")
        val fixture = readLines("it2/$prefix/src.fixtures.tsv")
        assertTrue("no fixtures for $prefix", fixture.isNotEmpty())
        for (line in fixture) {
            val tab = line.indexOf('\t')
            val text = line.substring(0, tab)
            val expected = line.substring(tab + 1).split(',').map(String::toInt).toIntArray()
            assertArrayEquals("encode mismatch for $prefix: $text", expected, tokenizer.encode(text))
        }
    }

    private fun checkDecode(prefix: String) {
        val tokenizer = BpeTokenizer.fromResources(prefix, "tgt")
        val fixture = readLines("it2/$prefix/tgt.decode.tsv")
        assertTrue("no decode fixtures for $prefix", fixture.isNotEmpty())
        for (line in fixture) {
            val tab = line.indexOf('\t')
            val ids = line.substring(0, tab).split(',').map(String::toInt).toIntArray()
            val expected = line.substring(tab + 1)
            assertEquals("decode mismatch for $prefix", expected, tokenizer.decode(ids))
        }
    }

    @Test
    fun indicToEnglishTokenizersMatchHfFixtures() {
        checkSource("indic_en")
        checkDecode("indic_en")
    }

    @Test
    fun englishToIndicTokenizersMatchHfFixtures() {
        checkSource("en_indic")
        checkDecode("en_indic")
    }

    @Test
    fun languageTagsResolve() {
        val indicEn = BpeTokenizer.fromResources("indic_en", "src")
        val enIndic = BpeTokenizer.fromResources("en_indic", "src")
        assertEquals(8, indicEn.idOf("hin_Deva"))
        assertEquals(10, indicEn.idOf("ben_Beng"))
        assertEquals(4, indicEn.idOf("eng_Latn"))
        assertEquals(4, enIndic.idOf("eng_Latn"))
        assertEquals(15, enIndic.idOf("hin_Deva"))
        assertEquals(17, enIndic.idOf("ben_Beng"))
        assertNotNull(indicEn.idOf("hin_Deva"))
    }
}
