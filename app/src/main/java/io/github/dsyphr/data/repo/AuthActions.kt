package io.github.dsyphr.data.repo

interface AuthActions {
    suspend fun signInWithGoogle()
    suspend fun signInWithGoogleIdToken(idToken: String, nonce: String)
}
