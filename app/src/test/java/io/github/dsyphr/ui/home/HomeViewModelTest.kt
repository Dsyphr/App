package io.github.dsyphr.ui.home

import app.cash.turbine.test
import io.github.dsyphr.MainDispatcherRule
import io.github.dsyphr.TranslationProvider
import io.github.dsyphr.data.model.ContactSummaryDto
import io.github.dsyphr.data.model.ProfileDto
import io.github.dsyphr.data.repo.ChatProfileSource
import io.github.dsyphr.data.repo.ContactsRepository
import io.github.dsyphr.data.repo.ProfileDirectory
import io.github.dsyphr.translation.TranslationDirection
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.BatchProgress
import io.github.dsyphr.translation.android.ModelDownloadState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeContactsRepository(
    var contacts: List<ContactSummaryDto> = emptyList(),
) : ContactsRepository {
    val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val added = mutableListOf<String>()

    override suspend fun getContacts(): List<ContactSummaryDto> = contacts

    override suspend fun addContact(contactId: String) {
        added += contactId
    }

    override suspend fun removeContact(contactId: String) = Unit

    override fun observeContactChanges(): Flow<Unit> = changes
}

private class FakeProfileSource(
    var language: String = "tam_Taml",
) : ChatProfileSource {
    override suspend fun currentProfile(): ProfileDto? =
        ProfileDto("me", "Me", language)
}

private class FakeProfileDirectory(
    var profile: ProfileDto? = null,
) : ProfileDirectory {
    override suspend fun findByUsername(username: String): ProfileDto? = profile
    override suspend fun isUsernameAvailable(username: String): Boolean = true

    override suspend fun findById(id: String): ProfileDto? = profile?.takeIf { it.id == id }
}

private class FakeTranslation : TranslationProvider {
    override suspend fun translate(
        text: String,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): Result<String> = Result.success("$text->${to.flores}")

    override suspend fun translateBatch(
        texts: List<String>,
        from: TranslationLanguage,
        to: TranslationLanguage,
    ): List<Result<String>> = texts.map { Result.success("$it->${to.flores}") }

    override fun batchProgressFlow(): StateFlow<BatchProgress> =
        MutableStateFlow(BatchProgress(0, 0, false))

    override fun modelState(): StateFlow<Map<TranslationDirection, ModelDownloadState>> =
        MutableStateFlow(emptyMap())
}

private fun contact(
    id: String,
    username: String,
    body: String,
    engBody: String? = body,
    sender: String = "other",
) = ContactSummaryDto(
    contactId = id,
    username = username,
    lastBody = body,
    lastEngBody = engBody,
    lastSenderId = sender,
    lastCreatedAt = "2026-01-01T00:00:00Z",
    lastReadAt = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun viewModel(repository: FakeContactsRepository) = HomeViewModel(
        currentUserId = "me",
        contactsRepository = repository,
        profileSource = FakeProfileSource(),
        translations = FakeTranslation(),
    )

    @Test
    fun loadsContactsTranslatesIncomingPreviewAndFilters() =
        runTest(mainDispatcherRule.testDispatcher) {
            val repository = FakeContactsRepository(
                listOf(
                    contact("1", "bob", "hello"),
                    contact("2", "alice", "own", engBody = null, sender = "me"),
                )
            )
            val vm = viewModel(repository)
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(2, state.contacts.size)
            assertEquals("hello->tam_Taml", state.contacts.first { it.contactId == "1" }.lastMessage?.body)
            assertEquals("own", state.contacts.first { it.contactId == "2" }.lastMessage?.body)

            vm.onSearchQueryChange("bob")
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.visibleContacts.size)
            vm.onSearchQueryChange("nobody")
            advanceUntilIdle()
            assertTrue(vm.uiState.value.visibleContacts.isEmpty())
        }

    @Test
    fun realtimeChangeRefreshesAfterDebounce() =
        runTest(mainDispatcherRule.testDispatcher) {
            val repository = FakeContactsRepository(listOf(contact("1", "bob", "first")))
            val vm = viewModel(repository)
            advanceUntilIdle()
            assertEquals(1, vm.uiState.value.contacts.size)

            repository.contacts = listOf(
                contact("1", "bob", "first"),
                contact("2", "carol", "second"),
            )
            repository.changes.tryEmit(Unit)
            advanceTimeBy(300)
            advanceUntilIdle()

            assertEquals(2, vm.uiState.value.contacts.size)
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AddContactViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun addsExistingUserAndEmitsSuccess() =
        runTest(mainDispatcherRule.testDispatcher) {
            val contacts = FakeContactsRepository()
            val directory = FakeProfileDirectory(ProfileDto("bob-id", "bob"))
            val vm = AddContactViewModel("me", directory, contacts)

            vm.events.test {
                vm.onUsernameChange("bob")
                vm.addContact()
                advanceUntilIdle()
                assertEquals(AddContactEvent.Added("bob"), awaitItem())
                assertEquals(listOf("bob-id"), contacts.added)
            }
        }

    @Test
    fun rejectsOwnUsername() =
        runTest(mainDispatcherRule.testDispatcher) {
            val vm = AddContactViewModel(
                "me",
                FakeProfileDirectory(ProfileDto("me", "me")),
                FakeContactsRepository(),
            )
            vm.events.test {
                vm.onUsernameChange("me")
                vm.addContact()
                advanceUntilIdle()
                assertEquals(
                    AddContactEvent.Error("That's your own username"),
                    awaitItem(),
                )
            }
        }

    @Test
    fun reportsUnknownUser() =
        runTest(mainDispatcherRule.testDispatcher) {
            val vm = AddContactViewModel(
                "me",
                FakeProfileDirectory(null),
                FakeContactsRepository(),
            )
            vm.events.test {
                vm.onUsernameChange("missing")
                vm.addContact()
                advanceUntilIdle()
                assertEquals(
                    AddContactEvent.Error("User might not exist"),
                    awaitItem(),
                )
            }
        }
}
