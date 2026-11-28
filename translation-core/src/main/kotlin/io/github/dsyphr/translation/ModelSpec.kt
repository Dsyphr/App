package io.github.dsyphr.translation

import java.io.File

/** The two IndicTrans2 200M directions used by the app. */
enum class TranslationDirection(val id: String) {
    INDIC_EN("indic-en"),
    EN_INDIC("en-indic"),
}

/**
 * One downloadable file.  [path] may be a bare file name or a path below the
 * bundle's base URL; [sha256] is the hex digest of the complete file.
 */
data class ModelFile(
    val path: String,
    val size: Long,
    val sha256: String,
) {
    val fileName: String get() = path.substringAfterLast('/')
}

data class ModelBundle(
    val direction: TranslationDirection,
    val baseUrl: String,
    val files: List<ModelFile>,
) {
    fun file(name: String): ModelFile =
        files.firstOrNull { it.fileName == name }
            ?: throw TranslationException("Manifest is missing $name for ${direction.id}")

    val encoder: ModelFile get() = file(ModelFiles.ENCODER)
    val decoder: ModelFile get() = file(ModelFiles.DECODER)
    val decoderWithPast: ModelFile get() = file(ModelFiles.DECODER_WITH_PAST)
}

data class ModelPaths(
    val directory: File,
    val encoder: File,
    val decoder: File,
    val decoderWithPast: File,
)

object ModelFiles {
    const val ENCODER = "encoder_model.onnx"
    const val ENCODER_DATA = "encoder_model.onnx.data"
    const val DECODER = "decoder_model.onnx"
    const val DECODER_WITH_PAST = "decoder_with_past_model.onnx"
    const val DECODER_SHARED = "decoder_shared.onnx.data"

    /** Files that every exported IndicTrans2 ONNX bundle must provide. */
    val required: List<String> = listOf(
        ENCODER,
        ENCODER_DATA,
        DECODER,
        DECODER_WITH_PAST,
        DECODER_SHARED,
    )
}

/**
 * FLORES-200 language tags used by IndicTrans2.
 *
 * The bundled 200M model covers 21 Indic languages plus English. Script
 * variants that would duplicate a language (for example Kashmiri in Arabic vs
 * Devanagari) use the variant that the current preprocessor can round-trip.
 * Santali (Ol Chiki) is not exposed yet because its script needs a dedicated
 * transliteration table.
 */
enum class TranslationLanguage(
    val flores: String,
    val label: String,
    val nativeLabel: String,
    val iso: String,
) {
    ASSAMESE("asm_Beng", "Assamese", "অসমীয়া", "as"),
    BENGALI("ben_Beng", "Bengali", "বাংলা", "bn"),
    BODO("brx_Deva", "Bodo", "बड़ो", "brx"),
    DOGRI("doi_Deva", "Dogri", "डोगरी", "doi"),
    GUJARATI("guj_Gujr", "Gujarati", "ગુજરાતી", "gu"),
    HINDI("hin_Deva", "Hindi", "हिन्दी", "hi"),
    KANNADA("kan_Knda", "Kannada", "ಕನ್ನಡ", "kn"),
    KASHMIRI("kas_Deva", "Kashmiri", "कॉशुर", "ks"),
    KONKANI("gom_Deva", "Konkani", "कोंकणी", "gom"),
    MAITHILI("mai_Deva", "Maithili", "मैथिली", "mai"),
    MALAYALAM("mal_Mlym", "Malayalam", "മലയാളം", "ml"),
    MANIPURI("mni_Beng", "Manipuri", "মৈতৈলোন্", "mni"),
    MARATHI("mar_Deva", "Marathi", "मराठी", "mr"),
    NEPALI("npi_Deva", "Nepali", "नेपाली", "ne"),
    ODIA("ory_Orya", "Odia", "ଓଡ଼ିଆ", "or"),
    PUNJABI("pan_Guru", "Punjabi", "ਪੰਜਾਬੀ", "pa"),
    SANSKRIT("san_Deva", "Sanskrit", "संस्कृतम्", "sa"),
    SINDHI("snd_Deva", "Sindhi", "सिन्धी", "sd"),
    TAMIL("tam_Taml", "Tamil", "தமிழ்", "ta"),
    TELUGU("tel_Telu", "Telugu", "తెలుగు", "te"),
    URDU("urd_Arab", "Urdu", "اردو", "ur"),
    ENGLISH("eng_Latn", "English", "English", "en"),
    ;

    companion object {
        fun fromFlores(tag: String): TranslationLanguage? = entries.firstOrNull { it.flores == tag }

        fun fromIso(iso: String): TranslationLanguage? =
            entries.firstOrNull { it.iso == iso }
    }
}

class TranslationException(message: String, cause: Throwable? = null) : Exception(message, cause)
