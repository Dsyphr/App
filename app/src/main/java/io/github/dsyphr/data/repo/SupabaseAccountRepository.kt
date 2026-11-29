package io.github.dsyphr.data.repo

import io.github.dsyphr.data.SupabaseProvider
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.functions.functions
import io.ktor.http.isSuccess

/**
 * Deletes the signed-in user through the `delete-account` Edge Function.
 *
 * The function derives the user from the caller's JWT, so a client can only
 * delete its own account. Deleting the auth user cascades the profile,
 * contacts, chats, messages and device tokens in the database.
 */
class SupabaseAccountRepository : AccountDeleter {

    override suspend fun deleteAccount() {
        val response = SupabaseProvider.supabase.functions.invoke("delete-account")
        if (!response.status.isSuccess()) {
            throw IllegalStateException(
                "Account deletion failed (HTTP ${response.status.value})",
            )
        }
        // The user no longer exists, so do not call the logout endpoint; just
        // drop the local session and let the app return to the login screen.
        SupabaseProvider.supabase.auth.clearSession()
    }
}
