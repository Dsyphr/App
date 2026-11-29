package io.github.dsyphr.data.repo

import io.github.dsyphr.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.OAuthProvider
import io.github.jan.supabase.auth.providers.invoke
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.coroutines.flow.StateFlow

class AuthRepository : AuthSessionSource, SettingsAuthSource, AuthActions {

    private val supabase = SupabaseProvider.supabase

    override val sessionStatus: StateFlow<SessionStatus> get() = supabase.auth.sessionStatus

    override fun currentEmail(): String? = currentUser()?.email

    fun currentUser(): UserInfo? = supabase.auth.currentUserOrNull()

    override fun currentUserId(): String? = currentUser()?.id

    /** Opens the Supabase Google OAuth URL in a Custom Tab (PKCE flow). */
    override suspend fun signInWithGoogle() {
        supabase.auth.signInWith(OAuthProvider("google"))
    }

    override suspend fun signOut() {
        supabase.auth.signOut()
    }
}
