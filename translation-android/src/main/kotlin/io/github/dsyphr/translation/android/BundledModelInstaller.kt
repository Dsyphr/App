package io.github.dsyphr.translation.android

import io.github.dsyphr.translation.ModelBundle
import io.github.dsyphr.translation.ModelFile
import io.github.dsyphr.translation.TranslationException
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/**
 * Installs model files that were packaged inside the APK.
 *
 * Bundled assets are signed as part of the APK and are copied into app-private
 * storage on first use. [verify] is normally [io.github.dsyphr.translation.ModelDownloader.verify],
 * so the copy is checked against the same size/SHA-256 manifest used by the
 * download fallback.
 */
class BundledModelInstaller(
    private val openAsset: (String) -> InputStream,
    private val listAssets: (String) -> List<String>,
    private val rootDir: File,
    private val verify: (File, ModelFile) -> Boolean,
) {

    fun hasBundle(bundle: ModelBundle): Boolean {
        val names = runCatching { listAssets(assetDir(bundle)) }.getOrDefault(emptyList()).toSet()
        return bundle.files.all { it.fileName in names }
    }

    fun install(bundle: ModelBundle, onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> }) {
        val dir = File(rootDir, bundle.direction.id).apply { mkdirs() }
        val total = bundle.files.sumOf { it.size.coerceAtLeast(0) }
        var done = 0L

        for (spec in bundle.files) {
            val target = File(dir, spec.fileName)
            if (!verify(target, spec)) {
                target.delete()
                val part = File(dir, spec.fileName + ".part")
                part.delete()

                openAsset("${assetDir(bundle)}/${spec.fileName}").use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var written = 0L
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            written += n
                            onProgress((done + written).coerceAtMost(total), total)
                        }
                        output.flush()
                    }
                }

                if (!verify(part, spec)) {
                    part.delete()
                    throw TranslationException(
                        "Bundled model checksum mismatch for ${spec.fileName}",
                    )
                }
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
            }
            done += spec.size.coerceAtLeast(0)
            onProgress(done.coerceAtMost(total), total)
        }
    }

    private fun assetDir(bundle: ModelBundle): String = "it2/${bundle.direction.id}"
}
