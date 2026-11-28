package io.github.dsyphr.data.repo

import io.github.dsyphr.data.model.ProfileDto

interface SettingsProfileSource {
    suspend fun currentProfile(): ProfileDto?
    suspend fun isUsernameAvailable(username: String): Boolean
    suspend fun updateUsername(username: String)
    suspend fun updateLanguage(floresTag: String)
}

interface SettingsAuthSource {
    fun currentEmail(): String?
    suspend fun signOut()
}

interface AccountDeleter {
    suspend fun deleteAccount()
}
