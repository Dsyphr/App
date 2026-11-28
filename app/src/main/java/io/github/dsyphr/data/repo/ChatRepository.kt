package io.github.dsyphr.data.repo

import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.model.ChatDto
import io.github.dsyphr.data.model.MessageDto
import io.github.dsyphr.data.model.NewMessageDto
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator

fun generateChatId(uid1: String, uid2: String): String =
    if (uid1 < uid2) "${uid1}_${uid2}" else "${uid2}_${uid1}"

class ChatRepository {

    companion object {
        const val PAGE_SIZE = 40
    }

    private val supabase = SupabaseProvider.supabase

    suspend fun ensureChat(uid1: String, uid2: String): String {
        val id = generateChatId(uid1, uid2)
        val userA = minOf(uid1, uid2)
        val userB = maxOf(uid1, uid2)
        supabase.postgrest.from("chats").upsert(ChatDto(id, userA, userB)) {
            onConflict = "id"
        }
        return id
    }

    suspend fun messages(
        chatId: String,
        before: String? = null,
        limit: Int = PAGE_SIZE,
    ): List<MessageDto> =
        supabase.postgrest.from("messages")
            .select {
                filter {
                    eq("chat_id", chatId)
                    if (before != null) lt("created_at", before)
                }
                order("created_at", Order.DESCENDING)
                limit(limit.toLong())
            }
            .decodeList()

    suspend fun sendMessage(
        chatId: String,
        senderId: String,
        body: String,
        engBody: String? = null,
    ): MessageDto =
        supabase.postgrest.from("messages")
            .insert(
                NewMessageDto(
                    chatId = chatId,
                    senderId = senderId,
                    body = body,
                    engBody = engBody,
                )
            ) { select() }
            .decodeSingle()

    suspend fun updateEngBody(messageId: String, engBody: String) {
        supabase.postgrest.from("messages")
            .update({ set("eng_body", engBody) }) {
                filter { eq("id", messageId) }
            }
    }

    suspend fun markRead(messageId: String) {
        supabase.postgrest.from("messages")
            .update({ set("read_at", java.time.Instant.now().toString()) }) {
                filter { eq("id", messageId) }
            }
    }

    /** Marks every unread incoming message in the chat as read in one update. */
    suspend fun markChatRead(chatId: String, currentUserId: String) {
        supabase.postgrest.from("messages")
            .update({ set("read_at", java.time.Instant.now().toString()) }) {
                filter {
                    eq("chat_id", chatId)
                    neq("sender_id", currentUserId)
                    filter("read_at", FilterOperator.IS, "null")
                }
            }
    }
}
