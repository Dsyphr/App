package io.github.dsyphr.translation

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Manual multi-language coverage for the exported model. Skipped unless
 * IT2_MODEL_DIR points at the two downloaded model bundles.
 */
class MultiLanguageEngineTest {

    private val cases = listOf(
        "hin_Deva" to "आज मौसम बहुत अच्छा है।",
        "ben_Beng" to "আজ আবহাওয়া খুব ভালো।",
        "asm_Beng" to "আজি বতৰ বহুত ভাল।",
        "guj_Gujr" to "આજે હવામાન ખૂબ સારું છે.",
        "mar_Deva" to "आज हवामान खूप छान आहे.",
        "npi_Deva" to "आज मौसम धेरै राम्रो छ।",
        "mai_Deva" to "आइ मौसम बहुत नीक अछि।",
        "pan_Guru" to "ਅੱਜ ਮੌਸਮ ਬਹੁਤ ਵਧੀਆ ਹੈ।",
        "ory_Orya" to "ଆଜି ପାଗ ବହୁତ ଭଲ ଅଛି।",
        "tam_Taml" to "இன்று வானிலை மிகவும் நல்லாக இருக்கிறது.",
        "tel_Telu" to "ఈరోజు వాతావరణం చాలా బాగుంది.",
        "kan_Knda" to "ಇಂದು ಹವಾಮಾನ ತುಂಬಾ ಚೆನ್ನಾಗಿದೆ.",
        "mal_Mlym" to "ഇന്ന് കാലാവസ്ഥ വളരെ നല്ലതാണ്.",
        "urd_Arab" to "آج موسم بہت اچھا ہے۔",
        "san_Deva" to "अद्य ऋतुः अतीव शोभनः अस्ति।",
        "kas_Deva" to "अज़ मौसम बहुत च़ॉंगु छु।",
        "snd_Deva" to "अजु मौसम बहुत सुहणो आहे।",
        "brx_Deva" to "दिनै बारहा जोबोर गोजोन।",
        "doi_Deva" to "अज्ज मौसम बड़ा बढ़िया ऐ।",
        "gom_Deva" to "आयज हवामान खूब बरें आसा।",
        "mni_Beng" to "ঙসি মৌসম খরা ফবা।",
    )

    @Test
    fun probe() {
        val root = System.getenv("IT2_MODEL_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
        assumeTrue("IT2_MODEL_DIR not set", root != null)
        assumeTrue("models missing", root!!.isDirectory)

        fun paths(id: String): ModelPaths {
            val dir = File(root, id)
            return ModelPaths(
                directory = dir,
                encoder = File(dir, ModelFiles.ENCODER),
                decoder = File(dir, ModelFiles.DECODER),
                decoderWithPast = File(dir, ModelFiles.DECODER_WITH_PAST),
            )
        }

        val indicEn = IndicTransEngine(TranslationDirection.INDIC_EN, paths("indic-en"))
        try {
            for ((tag, text) in cases) {
                val out = runCatching {
                    indicEn.translate(text, tag, "eng_Latn", maxNewTokens = 64)
                }
                println("PROBE $tag -> en: ${out.getOrNull()} ${out.exceptionOrNull()?.message ?: ""}")
                assertTrue("empty $tag -> en output", !out.getOrNull().isNullOrBlank())
            }
        } finally {
            indicEn.close()
        }

        val enIndic = IndicTransEngine(TranslationDirection.EN_INDIC, paths("en-indic"))
        try {
            for ((tag, _) in cases) {
                val out = runCatching {
                    enIndic.translate("The weather is very good today.", "eng_Latn", tag, maxNewTokens = 64)
                }
                println("PROBE en -> $tag: ${out.getOrNull()} ${out.exceptionOrNull()?.message ?: ""}")
                assertTrue("empty en -> $tag output", !out.getOrNull().isNullOrBlank())
            }
        } finally {
            enIndic.close()
        }
    }
}
