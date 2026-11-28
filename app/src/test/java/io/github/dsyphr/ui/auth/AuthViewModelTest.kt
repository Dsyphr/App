package io.github.dsyphr.ui.auth

import app.cash.turbine.test
import io.github.dsyphr.MainDispatcherRule
import io.github.dsyphr.data.model.ProfileDto
import io.github.dsyphr.data.repo.AuthActions
import io.github.dsyphr.data.repo.ProfileDirectory
import io.github.jan.supabase.auth.user.UserInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private class FakeAuthActions(
    var failSignIn: Boolean = false,
    var available: Boolean = true,
) : AuthActions {
    var signedUp = false
    var resendCalls = 0
    override fun currentUser(): UserInfo? = null
    override suspend fun signIn(email: String, password: String) {
        if (failSignIn) error("Invalid credentials")
    }
    override suspend fun signUp(email: String, password: String, username: String): UserInfo? {
        signedUp = true
        return null
    }
    override suspend fun signInWithGoogle() = Unit
    override suspend fun resendSignupConfirmation(email: String) {
        resendCalls += 1
    }
}

private class FakeProfiles(var available: Boolean = true) : ProfileDirectory {
    override suspend fun findByUsername(username: String): ProfileDto? = null
    override suspend fun findById(id: String): ProfileDto? = null
    override suspend fun isUsernameAvailable(username: String): Boolean = available
}

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test fun loginFailureEmitsError() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = LoginViewModel(FakeAuthActions(failSignIn = true))
        vm.events.test {
            vm.signIn("a@b.com", "password")
            advanceUntilIdle()
            assertEquals(LoginEvent.Error("Invalid credentials"), awaitItem())
        }
    }

    @Test fun loginWithoutUserEmitsError() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = LoginViewModel(FakeAuthActions())
        vm.events.test {
            vm.signIn("a@b.com", "password")
            advanceUntilIdle()
            assertEquals(LoginEvent.Error("Sign in failed"), awaitItem())
        }
    }

    @Test fun resendConfirmationStartsCooldown() = runTest(mainDispatcherRule.testDispatcher) {
        val auth = FakeAuthActions()
        val vm = LoginViewModel(auth)
        vm.events.test {
            vm.resendConfirmation("a@b.com")
            runCurrent()
            assertEquals(LoginEvent.ConfirmationResent, awaitItem())
            assertEquals(60, vm.uiState.value.resendCooldownSeconds)
            assertEquals(1, auth.resendCalls)

            advanceTimeBy(1_000)
            runCurrent()
            vm.resendConfirmation("a@b.com")
            runCurrent()
            assertEquals(1, auth.resendCalls)
        }
    }

    @Test fun signupPasswordMismatchEmitsError() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = SignupViewModel(FakeAuthActions(), FakeProfiles())
        vm.events.test {
            vm.signUp("alice", "a@b.com", "password", "different")
            advanceUntilIdle()
            assertEquals(SignupEvent.Error("Passwords do not match"), awaitItem())
        }
    }

    @Test fun signupTakenUsernameEmitsError() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = SignupViewModel(FakeAuthActions(), FakeProfiles(available = false))
        vm.events.test {
            vm.signUp("alice", "a@b.com", "password", "password")
            advanceUntilIdle()
            assertEquals(SignupEvent.Error("Username is already taken"), awaitItem())
        }
    }

    @Test fun signupWithoutSessionNeedsConfirmation() = runTest(mainDispatcherRule.testDispatcher) {
        val vm = SignupViewModel(FakeAuthActions(), FakeProfiles())
        vm.events.test {
            vm.signUp("alice", "a@b.com", "password", "password")
            advanceUntilIdle()
            assertEquals(SignupEvent.NeedsConfirmation, awaitItem())
        }
    }
}
