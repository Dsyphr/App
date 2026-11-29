package io.github.dsyphr.ui.root

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import io.github.dsyphr.MainDispatcherRule
import io.github.dsyphr.data.model.ProfileDto
import io.github.dsyphr.data.repo.AuthSessionSource
import io.github.dsyphr.data.repo.ProfileDirectory
import io.github.dsyphr.data.repo.PushTokenRegistrar
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private class FakeAuthSession : AuthSessionSource {
    override val sessionStatus = MutableStateFlow<SessionStatus>(SessionStatus.Initializing)
    override fun currentUserId(): String? = "me"
}

private class FakeDirectory : ProfileDirectory {
    override suspend fun findByUsername(username: String): ProfileDto? = null
    override suspend fun isUsernameAvailable(username: String): Boolean = true

    override suspend fun findById(id: String): ProfileDto? = if (id == "other") ProfileDto("other", "bob") else null
}

private class FakePush : PushTokenRegistrar {
    var registrations = 0
    override suspend fun register() {
        registrations += 1
    }
    override suspend fun unregister() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class RootViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private fun authenticated() = SessionStatus.Authenticated(
        UserSession(
            accessToken = "access",
            refreshToken = "refresh",
            expiresIn = 3600,
            tokenType = "bearer",
        ),
    )

    @Test fun unauthenticatedNavigatesToLogin() = runTest(mainDispatcherRule.testDispatcher) {
        val auth = FakeAuthSession()
        val vm = RootViewModel(auth, FakeDirectory(), FakePush(), SavedStateHandle())
        vm.navigation.test {
            auth.sessionStatus.value = SessionStatus.NotAuthenticated(false)
            advanceUntilIdle()
            assertEquals(RootNavigation.Login, awaitItem())
        }
    }

    @Test fun authenticatedRegistersPushAndNavigatesHome() = runTest(mainDispatcherRule.testDispatcher) {
        val auth = FakeAuthSession()
        val push = FakePush()
        val vm = RootViewModel(auth, FakeDirectory(), push, SavedStateHandle())
        vm.navigation.test {
            auth.sessionStatus.value = authenticated()
            advanceUntilIdle()
            assertEquals(RootNavigation.Home, awaitItem())
            assertEquals(1, push.registrations)
        }
    }

    @Test fun pendingChatResolvesAfterAuthentication() = runTest(mainDispatcherRule.testDispatcher) {
        val auth = FakeAuthSession()
        val vm = RootViewModel(auth, FakeDirectory(), FakePush(), SavedStateHandle())
        vm.onChatIntent("me_other")
        vm.navigation.test {
            auth.sessionStatus.value = authenticated()
            advanceUntilIdle()
            assertEquals(RootNavigation.Chat("bob", "other"), awaitItem())
        }
    }

    @Test fun chatIntentWhileAuthenticatedNavigatesImmediately() = runTest(mainDispatcherRule.testDispatcher) {
        val auth = FakeAuthSession()
        auth.sessionStatus.value = authenticated()
        val vm = RootViewModel(auth, FakeDirectory(), FakePush(), SavedStateHandle())
        vm.navigation.test {
            advanceUntilIdle()
            assertEquals(RootNavigation.Home, awaitItem())
            vm.onChatIntent("me_other")
            advanceUntilIdle()
            assertEquals(RootNavigation.Chat("bob", "other"), awaitItem())
        }
    }

    @Test fun malformedChatIntentFallsBackHome() = runTest(mainDispatcherRule.testDispatcher) {
        val auth = FakeAuthSession()
        auth.sessionStatus.value = authenticated()
        val vm = RootViewModel(auth, FakeDirectory(), FakePush(), SavedStateHandle())
        vm.navigation.test {
            advanceUntilIdle()
            assertEquals(RootNavigation.Home, awaitItem())
            vm.onChatIntent("me")
            advanceUntilIdle()
            assertEquals(RootNavigation.Home, awaitItem())
        }
    }
}
