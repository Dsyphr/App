package io.github.dsyphr.translation.android

import android.content.Context
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.xlit.IndicXlitEngine
import io.github.dsyphr.translation.xlit.RomanizedText
import io.github.dsyphr.translation.xlit.XlitPaths
import java.io.File
import java.security.MessageDigest
import org.json.JSONObject

/**
 * Owns the bundled IndicXlit assets and the transliteration engine.
 *
 * The 13 MB INT8 bundle ships in the APK and is copied to app storage on first
 * use, then verified with SHA-256. Every failure path returns the input
 * unchanged, so translation still works if the model cannot load.
 */
class XlitRepository(context: Context, private val threads: Int = 2) {
    private val appContext = context.applicationContext
    private val directory = File(appContext.filesDir, "xlit")
    private val manifest: JSONObject by lazy {
        appContext.assets.open("xlit/manifest.json").bufferedReader().use { JSONObject(it.readText()) }
    }

    private var engine: IndicXlitEngine? = null
    private var unavailable = false

    /** Convert romanized [text] for [from], or return it unchanged. */
    fun prepare(text: String, from: TranslationLanguage): String {
        if (from == TranslationLanguage.ENGLISH) return text
        if (!RomanizedText.supports(from) || !RomanizedText.isRomanized(text)) return text
        val xlit = engine() ?: return text
        return runCatching {
            RomanizedText.transliterate(text) { word -> xlit.transliterate(word, from.iso) }
        }.getOrDefault(text)
    }

    fun close() {
        synchronized(this) {
            engine?.close()
            engine = null
        }
    }

    private fun engine(): IndicXlitEngine? = synchronized(this) {
        engine?.let { return it }
        if (unavailable) return null
        runCatching {
            IndicXlitEngine(install(), threads).also { engine = it }
        }.onFailure {
            unavailable = true
        }.getOrNull()
    }

    private fun install(): XlitPaths {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IllegalStateException("Cannot create ${directory.name}")
        }
        val files = manifest.getJSONArray("files")
        for (index in 0 until files.length()) {
            val spec = files.getJSONObject(index)
            val name = spec.getString("path")
            val size = spec.getLong("size")
            val digest = spec.getString("sha256")
            val target = File(directory, name)
            if (target.isFile && target.length() == size && sha256(target) == digest) continue

            appContext.assets.open("xlit/$name").use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            require(target.length() == size) { "xlit asset has the wrong size: $name" }
            require(sha256(target) == digest) { "xlit asset failed verification: $name" }
        }
        return XlitPaths(
            directory = directory,
            encoder = File(directory, "encoder.int8.onnx"),
            decoder = File(directory, "decoder.int8.onnx"),
            vocab = File(directory, "vocab.txt"),
        )
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
