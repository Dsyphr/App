package io.github.dsyphr.translation.android

import android.content.Context
import io.github.dsyphr.translation.ModelBundle
import io.github.dsyphr.translation.ModelDownloader
import io.github.dsyphr.translation.ModelPaths
import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationException
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

sealed interface ModelDownloadState {
    data object NotDownloaded : ModelDownloadState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : ModelDownloadState

    /** Files are present; ONNX sessions are being created. */
    data object Loading : ModelDownloadState
    data object Ready : ModelDownloadState
    data class Failed(val message: String) : ModelDownloadState
}

/**
 * Owns the on-device model files and their download state.
 *
 * The tokenizer assets are bundled inside `:translation-core`; only the five
 * ONNX/weight files per direction are downloaded.
 */
class ModelRepository(context: Context, manifestAsset: String = "it2/manifest.json") {
    private val appContext = context.applicationContext
    private val modelsDir = File(appContext.filesDir, "it2-models")
    private val downloader = ModelDownloader(modelsDir)
    private val bundledInstaller = BundledModelInstaller(
        openAsset = { path -> appContext.assets.open(path) },
        listAssets = { path -> appContext.assets.list(path)?.toList().orEmpty() },
        rootDir = modelsDir,
        verify = downloader::verify,
    )
    private val manifestJson: String by lazy {
        ModelManifestParser.loadAsset(appContext, manifestAsset)
    }
    private val bundles: Map<TranslationDirection, ModelBundle> by lazy {
        ModelManifestParser.parse(manifestJson)
    }
    private val manifestVersion: String by lazy {
        runCatching {
            org.json.JSONObject(manifestJson).optString("version")
        }.getOrDefault("")
    }

    private val _state = MutableStateFlow<Map<TranslationDirection, ModelDownloadState>>(
        TranslationDirection.entries.associateWith { ModelDownloadState.NotDownloaded },
    )
    val state: StateFlow<Map<TranslationDirection, ModelDownloadState>> = _state.asStateFlow()

    private val readyPaths = HashMap<TranslationDirection, ModelPaths>()

    fun bundle(direction: TranslationDirection): ModelBundle = bundles.getValue(direction)

    fun isReady(direction: TranslationDirection): Boolean = readyPaths.containsKey(direction)

    /** True when every file for [direction] is already installed and verified. */
    fun isComplete(direction: TranslationDirection): Boolean = downloader.isComplete(bundle(direction))

    /**
     * Cheap presence/size check used by the updater. Full SHA-256 verification
     * still happens in [ensure] before a model is loaded.
     */
    fun hasInstalledFiles(direction: TranslationDirection): Boolean {
        val dir = File(modelsDir, direction.id)
        return bundle(direction).files.all { spec ->
            val file = File(dir, spec.fileName)
            file.isFile && file.length() == spec.size
        }
    }

    /** Version string from the packaged model manifest. */
    fun modelVersion(): String = manifestVersion

    suspend fun ensure(direction: TranslationDirection, onProgress: ((Long, Long) -> Unit)? = null): ModelPaths =
        withContext(Dispatchers.IO) {
            readyPaths[direction]?.let { return@withContext it }
            val bundle = bundle(direction)
            setState(direction, ModelDownloadState.Loading)

            if (!downloader.isComplete(bundle)) {
                val needed = bundle.files.sumOf { it.size } + 128L * 1024 * 1024
                val usable = appContext.filesDir.usableSpace
                if (usable in 1 until needed) {
                    val message = "Not enough storage: need ${needed / (1024 * 1024)} MB, " +
                        "have ${usable / (1024 * 1024)} MB"
                    setState(direction, ModelDownloadState.Failed(message))
                    throw TranslationException(message)
                }

                setState(direction, ModelDownloadState.Downloading(0, bundle.files.sumOf { it.size }))
                try {
                    if (bundledInstaller.hasBundle(bundle)) {
                        bundledInstaller.install(bundle) { done, total ->
                            setState(direction, ModelDownloadState.Downloading(done, total))
                            onProgress?.invoke(done, total)
                        }
                    } else {
                        downloader.ensureBundle(bundle) { done, total ->
                            setState(direction, ModelDownloadState.Downloading(done, total))
                            onProgress?.invoke(done, total)
                        }
                    }
                } catch (t: Throwable) {
                    setState(direction, ModelDownloadState.Failed(t.message ?: "Download failed"))
                    throw t
                }
            }

            val paths = ModelPaths(
                directory = File(appContext.filesDir, "it2-models/${direction.id}"),
                encoder = File(
                    appContext.filesDir,
                    "it2-models/${direction.id}/${io.github.dsyphr.translation.ModelFiles.ENCODER}",
                ),
                decoder = File(
                    appContext.filesDir,
                    "it2-models/${direction.id}/${io.github.dsyphr.translation.ModelFiles.DECODER}",
                ),
                decoderWithPast = File(
                    appContext.filesDir,
                    "it2-models/${direction.id}/${io.github.dsyphr.translation.ModelFiles.DECODER_WITH_PAST}",
                ),
            )
            readyPaths[direction] = paths
            setState(direction, ModelDownloadState.Ready)
            paths
        }

    fun markLoading(direction: TranslationDirection) {
        setState(direction, ModelDownloadState.Loading)
    }

    fun markReady(direction: TranslationDirection) {
        setState(direction, ModelDownloadState.Ready)
    }

    fun markFailed(direction: TranslationDirection, message: String) {
        setState(direction, ModelDownloadState.Failed(message))
    }

    fun delete(direction: TranslationDirection) {
        downloader.delete(bundle(direction))
        readyPaths.remove(direction)
        setState(direction, ModelDownloadState.NotDownloaded)
    }

    fun deleteAll() {
        TranslationDirection.entries.forEach(::delete)
    }

    fun refreshState() {
        TranslationDirection.entries.forEach { direction ->
            if (readyPaths.containsKey(direction)) {
                setState(direction, ModelDownloadState.Ready)
            } else if (downloader.isComplete(bundle(direction))) {
                setState(direction, ModelDownloadState.Ready)
            } else {
                setState(direction, ModelDownloadState.NotDownloaded)
            }
        }
    }

    private fun setState(direction: TranslationDirection, state: ModelDownloadState) {
        _state.value = _state.value + (direction to state)
    }
}
