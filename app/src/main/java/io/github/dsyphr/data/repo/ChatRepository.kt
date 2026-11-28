package io.github.dsyphr.data.repo

import io.github.dsyphr.data.model.ChatDto
import io.github.dsyphr.data.model.MessageDto
import io.github.dsyphr.data.model.NewMessageDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeOldRecord
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

fun generateChatId(uid1: String, uid2: String): String =
    if (uid1 < uid2) "${uid1}_${uid2}" else "${uid2}_${uid1}"

/** A change delivered by the chat's Realtime subscription. */
sealed interface MessageChange {
    data class Upserted(val message: MessageDto) : MessageChange
    data class Deleted(val id: String) : MessageChange
}

interface ChatRepository {

    companion object {
        const val PAGE_SIZE = 40
    }

    suspend fun ensureChat(uid1: String, uid2: String): String

    suspend fun messages(
        chatId: String,
        before: String? = null,
        limit: Int = PAGE_SIZE,
    ): List<MessageDto>

    suspend fun sendMessage(
        chatId: String,
        senderId: String,
        body: String,
        engBody: String? = null,
    ): MessageDto

    suspend fun updateEngBody(messageId: String, engBody: String)

    /** Marks every unread incoming message in the chat as read. */
    suspend fun markChatRead(chatId: String, currentUserId: String)

    /**
     * Cold flow of inserts, updates and deletes. The implementation owns the
     * channel and unsubscribes when the collector is cancelled.
     */
    fun observeMessages(chatId: String): Flow<MessageChange>
}

class SupabaseChatRepository(
    private val supabase: SupabaseClient,
) : ChatRepository {

    override suspend fun ensureChat(uid1: String, uid2: String): String {
        val id = generateChatId(uid1, uid2)
        supabase.postgrest.from("chats").upsert(
            ChatDto(id, minOf(uid1, uid2), maxOf(uid1, uid2))
        ) {
            onConflict = "id"
        }
        return id
    }

    override suspend fun messages(
        chatId: String,
        before: String?,
        limit: Int,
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

    override suspend fun sendMessage(
        chatId: String,
        senderId: String,
        body: String,
        engBody: String?,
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

    override suspend fun updateEngBody(messageId: String, engBody: String) {
        supabase.postgrest.from("messages")
            .update({ set("eng_body", engBody) }) {
                filter { eq("id", messageId) }
            }
    }

    override suspend fun markChatRead(chatId: String, currentUserId: String) {
        supabase.postgrest.from("messages")
            .update({ set("read_at", Instant.now().toString()) }) {
                filter {
                    eq("chat_id", chatId)
                    neq("sender_id", currentUserId)
                    filter("read_at", FilterOperator.IS, "null")
                }
            }
    }

    override fun observeMessages(chatId: String): Flow<MessageChange> = flow {
        val channel = supabase.channel("messages:$chatId:${UUID.randomUUID()}")
        val changes = channel.postgresChangeFlow<PostgresAction>("public") {
            table = "messages"
            filter("chat_id", FilterOperator.EQ, chatId)
        }
        try {
            channel.subscribe(blockUntilSubscribed = true)
            changes.collect { action ->
                when (action) {
                    is PostgresAction.Insert ->
                        emit(MessageChange.Upserted(action.decodeRecord<MessageDto>()))

                    is PostgresAction.Update ->
                        emit(MessageChange.Upserted(action.decodeRecord<MessageDto>()))

                    is PostgresAction.Delete ->
                        emit(MessageChange.Deleted(action.decodeOldRecord<MessageDto>().id))

                    is PostgresAction.Select -> Unit
                }
            }
        } finally {
            withContext(NonCancellable) {
                runCatching { channel.unsubscribe() }
            }
        }
    }
}
