package io.github.dsyphr.data.repo

import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.model.BlockDto
import io.github.dsyphr.data.model.BlockedUser
import io.github.dsyphr.data.model.ProfileDto
import io.github.dsyphr.data.model.ReportDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest

interface SafetyRepository {
    suspend fun block(userId: String)
    suspend fun unblock(userId: String)
    suspend fun blockedUsers(): List<BlockedUser>
    suspend fun report(userId: String, reason: String, details: String?)
}

class SupabaseSafetyRepository(
    private val supabase: SupabaseClient = SupabaseProvider.supabase,
    private val currentUserId: () -> String? = { SupabaseProvider.currentUserId() },
) : SafetyRepository {

    private fun me(): String = currentUserId()
        ?: error("You need to be signed in")

    override suspend fun block(userId: String) {
        supabase.postgrest.from("blocks").upsert(
            BlockDto(blockerId = me(), blockedId = userId),
        ) {
            onConflict = "blocker_id,blocked_id"
        }
    }

    override suspend fun unblock(userId: String) {
        supabase.postgrest.from("blocks").delete {
            filter {
                eq("blocker_id", me())
                eq("blocked_id", userId)
            }
        }
    }

    override suspend fun blockedUsers(): List<BlockedUser> {
        val blocks = supabase.postgrest.from("blocks")
            .select { filter { eq("blocker_id", me()) } }
            .decodeList<BlockDto>()
        if (blocks.isEmpty()) return emptyList()
        val profiles = supabase.postgrest.from("profiles")
            .select()
            .decodeList<ProfileDto>()
            .associateBy { it.id }
        return blocks.mapNotNull { block ->
            profiles[block.blockedId]?.let { BlockedUser(it.id, it.username) }
        }.sortedBy { it.username.lowercase() }
    }

    override suspend fun report(userId: String, reason: String, details: String?) {
        supabase.postgrest.from("reports").insert(
            ReportDto(
                reporterId = me(),
                reportedId = userId,
                reason = reason,
                details = details?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
    }
}
