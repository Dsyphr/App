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

    fun signInWithGoogle() = runGoogle { auth.signInWithGoogle() }

    fun signInWithGoogleIdToken(idToken: String, nonce: String) =
        runGoogle { auth.signInWithGoogleIdToken(idToken, nonce) }

    private fun runGoogle(block: suspend () -> Unit) {
        if (_uiState.value.loading) return
        viewModelScope.launch {
            _uiState.update { it.copy(loading = true) }
            runCatching { block() }
                .onFailure {
                    val message = it.message.orEmpty()
                    _events.tryEmit(
                        LoginEvent.Error(
                            when {
                                message.contains("cancel", ignoreCase = true) ->
                                    "Google sign-in was cancelled."

                                message.isBlank() -> "Google sign-in failed. Please try again."

                                else -> "Google sign-in failed: $message"
                            },
                        ),
                    )
                }
            _uiState.update { it.copy(loading = false) }
        }
    }
}
