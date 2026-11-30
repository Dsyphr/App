package io.github.dsyphr.demo

import io.github.dsyphr.data.model.ContactSummaryDto
import io.github.dsyphr.data.model.MessageDto
import io.github.dsyphr.data.model.ProfileDto
import io.github.dsyphr.data.repo.AccountDeleter
import io.github.dsyphr.data.repo.AuthActions
import io.github.dsyphr.data.repo.AuthSessionSource
import io.github.dsyphr.data.repo.ChatProfileSource
import io.github.dsyphr.data.repo.ChatRepository
import io.github.dsyphr.data.repo.ContactsRepository
import io.github.dsyphr.data.repo.MessageChange
import io.github.dsyphr.data.repo.ProfileDirectory
import io.github.dsyphr.data.repo.PushTokenRegistrar
import io.github.dsyphr.data.repo.SafetyRepository
import io.github.dsyphr.data.repo.SettingsAuthSource
import io.github.dsyphr.data.repo.SettingsProfileSource
import io.github.dsyphr.data.repo.generateChatId
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter

const val DEMO_VIEWER_ID = "demo-aarav"
const val DEMO_VIEWER_USERNAME = "aarav.sharma"
const val DEMO_VIEWER_EMAIL = "aarav.sharma.demo@example.com"

private data class DemoProfile(val id: String, val username: String, val language: String)

private val demoProfiles = listOf(
    DemoProfile(DEMO_VIEWER_ID, DEMO_VIEWER_USERNAME, "hin_Deva"),
    DemoProfile("demo-priya", "priya.nair", "mal_Mlym"),
    DemoProfile("demo-rohan", "rohan.das", "ben_Beng"),
    DemoProfile("demo-meera", "meera.iyer", "tam_Taml"),
    DemoProfile("demo-ananya", "ananya.rao", "kan_Knda"),
    DemoProfile("demo-kabir", "kabir.singh", "pan_Guru"),
    DemoProfile("demo-diya", "diya.menon", "mal_Mlym"),
)

class DemoProfiles :
    ChatProfileSource,
    ProfileDirectory,
    SettingsProfileSource {
    private var viewerUsername = DEMO_VIEWER_USERNAME
    private var viewerLanguage = "hin_Deva"

    override suspend fun currentProfile(): ProfileDto = ProfileDto(DEMO_VIEWER_ID, viewerUsername, viewerLanguage)

    override suspend fun findById(id: String): ProfileDto? =
        demoProfiles.firstOrNull { it.id == id }?.let { ProfileDto(it.id, it.username, it.language) }

    override suspend fun findByUsername(username: String): ProfileDto? =
        demoProfiles.firstOrNull { it.username.equals(username.trim(), ignoreCase = true) }
            ?.let { ProfileDto(it.id, it.username, it.language) }

    override suspend fun isUsernameAvailable(username: String): Boolean =
        demoProfiles.none { it.username.equals(username.trim(), ignoreCase = true) }

    override suspend fun updateUsername(username: String) {
        viewerUsername = username.trim()
    }

    override suspend fun updateLanguage(floresTag: String) {
        viewerLanguage = floresTag
    }
}

class DemoAuth :
    AuthSessionSource,
    SettingsAuthSource,
    AuthActions {

    private val authenticated = SessionStatus.Authenticated(
        UserSession(
            accessToken = "demo-access",
            refreshToken = "demo-refresh",
            expiresIn = 3600,
            tokenType = "bearer",
        ),
    )
    private val status = MutableStateFlow<SessionStatus>(authenticated)

    override val sessionStatus: StateFlow<SessionStatus> = status.asStateFlow()

    override fun currentUserId(): String = DEMO_VIEWER_ID

    override fun currentEmail(): String = DEMO_VIEWER_EMAIL

    override suspend fun signOut() = Unit

    override suspend fun signInWithGoogle() = Unit

    override suspend fun signInWithGoogleIdToken(idToken: String, nonce: String) = Unit
}

class DemoContactsRepository : ContactsRepository {
    private val contacts = listOf(
        ContactSummaryDto(
            contactId = "demo-priya",
            username = "priya.nair",
            lastBody = "ഞാൻ ഇപ്പോൾ എത്തി.",
            lastEngBody = "I have arrived now.",
            lastSenderId = "demo-priya",
            lastCreatedAt = "2026-11-30T05:22:00Z",
            lastReadAt = "2026-11-30T05:22:00Z",
        ),
        ContactSummaryDto(
            contactId = "demo-meera",
            username = "meera.iyer",
            lastBody = "சரி, பிறகு பேசலாம்.",
            lastEngBody = "Okay, we will talk later.",
            lastSenderId = "demo-meera",
            lastCreatedAt = "2026-11-30T05:07:00Z",
            lastReadAt = "2026-11-30T05:07:00Z",
        ),
        ContactSummaryDto(
            contactId = "demo-rohan",
            username = "rohan.das",
            lastBody = "আমি এখন বাড়িতে আছি।",
            lastEngBody = "I am at home now.",
            lastSenderId = "demo-rohan",
            lastCreatedAt = "2026-11-30T04:54:00Z",
            lastReadAt = "2026-11-30T04:54:00Z",
        ),
        ContactSummaryDto(
            contactId = "demo-ananya",
            username = "ananya.rao",
            lastBody = "ನಾನು ಈಗ ಬರುತ್ತೇನೆ.",
            lastEngBody = "I am coming now.",
            lastSenderId = "demo-ananya",
            lastCreatedAt = "2026-11-30T04:50:00Z",
            lastReadAt = "2026-11-30T04:50:00Z",
        ),
        ContactSummaryDto(
            contactId = "demo-kabir",
            username = "kabir.singh",
            lastBody = "ਮੈਂ ਬਾਅਦ ਵਿੱਚ ਗੱਲ ਕਰਾਂਗਾ।",
            lastEngBody = "I will talk later.",
            lastSenderId = "demo-kabir",
            lastCreatedAt = "2026-11-30T04:45:00Z",
            lastReadAt = "2026-11-30T04:45:00Z",
        ),
        ContactSummaryDto(
            contactId = "demo-diya",
            username = "diya.menon",
            lastBody = "ok bye",
            lastEngBody = "Okay, bye.",
            lastSenderId = "demo-diya",
            lastCreatedAt = "2026-11-30T05:28:00Z",
            lastReadAt = "2026-11-30T05:28:00Z",
        ),
    )

    override suspend fun getContacts(): List<ContactSummaryDto> = contacts

    override suspend fun addContact(contactId: String) = Unit

    override suspend fun removeContact(contactId: String) = Unit

    override fun observeContactChanges(): Flow<Unit> = emptyFlow()
}

class DemoChatRepository : ChatRepository {
    private val messages = linkedMapOf<String, MutableList<MessageDto>>()
    private val changes = MutableSharedFlow<MessageChange>(extraBufferCapacity = 32)

    init {
        seed(
            "demo-priya",
            listOf(
                incoming(
                    "priya-1",
                    "demo-priya",
                    "ഹലോ ആരവ്! സുഖമാണോ?",
                    "Hello Aarav! Are you well?",
                    "2026-11-30T04:46:00Z",
                ),
                outgoing("priya-2", "मैं ठीक हूँ, धन्यवाद! तुम कैसी हो?", "2026-11-30T04:49:00Z"),
                incoming(
                    "priya-3",
                    "demo-priya",
                    "ഞാൻ കുറച്ച് തിരക്കിലാണ്, പക്ഷേ മികച്ചതാണ്.",
                    "I am a little busy, but doing well.",
                    "2026-11-30T04:52:00Z",
                ),
                outgoing("priya-4", "यह सुनकर अच्छा लगा। आज शाम मिल सकते हैं?", "2026-11-30T04:55:00Z"),
                incoming(
                    "priya-5",
                    "demo-priya",
                    "തീർച്ചയായും, ഏഴ് മണിക്ക് കാണാം.",
                    "Of course, see you at seven.",
                    "2026-11-30T04:58:00Z",
                ),
                outgoing("priya-6", "बढ़िया। हमेशा वाली जगह पर मिलते हैं।", "2026-11-30T05:01:00Z"),
                incoming(
                    "priya-7",
                    "demo-priya",
                    "ഞാൻ ഇപ്പോൾ പുറപ്പെട്ടു.",
                    "I have left now.",
                    "2026-11-30T05:04:00Z",
                ),
                outgoing("priya-8", "ठीक है, रास्ते में मिलते हैं।", "2026-11-30T05:07:00Z"),
                incoming(
                    "priya-9",
                    "demo-priya",
                    "ഞാൻ വഴിയിൽ എത്തി.",
                    "I have reached the way.",
                    "2026-11-30T05:10:00Z",
                ),
                outgoing("priya-10", "मैं भी पहुँच रहा हूँ।", "2026-11-30T05:13:00Z"),
                incoming("priya-11", "demo-priya", "ഞാൻ നിന്നെ കാണുന്നു.", "I see you.", "2026-11-30T05:16:00Z"),
                outgoing("priya-12", "मैं भी तुम्हें देख रहा हूँ।", "2026-11-30T05:19:00Z"),
                incoming("priya-13", "demo-priya", "ഞാൻ ഇപ്പോൾ എത്തി.", "I have arrived now.", "2026-11-30T05:22:00Z"),
            ),
        )
        seed(
            "demo-meera",
            listOf(
                incoming(
                    "meera-1",
                    "demo-meera",
                    "வணக்கம் ஆரவ்! எப்படி இருக்கிறீர்கள்?",
                    "Hello Aarav! How are you?",
                    "2026-11-30T04:25:00Z",
                ),
                outgoing("meera-2", "मैं ठीक हूँ, धन्यवाद! तुम कैसी हो?", "2026-11-30T04:28:00Z"),
                incoming(
                    "meera-3",
                    "demo-meera",
                    "நான் நலமாக இருக்கிறேன். இன்று மாலை பேசலாமா?",
                    "I am well. Shall we talk this evening?",
                    "2026-11-30T04:31:00Z",
                ),
                outgoing("meera-4", "हाँ, शाम को बात करते हैं।", "2026-11-30T04:34:00Z"),
                incoming(
                    "meera-5",
                    "demo-meera",
                    "நான் வேலை முடித்து விட்டேன்.",
                    "I have finished work.",
                    "2026-11-30T04:37:00Z",
                ),
                outgoing("meera-6", "बढ़िया, फिर आराम करो।", "2026-11-30T04:40:00Z"),
                incoming(
                    "meera-7",
                    "demo-meera",
                    "நன்றி! நீங்கள் எப்படி?",
                    "Thanks! How about you?",
                    "2026-11-30T04:43:00Z",
                ),
                outgoing("meera-8", "मैं भी अच्छा हूँ।", "2026-11-30T04:46:00Z"),
                incoming(
                    "meera-9",
                    "demo-meera",
                    "சரி, பிறகு பேசலாம்.",
                    "Okay, we will talk later.",
                    "2026-11-30T05:07:00Z",
                ),
            ),
        )
        seed(
            "demo-diya",
            listOf(
                incoming(
                    "diya-1",
                    "demo-diya",
                    "naalai office poganum, appo pesalam",
                    "I need to go to the office tomorrow, we can talk then.",
                    "2026-11-30T05:10:00Z",
                ),
                outgoing("diya-2", "ठीक है, कल बात करते हैं।", "2026-11-30T05:12:00Z"),
                incoming("diya-3", "demo-diya", "seri, take care", "Okay, take care.", "2026-11-30T05:14:00Z"),
                outgoing("diya-4", "तुम भी अपना ध्यान रखना।", "2026-11-30T05:16:00Z"),
                incoming(
                    "diya-5",
                    "demo-diya",
                    "vanakkam, naalai pesalam",
                    "Hello, let us talk tomorrow.",
                    "2026-11-30T05:18:00Z",
                ),
                outgoing("diya-6", "ठीक है, कल मिलते हैं।", "2026-11-30T05:20:00Z"),
                incoming("diya-7", "demo-diya", "seri, good night", "Okay, good night.", "2026-11-30T05:22:00Z"),
                outgoing("diya-8", "कल सुबह बात करते हैं।", "2026-11-30T05:24:00Z"),
                incoming(
                    "diya-9",
                    "demo-diya",
                    "naalai kaalaila call pannuren",
                    "I will call you tomorrow morning.",
                    "2026-11-30T05:26:00Z",
                ),
                incoming("diya-10", "demo-diya", "ok bye", "Okay, bye.", "2026-11-30T05:28:00Z"),
            ),
        )
    }

    private fun seed(contactId: String, rows: List<MessageDto>) {
        val chatId = generateChatId(DEMO_VIEWER_ID, contactId)
        messages[chatId] = rows.map { it.copy(chatId = chatId) }.toMutableList()
    }

    private fun incoming(id: String, contactId: String, body: String, english: String, at: String) = MessageDto(
        id = id,
        chatId = "",
        senderId = contactId,
        body = body,
        engBody = english,
        createdAt = at,
        readAt = at,
    )

    private fun outgoing(id: String, body: String, at: String) = MessageDto(
        id = id,
        chatId = "",
        senderId = DEMO_VIEWER_ID,
        body = body,
        createdAt = at,
        readAt = at,
    )

    override suspend fun ensureChat(uid1: String, uid2: String): String = generateChatId(uid1, uid2)

    override suspend fun messages(chatId: String, before: String?, limit: Int): List<MessageDto> {
        val all = messages[chatId].orEmpty()
            .sortedByDescending { it.createdAt }
        val page = if (before == null) all else all.filter { it.createdAt < before }
        return page.take(limit)
    }

    override suspend fun sendMessage(chatId: String, senderId: String, body: String, engBody: String?): MessageDto {
        val dto = MessageDto(
            id = UUID.randomUUID().toString(),
            chatId = chatId,
            senderId = senderId,
            body = body,
            engBody = engBody,
            createdAt = Instant.now().toString(),
            readAt = Instant.now().toString(),
        )
        messages.getOrPut(chatId) { mutableListOf() }.add(dto)
        changes.tryEmit(MessageChange.Upserted(dto))
        return dto
    }

    override suspend fun updateEngBody(messageId: String, engBody: String) {
        messages.values.forEach { list ->
            val index = list.indexOfFirst { it.id == messageId }
            if (index >= 0) {
                val updated = list[index].copy(engBody = engBody)
                list[index] = updated
                changes.tryEmit(MessageChange.Upserted(updated))
            }
        }
    }

    override suspend fun markChatRead(chatId: String, currentUserId: String) {
        messages[chatId]?.forEachIndexed { index, dto ->
            if (dto.senderId != currentUserId && dto.readAt == null) {
                val updated = dto.copy(readAt = Instant.now().toString())
                messages.getValue(chatId)[index] = updated
                changes.tryEmit(MessageChange.Upserted(updated))
            }
        }
    }

    override fun observeMessages(chatId: String): Flow<MessageChange> = changes.filter { change ->
        when (change) {
            is MessageChange.Upserted -> change.message.chatId == chatId
            is MessageChange.Deleted -> true
        }
    }
}

object DemoPushTokenRegistrar : PushTokenRegistrar {
    override suspend fun register() = Unit
    override suspend fun unregister() = Unit
}

object DemoAccountDeleter : AccountDeleter {
    override suspend fun deleteAccount() = Unit
}

object DemoSafetyRepository : SafetyRepository {
    override suspend fun block(userId: String) = Unit
    override suspend fun unblock(userId: String) = Unit
    override suspend fun blockedUsers() = emptyList<io.github.dsyphr.data.model.BlockedUser>()
    override suspend fun report(userId: String, reason: String, details: String?) = Unit
}
