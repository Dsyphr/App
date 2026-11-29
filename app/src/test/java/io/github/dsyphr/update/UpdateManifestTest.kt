package io.github.dsyphr.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManifestTest {

    private val full = UpdateArtifact(
        url = "https://example.com/full.apk",
        size = 500,
        sha256 = "a".repeat(64),
    )
    private val slim = UpdateArtifact(
        url = "https://example.com/update.apk",
        size = 100,
        sha256 = "b".repeat(64),
    )
    private val manifest = UpdateManifest(
        versionCode = 10003,
        versionName = "1.0.3",
        minSupportedVersionCode = 10000,
        modelVersion = "export-1",
        notes = "Fixes",
        full = full,
        update = slim,
    )

    @Test
    fun noUpdateWhenManifestIsNotNewer() {
        assertNull(manifest.selectUpdate(10003, hasInstalledModels = true, localModelVersion = "export-1"))
        assertNull(manifest.selectUpdate(10004, hasInstalledModels = true, localModelVersion = "export-1"))
    }

    @Test
    fun usesSlimApkForEnglishEvenWithoutModels() {
        val selected = manifest.selectUpdate(
            installedVersionCode = 10002,
            hasInstalledModels = false,
            localModelVersion = "export-other",
            needsModels = false,
        )
        assertEquals(slim, selected?.artifact)
        assertTrue(selected?.slim == true)
    }

    @Test
    fun usesFullApkWhenModelsAreMissing() {
        val selected = manifest.selectUpdate(10002, hasInstalledModels = false, localModelVersion = "export-1")
        assertEquals(full, selected?.artifact)
        assertFalse(selected?.slim == true)
        assertFalse(selected?.mandatory == true)
    }

    @Test
    fun usesSlimApkWhenTheModelVersionMatches() {
        val selected = manifest.selectUpdate(10002, hasInstalledModels = true, localModelVersion = "export-1")
        assertEquals(slim, selected?.artifact)
        assertTrue(selected?.slim == true)
    }

    @Test
    fun usesFullApkWhenTheModelVersionChanged() {
        val selected = manifest.selectUpdate(10002, hasInstalledModels = true, localModelVersion = "export-2")
        assertEquals(full, selected?.artifact)
        assertFalse(selected?.slim == true)
    }

    @Test
    fun marksMandatoryUpdates() {
        val selected = manifest.copy(minSupportedVersionCode = 10003)
            .selectUpdate(10002, hasInstalledModels = true, localModelVersion = "export-1")
        assertTrue(selected?.mandatory == true)
    }

    @Test
    fun ignoresArtifactsWithoutHttps() {
        val broken = manifest.copy(
            full = full.copy(url = "http://example.com/full.apk"),
            update = null,
        )
        assertNull(broken.selectUpdate(10002, hasInstalledModels = true, localModelVersion = "export-1"))
    }
}
