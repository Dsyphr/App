package io.github.dsyphr.ui.settings

import app.cash.turbine.test
import io.github.dsyphr.MainDispatcherRule
import io.github.dsyphr.data.model.BlockedUser
import io.github.dsyphr.data.model.ProfileDto
import io.github.dsyphr.data.repo.AccountDeleter
import io.github.dsyphr.data.repo.PushTokenRegistrar
import io.github.dsyphr.data.repo.SafetyRepository
import io.github.dsyphr.data.repo.SettingsAuthSource
import io.github.dsyphr.data.repo.SettingsProfileSource
import io.github.dsyphr.translation.TranslationLanguage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private class FakeProfile : SettingsProfileSource {
    var profile = ProfileDto("me", "alice", "hin_Deva")
    var available = true
    val updatedUsernames = mutableListOf<String>()
    val updatedLanguages = mutableListOf<String>()

    override suspend fun currentProfile(): ProfileDto? = profile
    override suspend fun isUsernameAvailable(username: String): Boolean = available
    override suspend fun updateUsername(username: String) {
        updatedUsernames += username
        profile = profile.copy(username = username)
    }
    override suspend fun updateLanguage(floresTag: String) {
        updatedLanguages += floresTag
        profile = profile.copy(language = floresTag)
    }
}

private class FakeAuth(var email: String? = "alice@example.com") : SettingsAuthSource {
    var signedOut = false
    override fun currentEmail(): String? = email
    override suspend fun signOut() {
        signedOut = true
    }
}

private class FakeAccount(var fail: Boolean = false) : AccountDeleter {
    var deleted = false
    override suspend fun deleteAccount() {
        if (fail) error("delete failed")
        deleted = true
    }
}

private class FakeSafety : SafetyRepository {
    var blocked = mutableListOf<BlockedUser>()
    var unblocked: String? = null
    override suspend fun block(userId: String) = Unit
    override suspend fun unblock(userId: String) {
        unblocked = userId
    }
    override suspend fun blockedUsers(): List<BlockedUser> = blocked
    override suspend fun report(userId: String, reason: String, details: String?) = Unit
}

private class FakePush : PushTokenRegistrar {
    var unregistered = false
    override suspend fun register() = Unit
    override suspend fun unregister() {
        unregistered = true
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private fun vm(
        profile: FakeProfile = FakeProfile(),
        auth: FakeAuth = FakeAuth(),
        account: FakeAccount = FakeAccount(),
        push: FakePush = FakePush(),
        safety: FakeSafety = FakeSafety(),
    ) = SettingsViewModel(profile, auth, account, push, safety)

    @Test fun loadsAndUnblocksUsers() = runTest(mainDispatcherRule.testDispatcher) {
        val safety = FakeSafety().apply {
            blocked = mutableListOf(BlockedUser("x", "bob"))
        }
        val vm = vm(safety = safety)
        advanceUntilIdle()
        vm.loadBlockedUsers()
        advanceUntilIdle()
        assertEquals(listOf("bob"), vm.uiState.value.blockedUsers.map { it.username })

        vm.unblock("x")
        advanceUntilIdle()
        assertEquals("x", safety.unblocked)
        assertTrue(vm.uiState.value.blockedUsers.isEmpty())
    }

    @Test fun loadsAccountAndLanguage() = runTest(mainDispatcherRule.testDispatcher) {
        val profile = FakeProfile().apply { profile = ProfileDto("me", "alice", "tam_Taml") }
        val vm = vm(profile = profile)
        advanceUntilIdle()
        assertEquals("alice@example.com", vm.uiState.value.email)
        assertEquals("alice", vm.uiState.value.username)
        assertEquals(TranslationLanguage.TAMIL, vm.uiState.value.language)
        assertTrue(!vm.uiState.value.isLoading)
    }

    @Test fun validUsernameUpdatesAndEmits() = runTest(mainDispatcherRule.testDispatcher) {
        val profile = FakeProfile()
        val vm = vm(profile = profile)
        advanceUntilIdle()
        vm.events.test {
            vm.updateUsername("alice_2")
            advanceUntilIdle()
            assertEquals(SettingsEvent.UsernameUpdated, awaitItem())
            assertEquals(listOf("alice_2"), profile.updatedUsernames)
        }
    }

    @Test fun takenUsernameShowsError() = runTest(mainDispatcherRule.testDispatcher) {
        val profile = FakeProfile().apply { available = false }
        val vm = vm(profile = profile)
        advanceUntilIdle()
        vm.updateUsername("bob")
        advanceUntilIdle()
        assertEquals("That username is already taken.", vm.uiState.value.usernameError)
        assertTrue(profile.updatedUsernames.isEmpty())
    }

    @Test fun languageUpdatePersistsAndEmits() = runTest(mainDispatcherRule.testDispatcher) {
        val profile = FakeProfile()
        val vm = vm(profile = profile)
        advanceUntilIdle()
        vm.events.test {
            vm.updateLanguage(TranslationLanguage.TAMIL)
            advanceUntilIdle()
            assertEquals(SettingsEvent.LanguageUpdated, awaitItem())
            assertEquals(listOf("tam_Taml"), profile.updatedLanguages)
        }
    }

    @Test fun logoutUnregistersPushAndSignsOut() = runTest(mainDispatcherRule.testDispatcher) {
        val auth = FakeAuth()
        val push = FakePush()
        val vm = vm(auth = auth, push = push)
        advanceUntilIdle()
        vm.events.test {
            vm.logout()
            advanceUntilIdle()
            assertEquals(SettingsEvent.LoggedOut, awaitItem())
            assertTrue(auth.signedOut)
            assertTrue(push.unregistered)
        }
    }

    @Test fun deleteEmitsOrShowsError() = runTest(mainDispatcherRule.testDispatcher) {
        val account = FakeAccount(fail = true)
        val vm = vm(account = account)
        advanceUntilIdle()
        vm.deleteAccount()
        advanceUntilIdle()
        assertEquals("delete failed", vm.uiState.value.deleteError)
        assertTrue(!account.deleted)
    }
}
