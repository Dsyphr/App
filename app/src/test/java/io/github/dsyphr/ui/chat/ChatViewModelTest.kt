package io.github.dsyphr.ui.chat

import app.cash.turbine.test
import io.github.dsyphr.MainDispatcherRule
import io.github.dsyphr.TranslationProvider
import io.github.dsyphr.data.model.BlockedUser
import io.github.dsyphr.data.model.MessageDto
import io.github.dsyphr.data.model.ProfileDto
import io.github.dsyphr.data.model.toEpochMillis
import io.github.dsyphr.data.repo.ChatProfileSource
import io.github.dsyphr.data.repo.ChatRepository
import io.github.dsyphr.data.repo.MessageChange
import io.github.dsyphr.data.repo.SafetyRepository
import io.github.dsyphr.dataClasses.User
import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.BatchProgress
import io.github.dsyphr.translation.android.ModelDownloadState
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val ME = "me"
private const val OTHER = "other"
private val otherUser = User("other", OTHER)

private fun dto(
    id: String,
    sender: String,
    body: String,
    engBody: String? = body,
    createdAt: String = "2026-01-01T00:00:00Z",
    readAt: String? = null,
) = MessageDto(
    id = id,
    chatId = "chat",
    senderId = sender,
    body = body,
    engBody = engBody,
    createdAt = createdAt,
    readAt = readAt,
)

private fun timestamp(second: Int) = Instant.parse("2026-01-01T00:00:00Z").plusSeconds(second.toLong()).toString()

private class FakeSafety : SafetyRepository {
    var blocked = false
    var reported = false
    override suspend fun block(userId: String) {
        blocked = true
    }
    override suspend fun unblock(userId: String) {
        blocked = false
    }
    override suspend fun blockedUsers(): List<BlockedUser> = emptyList()
    override suspend fun report(userId: String, reason: String, details: String?) {
        reported = true
    }
}

private class FakeChatRepository(initial: List<MessageDto> = emptyList()) : ChatRepository {
    val all = initial.toMutableList()
    val changes = MutableSharedFlow<MessageChange>(extraBufferCapacity = 32)
    val sentBodies = mutableListOf<String>()
    val pivots = mutableMapOf<String, String>()
    var markReadCalls = 0
    var failNextLoads = 0
    var ensureChatCalls = 0
    var failNextEnsure = 0
    private var nextId = 100

    override suspend fun ensureChat(uid1: String, uid2: String): String {
        ensureChatCalls += 1
        if (failNextEnsure > 0) {
            failNextEnsure -= 1
            error("ensure failed")
        }
        return "chat"
    }

    override suspend fun messages(chatId: String, before: String?, limit: Int): List<MessageDto> {
        if (failNextLoads > 0) {
            failNextLoads -= 1
            error("load failed")
        }
        val sorted = all.sortedByDescending { it.createdAt.toEpochMillis() }
        val filtered = if (before == null) sorted else sorted.filter { it.createdAt < before }
        return filtered.take(limit)
    }

    override suspend fun sendMessage(chatId: String, senderId: String, body: String, engBody: String?): MessageDto {
        sentBodies += body
        val message = dto(
            id = "sent-${nextId++}",
            sender = senderId,
            body = body,
            engBody = engBody,
            createdAt = timestamp(500),
        )
        all += message
        return message
    }

    override suspend fun updateEngBody(messageId: String, engBody: String) {
        pivots[messageId] = engBody
        val index = all.indexOfFirst { it.id == messageId }
        if (index >= 0) all[index] = all[index].copy(engBody = engBody)
    }

    override suspend fun markChatRead(chatId: String, currentUserId: String) {
        markReadCalls += 1
        for (i in all.indices) {
            if (all[i].senderId != currentUserId && all[i].readAt == null) {
                all[i] = all[i].copy(readAt = timestamp(999))
            }
        }
    }

    override fun observeMessages(chatId: String): Flow<MessageChange> = changes

    fun emit(change: MessageChange) {
        changes.tryEmit(change)
    }
}

private class FakeProfileSource(var profile: ProfileDto?) : ChatProfileSource {
    override suspend fun currentProfile(): ProfileDto? = profile
}

private class FakeTranslationProvider : TranslationProvider {
    var batchCalls = 0

    override suspend fun translate(text: String, from: TranslationLanguage, to: TranslationLanguage): Result<String> =
        Result.success("$text->${to.flores}")

    override suspend fun translateBatch(
        texts: List<String>,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): List<Result<String>> {
        batchCalls += 1
        return texts.map { Result.success("$it->${to.flores}") }
    }

    override fun batchProgressFlow(): StateFlow<BatchProgress> = MutableStateFlow(BatchProgress(0, 0, false))

    override fun modelState(): StateFlow<Map<TranslationDirection, ModelDownloadState>> = MutableStateFlow(emptyMap())
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun viewModel(
        messages: List<MessageDto> = emptyList(),
        language: String = "tam_Taml",
        repository: FakeChatRepository = FakeChatRepository(messages),
        safety: FakeSafety = FakeSafety(),
        translations: FakeTranslationProvider = FakeTranslationProvider(),
    ) = ChatViewModel(
        chatId = "chat",
        currentUserId = ME,
        otherUser = otherUser,
        chatRepository = repository,
        profileSource = FakeProfileSource(ProfileDto(ME, "Me", language)),
        translations = translations,
        safetyRepository = safety,
    )

    @Test
    fun blockEmitsUserBlocked() = runTest(mainDispatcherRule.testDispatcher) {
        val safety = FakeSafety()
        val vm = viewModel(safety = safety)
        vm.events.test {
            vm.blockUser()
            advanceUntilIdle()
            assertEquals(ChatEvent.UserBlocked, awaitItem())
        }
        assertTrue(safety.blocked)
    }

    @Test
    fun reportEmitsUserReported() = runTest(mainDispatcherRule.testDispatcher) {
        val safety = FakeSafety()
        val vm = viewModel(safety = safety)
        vm.events.test {
            vm.reportUser("Spam", "details")
            advanceUntilIdle()
            assertEquals(ChatEvent.UserReported, awaitItem())
        }
        assertTrue(safety.reported)
    }

    @Test
    fun initialLoadMarksReadAndTranslatesOnlyIncomingMessages() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeChatRepository(
            listOf(
                dto("1", OTHER, "hello", createdAt = timestamp(1)),
                dto("2", ME, "mine", engBody = null, createdAt = timestamp(2)),
            ),
        )
        val vm = viewModel(repository = repository)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(2, state.messages.size)
        assertEquals("mine", state.messages.first().message)
        assertEquals("hello->tam_Taml", state.messages.last().message)
        assertTrue(repository.markReadCalls > 0)
    }

    @Test
    fun paginationLoadsOlderPageOnceAndDeduplicates() = runTest(mainDispatcherRule.testDispatcher) {
        val all = (1..45).map { index ->
            dto(
                id = "m$index",
                sender = OTHER,
                body = "message $index",
                createdAt = timestamp(index),
            )
        }
        val repository = FakeChatRepository(all)
        val vm = viewModel(repository = repository)
        advanceUntilIdle()
        assertEquals(40, vm.uiState.value.messages.size)
        assertTrue(vm.uiState.value.hasMore)

        vm.loadOlder()
        advanceUntilIdle()
        assertEquals(45, vm.uiState.value.messages.size)
        assertFalse(vm.uiState.value.hasMore)
        assertEquals(45, vm.uiState.value.messages.map { it.id }.distinct().size)

        vm.loadOlder()
        advanceUntilIdle()
        assertEquals(45, vm.uiState.value.messages.size)
    }

    @Test
    fun realtimeUpsertAddsAndTranslatesMessage() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeChatRepository(
            listOf(dto("1", OTHER, "first")),
        )
        val vm = viewModel(repository = repository)
        advanceUntilIdle()

        repository.emit(
            MessageChange.Upserted(
                dto("2", OTHER, "live", createdAt = timestamp(5)),
            ),
        )
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.messages.size)
        assertTrue(
            vm.uiState.value.messages.any {
                it.id == "2" && it.message == "live->tam_Taml"
            },
        )
    }

    @Test
    fun englishProfileDoesNotTranslateIncomingMessages() = runTest(mainDispatcherRule.testDispatcher) {
        val translations = FakeTranslationProvider()
        val repository = FakeChatRepository(listOf(dto("1", OTHER, "hello")))
        val vm = viewModel(
            language = "eng_Latn",
            repository = repository,
            translations = translations,
        )
        advanceUntilIdle()

        assertEquals(0, translations.batchCalls)
        assertEquals("hello", vm.uiState.value.messages.single().message)
    }

    @Test
    fun openingChatCreatesTheMissingChatRow() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeChatRepository()
        viewModel(repository = repository)
        advanceUntilIdle()

        assertEquals(1, repository.ensureChatCalls)
    }

    @Test
    fun sendRetriesChatCreationIfOpeningFailed() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeChatRepository()
        repository.failNextEnsure = 1
        val vm = viewModel(repository = repository)
        advanceUntilIdle()

        vm.onDraftChange("hello")
        vm.sendMessage()
        advanceUntilIdle()

        assertEquals(2, repository.ensureChatCalls)
        assertEquals(listOf("hello"), repository.sentBodies)
    }

    @Test
    fun sendClearsDraftAndWritesEnglishPivot() = runTest(mainDispatcherRule.testDispatcher) {
        val repository = FakeChatRepository()
        val vm = viewModel(repository = repository)
        advanceUntilIdle()

        vm.onDraftChange("नमस्ते")
        vm.sendMessage()
        advanceUntilIdle()

        assertEquals("", vm.uiState.value.draft)
        assertEquals(listOf("नमस्ते"), repository.sentBodies)
        assertEquals("नमस्ते->eng_Latn", repository.pivots.values.single())
        assertFalse(vm.uiState.value.sending)
    }

    @Test
    fun searchFiltersVisibleMessagesAndClosingClearsQuery() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = viewModel(
            messages = listOf(
                dto("1", OTHER, "alpha", createdAt = timestamp(1)),
                dto("2", OTHER, "beta", createdAt = timestamp(2)),
            ),
        )
        advanceUntilIdle()

        vm.onSearchOpenChange(true)
        vm.onSearchQueryChange("alpha")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.visibleMessages.size)
        assertEquals("1", vm.uiState.value.visibleMessages.single().id)

        vm.onSearchOpenChange(false)
        advanceUntilIdle()
        assertEquals("", vm.uiState.value.searchQuery)
        assertEquals(2, vm.uiState.value.visibleMessages.size)
    }

    @Test
    fun pagingFailureEmitsAnErrorEvent() = runTest(mainDispatcherRule.testDispatcher) {
        val all = (1..40).map { index ->
            dto("m$index", OTHER, "message $index", createdAt = timestamp(index))
        }
        val repository = FakeChatRepository(all)
        val vm = viewModel(repository = repository)
        advanceUntilIdle()
        repository.failNextLoads = 1

        vm.events.test {
            vm.loadOlder()
            advanceUntilIdle()
            assertEquals(
                ChatEvent.Error("Could not load older messages"),
                awaitItem(),
            )
        }
    }
}

/**
 * Feature-level integration: the real ViewModel coordinates the repository
 * contract, translation boundary and UI state through the initial load,
 * realtime events, pagination and sending.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatFeatureIntegrationTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun initialLoadRealtimePagingAndSendWorkTogether() = runTest(mainDispatcherRule.testDispatcher) {
        val initial = (1..45).map { index ->
            dto("m$index", OTHER, "message $index", createdAt = timestamp(index))
        }
        val repository = FakeChatRepository(initial)
        val vm = ChatViewModel(
            chatId = "chat",
            currentUserId = ME,
            otherUser = otherUser,
            chatRepository = repository,
            profileSource = FakeProfileSource(ProfileDto(ME, "Me", "tam_Taml")),
            translations = FakeTranslationProvider(),
            safetyRepository = FakeSafety(),
        )
        advanceUntilIdle()
        assertEquals(40, vm.uiState.value.messages.size)

        repository.emit(
            MessageChange.Upserted(
                dto("live", OTHER, "live message", createdAt = timestamp(100)),
            ),
        )
        advanceUntilIdle()
        assertEquals(41, vm.uiState.value.messages.size)
        assertTrue(vm.uiState.value.messages.any { it.id == "live" })

        vm.loadOlder()
        advanceUntilIdle()
        assertEquals(46, vm.uiState.value.messages.size)

        vm.onDraftChange("reply")
        vm.sendMessage()
        advanceUntilIdle()
        assertTrue(repository.sentBodies.contains("reply"))
        assertEquals("reply->eng_Latn", repository.pivots.values.single())
        assertTrue(repository.markReadCalls > 0)
    }
}
