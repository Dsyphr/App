package io.github.dsyphr.data.repo

import io.github.dsyphr.data.model.ProfileDto

/** Minimal profile read used by the chat presentation layer. */
interface ChatProfileSource {
    suspend fun currentProfile(): ProfileDto?
}
