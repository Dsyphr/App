package io.github.dsyphr.ui.root

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.dsyphr.data.repo.AuthSessionSource
import io.github.dsyphr.data.repo.ProfileDirectory
import io.github.dsyphr.data.repo.PushTokenRegistrar
import io.github.dsyphr.di.AppContainer
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

sealed interface RootNavigation {
    data object Login : RootNavigation
    data object Home : RootNavigation
    data class Chat(val username: String, val uid: String) : RootNavigation
}

class RootViewModel(
    private val authSession: AuthSessionSource,
    private val profileDirectory: ProfileDirectory,
    private val pushTokenRegistrar: PushTokenRegistrar,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    companion object {
        private const val PENDING_CHAT = "pending_chat_id"

        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                RootViewModel(
                    authSession = container.authSession,
                    profileDirectory = container.profileDirectory,
                    pushTokenRegistrar = container.pushTokenRegistrar,
                    savedStateHandle = createSavedStateHandle(),
                )
            }
        }
    }

    val sessionStatus: StateFlow<SessionStatus> = authSession.sessionStatus

    private val _navigation = MutableSharedFlow<RootNavigation>(
        replay = 1,
        extraBufferCapacity = 4,
    )
    val navigation: SharedFlow<RootNavigation> = _navigation.asSharedFlow()

    init {
        viewModelScope.launch {
            authSession.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        runCatching { pushTokenRegistrar.register() }
                        val pending = savedStateHandle.get<String>(PENDING_CHAT)
                        if (pending != null) {
                            resolveChat(pending)
                        } else {
                            _navigation.tryEmit(RootNavigation.Home)
                        }
                    }

                    is SessionStatus.NotAuthenticated -> {
                        savedStateHandle.remove<String>(PENDING_CHAT)
                        _navigation.tryEmit(RootNavigation.Login)
                    }

                    is SessionStatus.RefreshFailure -> {
                        _navigation.tryEmit(RootNavigation.Login)
                    }

                    SessionStatus.Initializing -> Unit
                }
            }
        }
    }

    fun onChatIntent(chatId: String) {
        savedStateHandle[PENDING_CHAT] = chatId
        if (authSession.sessionStatus.value is SessionStatus.Authenticated) {
            viewModelScope.launch { resolveChat(chatId) }
        }
    }

    private suspend fun resolveChat(chatId: String) {
        val me = authSession.currentUserId().orEmpty()
        val otherUid = chatId.split('_').firstOrNull { it.isNotBlank() && it != me }
        savedStateHandle.remove<String>(PENDING_CHAT)
        if (otherUid == null) {
            _navigation.tryEmit(RootNavigation.Home)
            return
        }
        val username = runCatching {
            profileDirectory.findById(otherUid)?.username
        }.getOrNull() ?: otherUid
        _navigation.tryEmit(RootNavigation.Chat(username, otherUid))
    }
}
