package io.github.dsyphr.ui.auth

import app.cash.turbine.test
import io.github.dsyphr.MainDispatcherRule
import io.github.dsyphr.data.repo.AuthActions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

private class FakeAuthActions(var failGoogle: Boolean = false) : AuthActions {
    var googleCalls = 0
    var idTokenCalls = 0

    override suspend fun signInWithGoogle() {
        googleCalls += 1
        if (failGoogle) error("Google failed")
    }

    override suspend fun signInWithGoogleIdToken(idToken: String, nonce: String) {
        idTokenCalls += 1
        if (failGoogle) error("Google ID token failed")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test fun googleFailureEmitsError() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = LoginViewModel(FakeAuthActions(failGoogle = true))
        vm.events.test {
            vm.signInWithGoogle()
            advanceUntilIdle()
            assertEquals(LoginEvent.Error("Google sign-in failed: Google failed"), awaitItem())
        }
    }

    @Test fun googleSuccessClearsLoading() = runTest(mainDispatcherRule.testDispatcher) {
        val auth = FakeAuthActions()
        val vm = LoginViewModel(auth)
        vm.signInWithGoogle()
        advanceUntilIdle()
        assertFalse(vm.uiState.value.loading)
        assertEquals(1, auth.googleCalls)
    }

    @Test fun idTokenSuccessClearsLoading() = runTest(mainDispatcherRule.testDispatcher) {
        val auth = FakeAuthActions()
        val vm = LoginViewModel(auth)
        vm.signInWithGoogleIdToken("id-token", "nonce")
        advanceUntilIdle()
        assertFalse(vm.uiState.value.loading)
        assertEquals(1, auth.idTokenCalls)
    }
}
