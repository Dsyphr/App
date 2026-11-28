package io.github.dsyphr.translation

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Resumable HTTPS downloader with SHA-256 verification.
 *
 * Hugging Face `resolve/...` URLs redirect to a CDN, so redirects are handled
 * manually.  Files are written to `<name>.part` and atomically renamed only
 * after the checksum matches.
 */
class ModelDownloader(private val rootDir: File) {

    suspend fun ensureBundle(
        bundle: ModelBundle,
        onProgress: (downloaded: Long, total: Long) -> Unit = { _, _ -> },
    ): ModelPaths = withContext(Dispatchers.IO) {
        val dir = File(rootDir, bundle.direction.id).apply { mkdirs() }
        val total = bundle.files.sumOf { it.size.coerceAtLeast(0) }
        var done = 0L

        for (spec in bundle.files) {
            val target = File(dir, spec.fileName)
            if (!verify(target, spec)) {
                if (target.exists()) target.delete()
                val part = File(dir, spec.fileName + ".part")
                download(spec, bundle.baseUrl, part) { written ->
                    onProgress((done + written).coerceAtMost(total), total)
                }
                if (!verify(part, spec)) {
                    part.delete()
                    throw TranslationException(
                        "Checksum mismatch for ${spec.fileName} (expected ${spec.sha256})"
                    )
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
            }
            done += spec.size.coerceAtLeast(0)
            onProgress(done.coerceAtMost(total), total)
        }

        ModelPaths(
            directory = dir,
            encoder = File(dir, ModelFiles.ENCODER),
            decoder = File(dir, ModelFiles.DECODER),
            decoderWithPast = File(dir, ModelFiles.DECODER_WITH_PAST),
        )
    }

    fun isComplete(bundle: ModelBundle): Boolean {
        val dir = File(rootDir, bundle.direction.id)
        return bundle.files.all { verify(File(dir, it.fileName), it) }
    }

    fun delete(bundle: ModelBundle) {
        File(rootDir, bundle.direction.id).deleteRecursively()
    }

    fun verify(file: File, spec: ModelFile): Boolean {
        if (!file.isFile || file.length() != spec.size) return false
        if (spec.sha256.isBlank()) return true
        return sha256(file).equals(spec.sha256, ignoreCase = true)
    }

    private fun download(
        spec: ModelFile,
        baseUrl: String,
        part: File,
        onProgress: (Long) -> Unit,
    ) {
        var url = java.net.URI.create(if (baseUrl.endsWith("/")) baseUrl + spec.path else "$baseUrl/${spec.path}").toURL()
        var existing = part.length()
        if (existing > spec.size) {
            part.delete()
            existing = 0
        }

        var connection: HttpURLConnection? = null
        var redirects = 0
        try {
            while (true) {
                connection = (url.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 30_000
                    readTimeout = 60_000
                    setRequestProperty("User-Agent", "Dsyphr-Android/1.0")
                    if (existing > 0) setRequestProperty("Range", "bytes=$existing-")
                }
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw TranslationException("HTTP $code without Location for $url")
                    if (++redirects > 6) throw TranslationException("Too many redirects for $url")
                    connection.disconnect()
                    url = url.toURI().resolve(location).toURL()
                    continue
                }
                if (code == HttpURLConnection.HTTP_OK) {
                    if (existing > 0) {
                        // Server ignored the range request; restart.
                        existing = 0
                        part.delete()
                        connection.disconnect()
                        continue
                    }
                } else if (code != HttpURLConnection.HTTP_PARTIAL) {
                    throw TranslationException("HTTP $code while downloading $url")
                }
                break
            }

            val conn = connection ?: throw TranslationException("No connection for $url")
            val append = existing > 0 && conn.responseCode == HttpURLConnection.HTTP_PARTIAL
            part.parentFile?.mkdirs()
            var written = if (append) existing else 0L
            if (!append && part.exists()) part.delete()
            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        written += n
                        onProgress(written)
                    }
                    output.flush()
                }
            }
        } finally {
            connection?.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(128 * 1024).use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }
}
