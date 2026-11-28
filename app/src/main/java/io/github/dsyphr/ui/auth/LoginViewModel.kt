package io.github.dsyphr.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.dsyphr.data.repo.AuthActions
import io.github.dsyphr.di.AppContainer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val loading: Boolean = false,
    val needsConfirmation: Boolean = false,
    val resending: Boolean = false,
    val resendCooldownSeconds: Int = 0,
)

sealed interface LoginEvent {
    data object NeedsConfirmation : LoginEvent
    data object ConfirmationResent : LoginEvent
    data class Error(val message: String) : LoginEvent
}

class LoginViewModel(private val auth: AuthActions) : ViewModel() {
    companion object {
        private const val RESEND_COOLDOWN_SECONDS = 60

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { LoginViewModel(container.authActions) }
        }
    }

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<LoginEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<LoginEvent> = _events.asSharedFlow()

    private var cooldownJob: Job? = null

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isBlank() || _uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true) }
            try {
                auth.signIn(email.trim(), password)
                val user = auth.currentUser()
                if (user == null) {
                    _events.tryEmit(LoginEvent.Error("Sign in failed"))
                } else if (user.emailConfirmedAt == null) {
                    _uiState.update { it.copy(needsConfirmation = true) }
                    _events.tryEmit(LoginEvent.NeedsConfirmation)
                } else {
                    _uiState.update { it.copy(needsConfirmation = false) }
                }
            } catch (error: Exception) {
                val message = error.message.orEmpty()
                if (message.contains("confirm", ignoreCase = true)) {
                    _uiState.update { it.copy(needsConfirmation = true) }
                    _events.tryEmit(LoginEvent.NeedsConfirmation)
                } else {
                    _events.tryEmit(LoginEvent.Error(friendlyAuthError(message)))
                }
            } finally {
                _uiState.update { it.copy(loading = false) }
            }
        }
    }

    /**
     * Re-sends the signup confirmation. The UI also shows a countdown, and
     * Supabase enforces its own per-user and project-wide limits.
     */
    fun resendConfirmation(email: String) {
        if (email.isBlank()) {
            _events.tryEmit(LoginEvent.Error("Enter your email address first."))
            return
        }
        val current = _uiState.value
        if (current.loading || current.resending || current.resendCooldownSeconds > 0) return

        viewModelScope.launch {
            _uiState.update { it.copy(resending = true, needsConfirmation = true) }
            try {
                auth.resendSignupConfirmation(email.trim())
                _events.tryEmit(LoginEvent.ConfirmationResent)
                _uiState.update { it.copy(resendCooldownSeconds = RESEND_COOLDOWN_SECONDS) }
                startCooldown()
            } catch (error: Exception) {
                _events.tryEmit(LoginEvent.Error(friendlyAuthError(error.message.orEmpty())))
            } finally {
                _uiState.update { it.copy(resending = false) }
            }
        }
    }

    fun signInWithGoogle() {
        if (_uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true) }
            runCatching { auth.signInWithGoogle() }
                .onFailure {
                    _events.tryEmit(
                        LoginEvent.Error("Google sign-in failed: ${it.message}")
                    )
                }
            _uiState.update { it.copy(loading = false) }
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            while (_uiState.value.resendCooldownSeconds > 0) {
                delay(1_000)
                _uiState.update {
                    it.copy(resendCooldownSeconds = (it.resendCooldownSeconds - 1).coerceAtLeast(0))
                }
            }
        }
    }

    private fun friendlyAuthError(message: String): String = when {
        message.contains("rate limit", ignoreCase = true) ||
            message.contains("too many", ignoreCase = true) ||
            message.contains("429") ->
            "Too many attempts. Please wait a minute and try again."
        else -> message.ifBlank { "Something went wrong. Please try again." }
    }

    override fun onCleared() {
        cooldownJob?.cancel()
        super.onCleared()
    }
}
