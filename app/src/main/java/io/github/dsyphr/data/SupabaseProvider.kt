package io.github.dsyphr.data

import android.content.Intent
import io.github.dsyphr.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.FlowType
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
    fun init() {
        if (!isConfigured || client != null) return
        client = createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
        ) {
            install(Auth) {
                scheme = AUTH_SCHEME
                host = AUTH_HOST
                flowType = FlowType.PKCE
            }
            install(Postgrest)
            install(Realtime)
            install(Functions)
        }
    }

    val supabase: SupabaseClient
        get() = client ?: error("Supabase is not configured")

    fun currentUserId(): String? = client?.auth?.currentUserOrNull()?.id

    fun sessionStatus() = supabase.auth.sessionStatus

    fun handleDeeplinks(intent: Intent) {
        client?.handleDeeplinks(intent)
    }
}
