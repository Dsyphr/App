package io.github.dsyphr.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UpdateArtifact(val url: String, val size: Long, val sha256: String) {
    val isUsable: Boolean
        get() = url.startsWith("https://") && size > 0 && sha256.length == 64
}

@Serializable
data class UpdateManifest(
    val versionCode: Long,
    val versionName: String = "",
    val minSupportedVersionCode: Long = 0,
    val modelVersion: String = "",
    val notes: String = "",
    val releaseUrl: String = "",
    val full: UpdateArtifact? = null,
    @SerialName("update") val update: UpdateArtifact? = null,
)

@Serializable
data class AvailableUpdate(
    val versionCode: Long,
    val versionName: String,
    val notes: String,
    val releaseUrl: String,
    val artifact: UpdateArtifact,
    val slim: Boolean,
    val mandatory: Boolean,
    val requiresModels: Boolean = true,
)

/**
 * Selects the smallest valid artifact. The slim APK is only safe when the
 * device already has the same model version; otherwise use the full APK.
 */
fun UpdateManifest.selectUpdate(
    installedVersionCode: Long,
    hasInstalledModels: Boolean,
    localModelVersion: String,
    needsModels: Boolean = true,
): AvailableUpdate? {
    if (versionCode <= installedVersionCode) return null

    val fullArtifact = full?.takeIf { it.isUsable }
    val slimArtifact = update?.takeIf {
        it.isUsable &&
            (
                !needsModels ||
                    (
                        hasInstalledModels &&
                            modelVersion.isNotBlank() &&
                            modelVersion == localModelVersion
                        )
                )
    }
    val artifact = slimArtifact ?: fullArtifact ?: return null
    val slim = slimArtifact != null

    return AvailableUpdate(
        versionCode = versionCode,
        versionName = versionName.ifBlank { versionCode.toString() },
        notes = notes.trim(),
        releaseUrl = releaseUrl,
        artifact = artifact,
        slim = slim,
        mandatory = minSupportedVersionCode > installedVersionCode,
        requiresModels = needsModels,
    )
}
