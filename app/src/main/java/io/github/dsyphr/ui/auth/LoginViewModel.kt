package io.github.dsyphr.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.dsyphr.data.repo.AuthActions
import io.github.dsyphr.di.AppContainer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(val loading: Boolean = false)

sealed interface LoginEvent {
    data object NeedsConfirmation : LoginEvent
    data class Error(val message: String) : LoginEvent
}

class LoginViewModel(private val auth: AuthActions) : ViewModel() {
    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { LoginViewModel(container.authActions) }
        }
    }

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<LoginEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<LoginEvent> = _events.asSharedFlow()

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
                    _events.tryEmit(LoginEvent.NeedsConfirmation)
                }
            } catch (error: Exception) {
                val message = error.message ?: "Sign in failed"
                if (message.contains("confirm", ignoreCase = true)) {
                    _events.tryEmit(LoginEvent.NeedsConfirmation)
                } else {
                    _events.tryEmit(LoginEvent.Error(message))
                }
            } finally {
                _uiState.update { it.copy(loading = false) }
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
}
