package io.github.dsyphr.translation.android

import android.content.Context
import io.github.dsyphr.translation.ModelBundle
import io.github.dsyphr.translation.ModelFile
import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationException
import org.json.JSONObject

/** Parses the bundled/downloaded model manifest. */
object ModelManifestParser {

    fun parse(json: String): Map<TranslationDirection, ModelBundle> {
        val root = JSONObject(json)
        val directions = root.getJSONObject("directions")
        val result = LinkedHashMap<TranslationDirection, ModelBundle>()

        for (direction in TranslationDirection.entries) {
            val node = directions.optJSONObject(direction.id)
                ?: throw TranslationException("Manifest has no ${direction.id} section")
            val baseUrl = node.getString("baseUrl")
            val filesNode = node.getJSONArray("files")
            val files = ArrayList<ModelFile>(filesNode.length())
            for (i in 0 until filesNode.length()) {
                val file = filesNode.getJSONObject(i)
                files += ModelFile(
                    path = file.getString("path"),
                    size = file.getLong("size"),
                    sha256 = file.getString("sha256"),
                )
            }
            val bundle = ModelBundle(direction, baseUrl, files)
            // Fail early if a required graph is absent.
            bundle.encoder
            bundle.decoder
            bundle.decoderWithPast
            result[direction] = bundle
        }
        return result
    }

    fun loadAsset(context: Context, assetPath: String = "it2/manifest.json"): String =
        context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
}
