package io.github.dsyphr.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant

@Serializable
data class ProfileDto(
    val id: String,
    val username: String,
    val language: String = "hin_Deva",
)

@Serializable
data class ContactSummaryDto(
    @SerialName("contact_id") val contactId: String,
    val username: String,
    @SerialName("last_body") val lastBody: String? = null,
    @SerialName("last_eng_body") val lastEngBody: String? = null,
    @SerialName("last_sender_id") val lastSenderId: String? = null,
    @SerialName("last_created_at") val lastCreatedAt: String? = null,
    @SerialName("last_read_at") val lastReadAt: String? = null,
)

@Serializable
data class MessageDto(
    val id: String,
    @SerialName("chat_id") val chatId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("eng_body") val engBody: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("read_at") val readAt: String? = null,
)

@Serializable
data class NewMessageDto(
    @SerialName("chat_id") val chatId: String,
    @SerialName("sender_id") val senderId: String,
    val body: String,
    @SerialName("eng_body") val engBody: String? = null,
)

@Serializable
data class ChatDto(
    val id: String,
    @SerialName("user_a") val userA: String,
    @SerialName("user_b") val userB: String,
)

@Serializable
data class ContactDto(
    @SerialName("owner_id") val ownerId: String,
    @SerialName("contact_id") val contactId: String,
)

@Serializable
data class DeviceTokenDto(
    @SerialName("user_id") val userId: String,
    val token: String,
    val platform: String = "android",
)

/** UI model used by the contacts list and chat cards. */
data class ChatMessage(
    val id: String = "",
    val body: String,
    val senderId: String,
    val createdAt: Long,
    val engBody: String? = null,
    val readAt: String? = null,
)

fun MessageDto.toChatMessage(): ChatMessage = ChatMessage(
    id = id,
    body = body,
    senderId = senderId,
    createdAt = createdAt.toEpochMillis(),
    engBody = engBody,
    readAt = readAt,
)

fun String.toEpochMillis(): Long =
    runCatching { Instant.parse(this).toEpochMilli() }.getOrDefault(0L)

@Serializable
data class BlockDto(
    @SerialName("blocker_id") val blockerId: String,
    @SerialName("blocked_id") val blockedId: String,
)

@Serializable
data class ReportDto(
    @SerialName("reporter_id") val reporterId: String,
    @SerialName("reported_id") val reportedId: String,
    val reason: String,
    val details: String? = null,
)

data class BlockedUser(
    val id: String,
    val username: String,
)
