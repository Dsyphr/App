package io.github.dsyphr.data.repo

import io.github.jan.supabase.auth.user.UserInfo

interface AuthActions {
    fun currentUser(): UserInfo?
    suspend fun signIn(email: String, password: String)
    suspend fun signUp(email: String, password: String, username: String): UserInfo?
    suspend fun signInWithGoogle()
    suspend fun resendSignupConfirmation(email: String)
}
