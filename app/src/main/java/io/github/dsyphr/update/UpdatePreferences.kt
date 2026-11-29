package io.github.dsyphr.update

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Local updater state. Updates are Wi-Fi-only by default; the user can opt into
 * mobile data in Settings.
 */
object UpdatePreferences {
    private const val PREFS = "dsyphr_updates"
    private const val KEY_WIFI_ONLY = "wifi_only"
    private const val KEY_LAST_CHECK = "last_check_at"
    private const val KEY_LAST_RUN_VERSION = "last_run_version"
    private const val KEY_PENDING_DOWNLOAD = "pending_download_id"
    private const val KEY_PENDING_UPDATE = "pending_update_json"
    private const val KEY_PENDING_FILE = "pending_file_path"
    private const val KEY_UPDATE_NOTES_VERSION = "update_notes_version"
    private const val KEY_UPDATE_NOTES_NAME = "update_notes_name"
    private const val KEY_UPDATE_NOTES = "update_notes"

    private val _wifiOnly = MutableStateFlow(true)
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    fun load(context: Context) {
        _wifiOnly.value = prefs(context).getBoolean(KEY_WIFI_ONLY, true)
    }

    fun setWifiOnly(context: Context, enabled: Boolean) {
        _wifiOnly.value = enabled
        prefs(context).edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
    }

    fun lastCheckAt(context: Context): Long = prefs(context).getLong(KEY_LAST_CHECK, 0L)

    fun setLastCheckAt(context: Context, value: Long) {
        prefs(context).edit().putLong(KEY_LAST_CHECK, value).apply()
    }

    fun lastRunVersion(context: Context): Long = prefs(context).getLong(KEY_LAST_RUN_VERSION, 0L)

    fun setLastRunVersion(context: Context, value: Long) {
        prefs(context).edit().putLong(KEY_LAST_RUN_VERSION, value).apply()
    }

    fun pendingDownloadId(context: Context): Long = prefs(context).getLong(KEY_PENDING_DOWNLOAD, -1L)

    fun pendingUpdateJson(context: Context): String? = prefs(context).getString(KEY_PENDING_UPDATE, null)

    fun pendingFilePath(context: Context): String? = prefs(context).getString(KEY_PENDING_FILE, null)

    fun setPendingDownload(context: Context, id: Long, updateJson: String) {
        prefs(context).edit()
            .putLong(KEY_PENDING_DOWNLOAD, id)
            .putString(KEY_PENDING_UPDATE, updateJson)
            .remove(KEY_PENDING_FILE)
            .apply()
    }

    fun setPendingFile(context: Context, path: String) {
        prefs(context).edit().putString(KEY_PENDING_FILE, path).apply()
    }

    fun clearPendingDownload(context: Context) {
        prefs(context).edit()
            .remove(KEY_PENDING_DOWNLOAD)
            .remove(KEY_PENDING_UPDATE)
            .remove(KEY_PENDING_FILE)
            .apply()
    }

    fun setUpdateNotes(context: Context, versionCode: Long, versionName: String, notes: String) {
        prefs(context).edit()
            .putLong(KEY_UPDATE_NOTES_VERSION, versionCode)
            .putString(KEY_UPDATE_NOTES_NAME, versionName)
            .putString(KEY_UPDATE_NOTES, notes)
            .apply()
    }

    fun updateNotesFor(context: Context, versionCode: Long): String? {
        val prefs = prefs(context)
        if (prefs.getLong(KEY_UPDATE_NOTES_VERSION, -1L) != versionCode) return null
        return prefs.getString(KEY_UPDATE_NOTES, null)?.takeIf { it.isNotBlank() }
    }

    fun clearUpdateNotes(context: Context) {
        prefs(context).edit()
            .remove(KEY_UPDATE_NOTES_VERSION)
            .remove(KEY_UPDATE_NOTES_NAME)
            .remove(KEY_UPDATE_NOTES)
            .apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
