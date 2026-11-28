package io.github.dsyphr.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.dsyphr.data.repo.AuthActions
import io.github.dsyphr.data.repo.ProfileDirectory
import io.github.dsyphr.di.AppContainer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SignupUiState(val loading: Boolean = false)

sealed interface SignupEvent {
    data object NeedsConfirmation : SignupEvent
    data class Error(val message: String) : SignupEvent
}

class SignupViewModel(
    private val auth: AuthActions,
    private val profiles: ProfileDirectory,
) : ViewModel() {
    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { SignupViewModel(container.authActions, container.profileDirectory) }
        }
    }

    private val _uiState = MutableStateFlow(SignupUiState())
    val uiState: StateFlow<SignupUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SignupEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<SignupEvent> = _events.asSharedFlow()

    fun signUp(username: String, email: String, password: String, confirm: String) {
        if (_uiState.value.loading) return
        if (password != confirm) {
            _events.tryEmit(SignupEvent.Error("Passwords do not match"))
            return
        }
        if (username.isBlank() || email.isBlank() || password.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true) }
            try {
                if (!profiles.isUsernameAvailable(username.trim())) {
                    _events.tryEmit(SignupEvent.Error("Username is already taken"))
                } else {
                    auth.signUp(email.trim(), password, username.trim())
                    if (auth.currentUser() != null) {
                        // The RootViewModel reacts to the authenticated session.
                    } else {
                        _events.tryEmit(SignupEvent.NeedsConfirmation)
                    }
                }
            } catch (error: Exception) {
                _events.tryEmit(
                    SignupEvent.Error("Sign up failed: ${error.message}")
                )
            } finally {
                _uiState.update { it.copy(loading = false) }
            }
        }
    }
}
