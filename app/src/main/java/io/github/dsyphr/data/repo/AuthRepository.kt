package io.github.dsyphr.data.repo

import io.github.dsyphr.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.OAuthProvider
import io.github.jan.supabase.auth.providers.invoke
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AuthRepository : AuthSessionSource, SettingsAuthSource, AuthActions {

    private val supabase = SupabaseProvider.supabase

    override val sessionStatus: StateFlow<SessionStatus> get() = supabase.auth.sessionStatus

    override fun currentEmail(): String? = currentUser()?.email

    override fun currentUser(): UserInfo? = supabase.auth.currentUserOrNull()

    override fun currentUserId(): String? = currentUser()?.id

    override suspend fun signIn(email: String, password: String) {
        supabase.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
    }

    override suspend fun signUp(email: String, password: String, username: String): UserInfo? =
        supabase.auth.signUpWith(Email, redirectUrl = SupabaseProvider.AUTH_REDIRECT) {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject {
                put("username", username.trim())
            }
        }

    /** Opens the Supabase Google OAuth URL in a Custom Tab (PKCE flow). */
    override suspend fun signInWithGoogle() {
        supabase.auth.signInWith(OAuthProvider("google"))
    }

    override suspend fun resendSignupConfirmation(email: String) {
        supabase.auth.resendEmail(
            type = io.github.jan.supabase.auth.OtpType.Email.SIGNUP,
            email = email.trim(),
            redirectUrl = SupabaseProvider.AUTH_REDIRECT,
        )
    }

    override suspend fun signOut() {
        supabase.auth.signOut()
    }
}
