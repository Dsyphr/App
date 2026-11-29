package io.github.dsyphr.update

import android.app.DownloadManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import io.github.dsyphr.BuildConfig
import io.github.dsyphr.TranslationProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

data class ChangelogInfo(val versionName: String, val notes: String)

sealed interface UpdateState {
    data object Idle : UpdateState
    data class Available(val update: AvailableUpdate) : UpdateState
    data class Downloading(val update: AvailableUpdate, val downloaded: Long, val total: Long) : UpdateState {
        val fraction: Float
            get() = if (total <= 0) 0f else (downloaded.toFloat() / total).coerceIn(0f, 1f)
    }

    data class Ready(val update: AvailableUpdate, val filePath: String) : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Checks the latest release manifest, downloads the signed APK and hands it to
 * Android's package installer. Updates are Wi-Fi-only by default.
 */
class UpdateManager(
    private val context: Context,
    private val translations: TranslationProvider,
    private val currentLanguage: suspend () -> String?,
) {
    private companion object {
        const val MANIFEST_URL =
            "https://github.com/Dsyphr/App/releases/latest/download/latest.json"
        const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        const val APK_MIME = "application/vnd.android.package-archive"
        const val AUTHORITY_SUFFIX = ".fileprovider"
        const val DOWNLOAD_PREFIX = "Dsyphr-"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val downloadManager = context.getSystemService(DownloadManager::class.java)
    private val packageManager = context.packageManager

    val wifiOnly: StateFlow<Boolean> = UpdatePreferences.wifiOnly

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _changelog = MutableStateFlow<ChangelogInfo?>(null)
    val changelog: StateFlow<ChangelogInfo?> = _changelog.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var started = false
    private var checking = false
    private var pollJob: Job? = null

    init {
        UpdatePreferences.load(context)
    }

    fun onAppOpened() {
        if (started) return
        started = true
        scope.launch {
            cleanupOldDownloads()
            checkPostUpdate()
            clearInstalledPending()
            val resumed = resumePendingDownload()
            if (!resumed) autoCheck()
        }
    }

    fun checkNow() {
        when (_state.value) {
            is UpdateState.Downloading -> {
                _events.tryEmit("An update is already downloading.")
                return
            }

            else -> Unit
        }
        scope.launch { check(manual = true) }
    }

    fun setWifiOnly(enabled: Boolean) {
        UpdatePreferences.setWifiOnly(context, enabled)
    }

    fun dismissCurrent() {
        _state.value = UpdateState.Idle
    }

    fun dismissChangelog() {
        _changelog.value = null
        UpdatePreferences.setLastRunVersion(context, BuildConfig.VERSION_CODE.toLong())
        UpdatePreferences.clearUpdateNotes(context)
    }

    fun download(update: AvailableUpdate) {
        if (downloadManager == null) {
            _state.value = UpdateState.Error("The system download manager is unavailable.")
            return
        }
        when (networkAccess()) {
            NetworkAccess.NoNetwork -> {
                _state.value = UpdateState.Error("Connect to the internet to download the update.")
                return
            }

            NetworkAccess.MeteredBlocked -> {
                _state.value = UpdateState.Error(
                    "Updates are Wi-Fi-only. Connect to Wi-Fi or allow mobile data in Settings.",
                )
                return
            }

            NetworkAccess.Ok -> Unit
        }

        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: context.filesDir
        val required = update.artifact.size + 64L * 1024L * 1024L
        if (dir.usableSpace in 1 until required) {
            _state.value = UpdateState.Error(
                "Not enough storage. Free about ${formatMb(required)} and try again.",
            )
            return
        }

        val safeVersion = update.versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val fileName = "$DOWNLOAD_PREFIX$safeVersion-${if (update.slim) "update" else "full"}.apk"
        val wifiOnly = UpdatePreferences.wifiOnly.value

        val request = DownloadManager.Request(Uri.parse(update.artifact.url))
            .setTitle("Dsyphr ${update.versionName}")
            .setDescription("Downloading the update…")
            .setMimeType(APK_MIME)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setAllowedOverMetered(!wifiOnly)
            .setAllowedOverRoaming(false)

        val id = runCatching { downloadManager.enqueue(request) }.getOrElse { error ->
            _state.value = UpdateState.Error(error.message ?: "Could not start the download.")
            return
        }
        UpdatePreferences.setPendingDownload(
            context,
            id = id,
            updateJson = json.encodeToString(AvailableUpdate.serializer(), update),
        )
        _state.value = UpdateState.Downloading(update, 0, update.artifact.size)
        startPolling(id, update)
    }

    fun cancelDownload() {
        pollJob?.cancel()
        pollJob = null
        val id = UpdatePreferences.pendingDownloadId(context)
        if (id >= 0) runCatching { downloadManager?.remove(id) }
        clearPendingFiles()
        _state.value = UpdateState.Idle
    }

    fun installReady() {
        val ready = _state.value as? UpdateState.Ready ?: return
        val file = File(ready.filePath)
        if (!file.isFile) {
            _state.value = UpdateState.Error("The update file is missing. Download it again.")
            return
        }
        if (!packageManager.canRequestPackageInstalls()) {
            openUnknownSourcesSettings()
            _events.tryEmit("Allow Dsyphr to install apps, then tap Install again.")
            return
        }

        UpdatePreferences.setUpdateNotes(
            context,
            versionCode = ready.update.versionCode,
            versionName = ready.update.versionName,
            notes = ready.update.notes,
        )

        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + AUTHORITY_SUFFIX,
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Some OEM resolvers drop the URI grant unless it is also in ClipData.
        intent.clipData = ClipData.newRawUri("", uri)
        runCatching { context.startActivity(intent) }.onFailure { error ->
            _state.value = UpdateState.Error(error.message ?: "Could not open the installer.")
        }
    }

    private suspend fun check(manual: Boolean) {
        if (checking) return
        when (networkAccess()) {
            NetworkAccess.NoNetwork -> {
                if (manual) _events.tryEmit("Connect to the internet to check for updates.")
                return
            }

            NetworkAccess.MeteredBlocked -> {
                if (manual) {
                    _events.tryEmit(
                        "Updates are Wi-Fi-only. Connect to Wi-Fi or allow mobile data in Settings.",
                    )
                }
                return
            }

            NetworkAccess.Ok -> Unit
        }

        checking = true
        UpdatePreferences.setLastCheckAt(context, System.currentTimeMillis())
        try {
            val manifest = fetchManifest()
            val language = runCatching { currentLanguage() }.getOrNull()
            val needsModels = language?.let { it != "eng_Latn" } ?: true
            val update = manifest.selectUpdate(
                installedVersionCode = BuildConfig.VERSION_CODE.toLong(),
                hasInstalledModels = if (needsModels) translations.hasInstalledModels() else false,
                localModelVersion = translations.modelVersion(),
                needsModels = needsModels,
            )
            if (update == null) {
                if (manual) _events.tryEmit("Dsyphr is up to date.")
                return
            }
            _state.value = UpdateState.Available(update)
        } catch (error: Exception) {
            if (manual) {
                _state.value = UpdateState.Error(
                    error.message?.takeIf { it.isNotBlank() }
                        ?: "Could not check for updates.",
                )
            }
        } finally {
            checking = false
        }
    }

    private fun autoCheck() {
        val now = System.currentTimeMillis()
        if (now - UpdatePreferences.lastCheckAt(context) < CHECK_INTERVAL_MS) return
        scope.launch { check(manual = false) }
    }

    private suspend fun fetchManifest(): UpdateManifest = withContext(Dispatchers.IO) {
        // GitHub caches the "latest/download" redirect at its edge. Bust it so a
        // fresh release is visible immediately after publishing.
        val url = "$MANIFEST_URL?ts=${System.currentTimeMillis()}"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "Dsyphr-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Update check returned HTTP ${connection.responseCode}.")
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            json.decodeFromString(UpdateManifest.serializer(), body)
        } finally {
            connection.disconnect()
        }
    }

    private suspend fun resumePendingDownload(): Boolean {
        val id = UpdatePreferences.pendingDownloadId(context)
        if (id < 0) return false
        val payload = UpdatePreferences.pendingUpdateJson(context)
            ?: run {
                UpdatePreferences.clearPendingDownload(context)
                return false
            }
        val update = runCatching {
            json.decodeFromString(AvailableUpdate.serializer(), payload)
        }.getOrElse {
            UpdatePreferences.clearPendingDownload(context)
            return false
        }
        val status = queryDownload(id)
        if (status == null) {
            UpdatePreferences.clearPendingDownload(context)
            return false
        }
        val total = status.total.takeIf { it > 0 } ?: update.artifact.size
        return when (status.status) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                val path = status.localUri?.let { uri -> Uri.parse(uri).path }
                if (path == null || !finishVerified(File(path), update)) {
                    UpdatePreferences.clearPendingDownload(context)
                    false
                } else {
                    _state.value = UpdateState.Ready(update, path)
                    true
                }
            }

            DownloadManager.STATUS_FAILED -> {
                UpdatePreferences.clearPendingDownload(context)
                _state.value = UpdateState.Error("The update download failed.")
                true
            }

            else -> {
                _state.value = UpdateState.Downloading(update, status.downloaded, total)
                startPolling(id, update)
                true
            }
        }
    }

    private fun startPolling(id: Long, update: AvailableUpdate) {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val status = queryDownload(id)
                if (status == null) {
                    UpdatePreferences.clearPendingDownload(context)
                    _state.value = UpdateState.Error("The update download was removed.")
                    return@launch
                }
                val total = status.total.takeIf { it > 0 } ?: update.artifact.size
                when (status.status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val path = status.localUri?.let { uri -> Uri.parse(uri).path }
                        if (path == null || !finishVerified(File(path), update)) {
                            UpdatePreferences.clearPendingDownload(context)
                        } else {
                            _state.value = UpdateState.Ready(update, path)
                        }
                        return@launch
                    }

                    DownloadManager.STATUS_FAILED -> {
                        UpdatePreferences.clearPendingDownload(context)
                        _state.value = UpdateState.Error("The update download failed.")
                        return@launch
                    }

                    else -> {
                        _state.value = UpdateState.Downloading(update, status.downloaded, total)
                    }
                }
                delay(750)
            }
        }
    }

    private suspend fun finishVerified(file: File, update: AvailableUpdate): Boolean {
        _state.value = UpdateState.Downloading(update, update.artifact.size, update.artifact.size)
        val sizeOk = file.isFile && file.length() == update.artifact.size
        val hashOk = sizeOk && sha256(file).equals(update.artifact.sha256, ignoreCase = true)
        if (!sizeOk || !hashOk) {
            file.delete()
            _state.value = UpdateState.Error("The update failed verification. Try again.")
            return false
        }
        val apkError = validateApk(file, update)
        if (apkError != null) {
            file.delete()
            _state.value = UpdateState.Error(apkError)
            return false
        }
        UpdatePreferences.setPendingFile(context, file.absolutePath)
        return true
    }

    private fun validateApk(file: File, update: AvailableUpdate): String? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archive = packageManager.getPackageArchiveInfo(file.absolutePath, flags)
            ?: return "The downloaded file is not a valid APK."
        if (archive.packageName != context.packageName) {
            return "The downloaded APK has the wrong package name."
        }
        val archiveCode = PackageInfoCompat.getLongVersionCode(archive)
        if (archiveCode != update.versionCode) {
            return "The downloaded APK has the wrong version."
        }
        if (archiveCode <= BuildConfig.VERSION_CODE) {
            return "The downloaded APK is not newer than this install."
        }

        val installed = runCatching {
            packageManager.getPackageInfo(context.packageName, flags)
        }.getOrNull() ?: return "Could not read this app's signature."
        val archiveSigners = signerDigests(archive)
        val installedSigners = signerDigests(installed)
        if (archiveSigners.isEmpty() || archiveSigners != installedSigners) {
            return "The downloaded APK is not signed by the Dsyphr release key."
        }
        return null
    }

    private fun signerDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()
        return signatures
            .map { signature -> sha256(signature.toByteArray()) }
            .toSet()
    }

    private suspend fun sha256(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(128 * 1024).use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun queryDownload(id: Long): DownloadStatus? {
        val cursor = downloadManager?.query(DownloadManager.Query().setFilterById(id))
            ?: return null
        cursor.use {
            if (!it.moveToFirst()) return null
            fun value(column: String): Long {
                val index = it.getColumnIndex(column)
                return if (index >= 0) it.getLong(index) else -1L
            }
            val localIndex = it.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
            return DownloadStatus(
                status = value(DownloadManager.COLUMN_STATUS).toInt(),
                downloaded = value(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
                total = value(DownloadManager.COLUMN_TOTAL_SIZE_BYTES),
                localUri = if (localIndex >= 0) it.getString(localIndex) else null,
            )
        }
    }

    private fun openUnknownSourcesSettings() {
        val packageUri = Uri.parse("package:${context.packageName}")
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    private fun checkPostUpdate() {
        val current = BuildConfig.VERSION_CODE.toLong()
        val last = UpdatePreferences.lastRunVersion(context)
        if (last == 0L) {
            UpdatePreferences.setLastRunVersion(context, current)
            return
        }
        when {
            current > last -> {
                val notes = UpdatePreferences.updateNotesFor(context, current)
                    ?: "Dsyphr has been updated to ${BuildConfig.VERSION_NAME}."
                _changelog.value = ChangelogInfo(BuildConfig.VERSION_NAME, notes)
            }

            current < last -> UpdatePreferences.setLastRunVersion(context, current)

            else -> UpdatePreferences.clearUpdateNotes(context)
        }
    }

    /**
     * Keep the pending/verified update, but remove old downloaded APKs after a
     * day. The delay avoids touching a file DownloadManager is still writing.
     */
    private fun cleanupOldDownloads() {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return
        val keep = UpdatePreferences.pendingFilePath(context)
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dir.listFiles()
            ?.filter { file ->
                file.isFile &&
                    file.name.startsWith(DOWNLOAD_PREFIX) &&
                    file.extension.equals("apk", ignoreCase = true) &&
                    file.absolutePath != keep &&
                    file.lastModified() < cutoff
            }
            ?.forEach { runCatching { it.delete() } }
    }

    /** Drop a pending update once its version is already installed. */
    private fun clearInstalledPending() {
        val payload = UpdatePreferences.pendingUpdateJson(context) ?: return
        val update = runCatching {
            json.decodeFromString(AvailableUpdate.serializer(), payload)
        }.getOrNull() ?: return
        if (update.versionCode <= BuildConfig.VERSION_CODE) {
            UpdatePreferences.pendingFilePath(context)?.let { path ->
                runCatching { File(path).delete() }
            }
            UpdatePreferences.clearPendingDownload(context)
        }
    }

    private fun clearPendingFiles() {
        UpdatePreferences.pendingFilePath(context)?.let { path ->
            runCatching { File(path).delete() }
        }
        UpdatePreferences.clearPendingDownload(context)
    }

    private fun networkAccess(): NetworkAccess {
        val manager = context.getSystemService(ConnectivityManager::class.java)
            ?: return NetworkAccess.NoNetwork
        val network = manager.activeNetwork ?: return NetworkAccess.NoNetwork
        val capabilities = manager.getNetworkCapabilities(network)
            ?: return NetworkAccess.NoNetwork
        if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return NetworkAccess.NoNetwork
        }
        if (UpdatePreferences.wifiOnly.value && manager.isActiveNetworkMetered) {
            return NetworkAccess.MeteredBlocked
        }
        return NetworkAccess.Ok
    }

    private fun formatMb(bytes: Long): String = String.format(Locale.US, "%.0f MB", bytes / 1_000_000.0)

    private enum class NetworkAccess { Ok, NoNetwork, MeteredBlocked }

    private data class DownloadStatus(val status: Int, val downloaded: Long, val total: Long, val localUri: String?)
}
