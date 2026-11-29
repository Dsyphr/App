package io.github.dsyphr.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.dsyphr.data.model.BlockedUser
import io.github.dsyphr.data.repo.AccountDeleter
import io.github.dsyphr.data.repo.PushTokenRegistrar
import io.github.dsyphr.data.repo.SafetyRepository
import io.github.dsyphr.data.repo.SettingsAuthSource
import io.github.dsyphr.data.repo.SettingsProfileSource
import io.github.dsyphr.di.AppContainer
import io.github.dsyphr.translation.TranslationLanguage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val email: String = "",
    val username: String = "",
    val language: TranslationLanguage = TranslationLanguage.HINDI,
    val isLoading: Boolean = true,
    val signingOut: Boolean = false,
    val savingUsername: Boolean = false,
    val usernameError: String? = null,
    val savingLanguage: Boolean = false,
    val languageError: String? = null,
    val deleting: Boolean = false,
    val deleteError: String? = null,
    val blockedUsers: List<BlockedUser> = emptyList(),
    val blockedLoading: Boolean = false,
)

sealed interface SettingsEvent {
    data object LoggedOut : SettingsEvent
    data object Deleted : SettingsEvent
    data object UsernameUpdated : SettingsEvent
    data object LanguageUpdated : SettingsEvent
    data class Error(val message: String) : SettingsEvent
}

class SettingsViewModel(
    private val profileSource: SettingsProfileSource,
    private val authSource: SettingsAuthSource,
    private val accountDeleter: AccountDeleter,
    private val pushTokenRegistrar: PushTokenRegistrar,
    private val safetyRepository: SafetyRepository,
) : ViewModel() {

    companion object {
        val USERNAME_PATTERN = Regex("^[A-Za-z0-9._+-]{3,32}$")

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SettingsViewModel(
                    profileSource = container.settingsProfile,
                    authSource = container.settingsAuth,
                    accountDeleter = container.accountDeleter,
                    pushTokenRegistrar = container.pushTokenRegistrar,
                    safetyRepository = container.safetyRepository,
                )
            }
        }
    }

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val email = authSource.currentEmail().orEmpty()
            val profile = runCatching { profileSource.currentProfile() }.getOrNull()
            _uiState.update {
                it.copy(
                    email = email,
                    username = profile?.username.orEmpty(),
                    language = profile?.language
                        ?.let(TranslationLanguage::fromFlores)
                        ?: TranslationLanguage.HINDI,
                    isLoading = false,
                )
            }
        }
    }

    fun updateUsername(candidate: String) {
        val value = candidate.trim()
        val current = _uiState.value.username
        if (value.isEmpty() || _uiState.value.savingUsername) return
        if (value == current) {
            _events.tryEmit(SettingsEvent.UsernameUpdated)
            return
        }
        if (!USERNAME_PATTERN.matches(value)) {
            _uiState.update {
                it.copy(
                    usernameError =
                        "Use 3–32 letters, numbers, dots, underscores, plus signs or hyphens.",
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(savingUsername = true, usernameError = null) }
            try {
                if (!value.equals(current, ignoreCase = true) &&
                    !profileSource.isUsernameAvailable(value)
                ) {
                    _uiState.update {
                        it.copy(usernameError = "That username is already taken.")
                    }
                } else {
                    profileSource.updateUsername(value)
                    _uiState.update { it.copy(username = value) }
                    _events.tryEmit(SettingsEvent.UsernameUpdated)
                }
            } catch (error: Exception) {
                val message = error.message.orEmpty()
                _uiState.update {
                    it.copy(
                        usernameError = if (
                            message.contains("duplicate", true) ||
                            message.contains("unique", true)
                        ) {
                            "That username is already taken."
                        } else {
                            error.message ?: "Could not update username. Try again."
                        },
                    )
                }
            } finally {
                _uiState.update { it.copy(savingUsername = false) }
            }
        }
    }

    fun updateLanguage(language: TranslationLanguage) {
        if (language == _uiState.value.language || _uiState.value.savingLanguage) return
        viewModelScope.launch {
            _uiState.update { it.copy(savingLanguage = true, languageError = null) }
            try {
                profileSource.updateLanguage(language.flores)
                _uiState.update { it.copy(language = language) }
                _events.tryEmit(SettingsEvent.LanguageUpdated)
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(languageError = error.message ?: "Could not update language.")
                }
            } finally {
                _uiState.update { it.copy(savingLanguage = false) }
            }
        }
    }

    fun loadBlockedUsers() {
        viewModelScope.launch {
            _uiState.update { it.copy(blockedLoading = true) }
            runCatching { safetyRepository.blockedUsers() }
                .onSuccess { users -> _uiState.update { it.copy(blockedUsers = users) } }
                .onFailure { _events.tryEmit(SettingsEvent.Error("Could not load blocked users")) }
            _uiState.update { it.copy(blockedLoading = false) }
        }
    }

    fun unblock(userId: String) {
        viewModelScope.launch {
            runCatching { safetyRepository.unblock(userId) }
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(blockedUsers = state.blockedUsers.filterNot { it.id == userId })
                    }
                }
                .onFailure { _events.tryEmit(SettingsEvent.Error("Could not unblock this user")) }
        }
    }

    fun logout() {
        if (_uiState.value.signingOut) return
        viewModelScope.launch {
            _uiState.update { it.copy(signingOut = true) }
            try {
                runCatching { pushTokenRegistrar.unregister() }
                authSource.signOut()
                _events.tryEmit(SettingsEvent.LoggedOut)
            } catch (error: Exception) {
                _uiState.update { it.copy(signingOut = false) }
                _events.tryEmit(SettingsEvent.Error(error.message ?: "Sign out failed"))
            }
        }
    }

    fun deleteAccount() {
        if (_uiState.value.deleting) return
        viewModelScope.launch {
            _uiState.update { it.copy(deleting = true, deleteError = null) }
            try {
                accountDeleter.deleteAccount()
                _events.tryEmit(SettingsEvent.Deleted)
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(deleteError = error.message ?: "Account deletion failed")
                }
            } finally {
                _uiState.update { it.copy(deleting = false) }
            }
        }
    }
}
