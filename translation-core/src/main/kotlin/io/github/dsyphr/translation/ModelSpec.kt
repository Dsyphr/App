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

/** FLORES-200 language tags used by IndicTrans2. */
enum class TranslationLanguage(val flores: String, val label: String, val iso: String) {
    HINDI("hin_Deva", "Hindi", "hi"),
    BENGALI("ben_Beng", "Bengali", "bn"),
    ENGLISH("eng_Latn", "English", "en"),
    ;

    companion object {
        fun fromFlores(tag: String): TranslationLanguage? = entries.firstOrNull { it.flores == tag }
    }
}

class TranslationException(message: String, cause: Throwable? = null) : Exception(message, cause)
