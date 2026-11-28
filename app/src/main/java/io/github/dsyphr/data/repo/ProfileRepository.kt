package io.github.dsyphr.data.repo

import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.model.ProfileDto
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ProfileRepository : ChatProfileSource, ProfileDirectory, SettingsProfileSource {

    private val supabase = SupabaseProvider.supabase

    override suspend fun currentProfile(): ProfileDto? {
        val id = SupabaseProvider.currentUserId() ?: return null
        return supabase.postgrest.from("profiles")
            .select(Columns.list("id", "username", "language")) { filter { eq("id", id) } }
            .decodeSingleOrNull()
    }

    override suspend fun findById(id: String): ProfileDto? =
        supabase.postgrest.from("profiles")
            .select(Columns.list("id", "username")) { filter { eq("id", id) } }
            .decodeSingleOrNull()

    override suspend fun findByUsername(username: String): ProfileDto? =
        supabase.postgrest.from("profiles")
            .select(Columns.list("id", "username")) { filter { eq("username", username.trim()) } }
            .decodeSingleOrNull()

    override suspend fun isUsernameAvailable(username: String): Boolean =
        supabase.postgrest.rpc(
            "username_available",
            buildJsonObject { put("candidate", username.trim()) },
        ).decodeAs()

    override suspend fun updateUsername(username: String) {
        val id = SupabaseProvider.currentUserId() ?: return
        supabase.postgrest.from("profiles")
            .update({ set("username", username.trim()) }) {
                filter { eq("id", id) }
            }
    }

    override suspend fun updateLanguage(floresTag: String) {
        val id = SupabaseProvider.currentUserId() ?: return
        supabase.postgrest.from("profiles")
            .update({ set("language", floresTag) }) {
                filter { eq("id", id) }
            }
    }
}
