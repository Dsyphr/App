package io.github.dsyphr.data.repo

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.messaging.FirebaseMessaging
import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.model.DeviceTokenDto
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Registers the FCM token with Supabase. Tokens received before login are kept
 * in SharedPreferences and flushed once a session exists.
 */
object PushRepository {

    private const val PREFS = "dsyphr_push"
    private const val PENDING_TOKEN = "pending_token"
    private const val LAST_TOKEN = "last_token"
    private const val LAST_SYNC = "last_sync"
    private const val SYNC_INTERVAL_MS = 24L * 60L * 60L * 1000L

    /**
     * Registers the current token at most once a day unless it rotated. The
     * server also prunes old tokens, so a launch does not create a write per
     * app start.
     */
    suspend fun registerCurrentToken(context: Context) {
        val userId = SupabaseProvider.currentUserId() ?: return
        val token = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
            ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastToken = prefs.getString(LAST_TOKEN, null)
        val lastSync = prefs.getLong(LAST_SYNC, 0L)
        if (token == lastToken && System.currentTimeMillis() - lastSync < SYNC_INTERVAL_MS) return
        register(userId, token)
        markSynced(prefs, token)
    }

    suspend fun register(userId: String, token: String) {
        withContext(Dispatchers.IO) {
            SupabaseProvider.supabase.postgrest.from("device_tokens").upsert(
                DeviceTokenDto(userId = userId, token = token),
            ) {
                onConflict = "user_id,token"
            }
        }
    }

    suspend fun unregisterCurrentToken(context: Context) {
        val userId = SupabaseProvider.currentUserId() ?: return
        val token = runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
            ?: return
        withContext(Dispatchers.IO) {
            SupabaseProvider.supabase.postgrest.from("device_tokens").delete {
                filter {
                    eq("user_id", userId)
                    eq("token", token)
                }
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(PENDING_TOKEN)
            .remove(LAST_TOKEN)
            .remove(LAST_SYNC)
            .apply()
    }

    /** Called from FirebaseMessagingService.onNewToken. */
    fun onNewToken(context: Context, token: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(PENDING_TOKEN, token).apply()
        if (SupabaseProvider.currentUserId() != null) {
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                flushPending(context)
            }
        }
    }

    suspend fun flushPending(context: Context) {
        val userId = SupabaseProvider.currentUserId() ?: return
        val token = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(PENDING_TOKEN, null) ?: return
        register(userId, token)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().remove(PENDING_TOKEN).apply()
        markSynced(prefs, token)
    }

    private fun markSynced(prefs: SharedPreferences, token: String) {
        prefs.edit()
            .putString(LAST_TOKEN, token)
            .putLong(LAST_SYNC, System.currentTimeMillis())
            .apply()
    }
}
