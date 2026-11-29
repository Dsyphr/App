package io.github.dsyphr.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.russhwolf.settings.SharedPreferencesSettings
import io.github.dsyphr.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
import io.github.jan.supabase.auth.MemorySessionManager
import io.github.jan.supabase.auth.SessionManager
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime

object SupabaseProvider {

    const val AUTH_SCHEME = "io.github.dsyphr"
    const val AUTH_HOST = "login-callback"
    const val AUTH_REDIRECT = "$AUTH_SCHEME://$AUTH_HOST"

    @Volatile
    private var client: SupabaseClient? = null

    val isConfigured: Boolean
        get() = BuildConfig.SUPABASE_URL.isNotBlank() &&
            BuildConfig.SUPABASE_PUBLISHABLE_KEY.isNotBlank() &&
            !BuildConfig.SUPABASE_PUBLISHABLE_KEY.contains("YOUR_", ignoreCase = true)

    @Synchronized
    fun init(context: Context) {
        if (!isConfigured || client != null) return
        val appContext = context.applicationContext
        client = createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        ) {
            install(Auth) {
                scheme = AUTH_SCHEME
                host = AUTH_HOST
                flowType = FlowType.PKCE
                sessionManager = secureSessionManager(appContext)
            }
            install(Postgrest)
            install(Realtime)
            install(Functions)
        }
    }

    val supabase: SupabaseClient
        get() = client ?: error("Supabase is not configured")

    fun currentUserId(): String? = client?.auth?.currentUserOrNull()?.id

    /**
     * Supabase's default session manager is plaintext. The session tokens are
     * kept in an AES-GCM EncryptedSharedPreferences file instead. If the
     * keystore is unavailable we keep the session in memory and require a new
     * sign-in rather than writing tokens in the clear.
     */
    private fun secureSessionManager(context: Context): SessionManager = runCatching {
        // Remove the legacy plaintext session file from earlier builds.
        context.deleteSharedPreferences("io.github.dsyphr_preferences")
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val prefs: SharedPreferences = EncryptedSharedPreferences.create(
            context,
            "dsyphr_auth_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
        SettingsSessionManager(SharedPreferencesSettings(prefs))
    }.getOrElse { error ->
        Log.e("Dsyphr", "Secure session storage unavailable; using memory", error)
        MemorySessionManager()
    }

    fun sessionStatus() = supabase.auth.sessionStatus

    fun handleDeeplinks(intent: Intent) {
        client?.handleDeeplinks(intent)
    }
}
