package io.github.dsyphr.translation.android

import io.github.dsyphr.translation.ModelBundle
import io.github.dsyphr.translation.ModelFile
import io.github.dsyphr.translation.TranslationDirection
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BundledModelInstallerTest {

    private val root = Files.createTempDirectory("bundled-models").toFile()

    @After
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun installsVerifiedBundledFilesWithProgress() {
        val bytes = "model-bytes".toByteArray()
        val spec = ModelFile("encoder_model.onnx", bytes.size.toLong(), sha256(bytes))
        val bundle = ModelBundle(TranslationDirection.INDIC_EN, "https://example.invalid/", listOf(spec))
        var seen = 0L
        val installer = BundledModelInstaller(
            openAsset = { ByteArrayInputStream(bytes) },
            listAssets = { listOf("encoder_model.onnx") },
            rootDir = root,
            verify = { file, model -> file.length() == model.size && sha256(file.readBytes()) == model.sha256 },
        )

        assertTrue(installer.hasBundle(bundle))
        installer.install(bundle) { done, _ -> seen = done }

        assertEquals(bytes.size.toLong(), seen)
        assertEquals("model-bytes", File(root, "indic-en/encoder_model.onnx").readText())
    }

    @Test
    fun missingAssetFallsBackToNoBundle() {
        val installer = BundledModelInstaller(
            openAsset = { ByteArrayInputStream(ByteArray(0)) },
            listAssets = { emptyList() },
            rootDir = root,
            verify = { _, _ -> false },
        )

        val bundle = ModelBundle(
            TranslationDirection.INDIC_EN,
            "https://example.invalid/",
            listOf(ModelFile("encoder_model.onnx", 1, "00")),
        )

        assertFalse(installer.hasBundle(bundle))
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
