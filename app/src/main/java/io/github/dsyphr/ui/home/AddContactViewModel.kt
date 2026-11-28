package io.github.dsyphr.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.dsyphr.data.repo.ContactsRepository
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

data class AddContactUiState(
    val username: String = "",
    val loading: Boolean = false,
)

sealed interface AddContactEvent {
    data class Added(val username: String) : AddContactEvent
    data class Error(val message: String) : AddContactEvent
}

class AddContactViewModel(
    private val currentUserId: String,
    private val profileDirectory: ProfileDirectory,
    private val contactsRepository: ContactsRepository,
) : ViewModel() {

    companion object {
        fun factory(container: AppContainer, currentUserId: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    AddContactViewModel(
                        currentUserId = currentUserId,
                        profileDirectory = container.profileDirectory,
                        contactsRepository = container.contactsRepository,
                    )
                }
            }
    }

    private val _uiState = MutableStateFlow(AddContactUiState())
    val uiState: StateFlow<AddContactUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AddContactEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<AddContactEvent> = _events.asSharedFlow()

    fun onUsernameChange(value: String) {
        _uiState.update { it.copy(username = value) }
    }

    fun addContact() {
        val username = _uiState.value.username.trim()
        if (username.isEmpty() || _uiState.value.loading) return
        _uiState.update { it.copy(loading = true) }
        viewModelScope.launch {
            try {
                val profile = profileDirectory.findByUsername(username)
                when {
                    profile == null ->
                        _events.tryEmit(AddContactEvent.Error("User might not exist"))

                    profile.id == currentUserId ->
                        _events.tryEmit(AddContactEvent.Error("That's your own username"))

                    else -> {
                        contactsRepository.addContact(profile.id)
                        _events.tryEmit(AddContactEvent.Added(profile.username))
                    }
                }
            } catch (error: Exception) {
                _events.tryEmit(
                    AddContactEvent.Error("Could not add contact: ${error.message}")
                )
            } finally {
                _uiState.update { it.copy(loading = false) }
            }
        }
    }
}
