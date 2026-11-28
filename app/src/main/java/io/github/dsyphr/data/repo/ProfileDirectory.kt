package io.github.dsyphr.data.repo

import io.github.dsyphr.data.model.ProfileDto

interface ProfileDirectory {
    suspend fun findByUsername(username: String): ProfileDto?
    suspend fun findById(id: String): ProfileDto?
    suspend fun isUsernameAvailable(username: String): Boolean
}
