package io.github.dsyphr.data

import android.app.Activity
import android.content.MutableContextWrapper
import android.util.Base64
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.security.MessageDigest
import java.security.SecureRandom

sealed interface GoogleSignInResult {
    data class Success(val idToken: String, val nonce: String) : GoogleSignInResult
    data object Cancelled : GoogleSignInResult
    data class Unavailable(val message: String) : GoogleSignInResult
}

/**
 * Native Google account picker through Credential Manager and the Google ID
 * token flow. Supabase verifies the token, so the app still uses Supabase Auth
 * as the session owner.
 */
object NativeGoogleSignIn {
    private const val TAG = "DsyphrGoogle"

    suspend fun signIn(activity: Activity, serverClientId: String): GoogleSignInResult {
        if (serverClientId.isBlank()) {
            return GoogleSignInResult.Unavailable("Google web client ID is not configured")
        }

        val nonce = generateNonce()
        // Supabase hashes the nonce it receives and compares it with the ID
        // token claim, so Google must receive the SHA-256 hex value while the
        // raw nonce goes to Supabase.
        val googleNonce = sha256Hex(nonce)
        val credentialManager = CredentialManager.create(activity)
        val context = MutableContextWrapper(activity)

        suspend fun request(option: androidx.credentials.CredentialOption): GoogleSignInResult {
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()
            return try {
                val response = credentialManager.getCredential(
                    request = request,
                    context = context,
                )
                val credential = response.credential
                if (
                    credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    GoogleSignInResult.Success(googleCredential.idToken, nonce)
                } else {
                    GoogleSignInResult.Unavailable("Unexpected Google credential type")
                }
            } catch (_: GetCredentialCancellationException) {
                GoogleSignInResult.Cancelled
            } catch (error: NoCredentialException) {
                Log.w(TAG, "No Google credential for this option", error)
                GoogleSignInResult.Unavailable("No Google account is available on this device")
            } catch (error: GoogleIdTokenParsingException) {
                Log.w(TAG, "Invalid Google ID token", error)
                GoogleSignInResult.Unavailable("Google returned an invalid credential")
            } catch (error: GetCredentialException) {
                Log.w(TAG, "Credential Manager failed", error)
                GoogleSignInResult.Unavailable(error.message ?: "Google sign-in is unavailable")
            }
        }

        val first = request(
            GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(false)
                .setNonce(googleNonce)
                .build()
        )
        if (first !is GoogleSignInResult.Unavailable) return first

        // No eligible account in the bottom sheet: try the explicit button
        // flow, which can also add an account before returning a token.
        return request(
            GetSignInWithGoogleOption.Builder(serverClientId)
                .setNonce(googleNonce)
                .build()
        )
    }

    private fun generateNonce(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(
            bytes,
            Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING,
        )
    }

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
