package io.github.dsyphr.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.dsyphr.TranslationProvider
import io.github.dsyphr.data.model.ChatMessage
import io.github.dsyphr.data.model.ContactSummaryDto
import io.github.dsyphr.data.model.toEpochMillis
import io.github.dsyphr.data.repo.ChatProfileSource
import io.github.dsyphr.data.repo.ContactsRepository
import io.github.dsyphr.di.AppContainer
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.ModelDownloadState
import io.github.dsyphr.ui.TransferProgress
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ContactWithLastMessage(
    val username: String,
    val contactId: String,
    val lastMessage: ChatMessage?,
    val originalLastBody: String? = null,
    val unread: Boolean = false,
)

data class HomeUiState(
    val contacts: List<ContactWithLastMessage> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = true,
    val error: String? = null,
    val currentLanguage: TranslationLanguage = TranslationLanguage.HINDI,
    val batchActive: Boolean = false,
    val batchFraction: Float = 0f,
    val modelLoading: Boolean = false,
    val download: TransferProgress? = null,
) {
    val visibleContacts: List<ContactWithLastMessage>
        get() {
            val query = searchQuery.trim()
            if (query.isBlank()) return contacts
            return contacts.filter { contact ->
                contact.username.contains(query, ignoreCase = true) ||
                    contact.lastMessage?.body?.contains(query, ignoreCase = true) == true ||
                    contact.originalLastBody?.contains(query, ignoreCase = true) == true
            }
        }
}

sealed interface HomeEvent {
    data class Error(val message: String) : HomeEvent
}

class HomeViewModel(
    private val currentUserId: String,
    private val contactsRepository: ContactsRepository,
    private val profileSource: ChatProfileSource,
    private val translations: TranslationProvider,
) : ViewModel() {

    companion object {
        fun factory(container: AppContainer, currentUserId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                HomeViewModel(
                    currentUserId = currentUserId,
                    contactsRepository = container.contactsRepository,
                    profileSource = container.profileSource,
                    translations = container.translations,
                )
            }
        }
    }

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<HomeEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<HomeEvent> = _events.asSharedFlow()

    private var rawContacts: List<ContactSummaryDto> = emptyList()
    private val translated = HashMap<String, String>()
    private var translationJob: Job? = null
    private var languageReady = false

    init {
        viewModelScope.launch {
            translations.batchProgressFlow().collect { progress ->
                _uiState.update {
                    it.copy(
                        batchActive = progress.active,
                        batchFraction = progress.fraction,
                    )
                }
            }
        }
        viewModelScope.launch {
            translations.modelState().collect { states ->
                val download = states.values
                    .filterIsInstance<ModelDownloadState.Downloading>()
                    .maxByOrNull { it.totalBytes }
                _uiState.update {
                    it.copy(
                        modelLoading = states.values.any { state ->
                            state is ModelDownloadState.Loading
                        },
                        download = download?.let { state ->
                            TransferProgress(state.downloadedBytes, state.totalBytes)
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            val language = runCatching { profileSource.currentProfile()?.language }
                .getOrNull()
                ?.let(TranslationLanguage::fromFlores)
                ?: TranslationLanguage.HINDI
            _uiState.update { it.copy(currentLanguage = language) }
            languageReady = true
            refresh()
        }
        observeChanges()
    }

    @OptIn(FlowPreview::class)
    private fun observeChanges() {
        viewModelScope.launch {
            contactsRepository.observeContactChanges()
                .debounce(250)
                .catch { _events.tryEmit(HomeEvent.Error("Live updates unavailable")) }
                .collect { refresh() }
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = _uiState.value.contacts.isEmpty()) }
            try {
                rawContacts = contactsRepository.getContacts()
                _uiState.update { it.copy(isLoading = false, error = null) }
                publish()
                scheduleTranslations()
            } catch (error: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = "Could not load contacts",
                    )
                }
                _events.tryEmit(HomeEvent.Error("Could not load contacts"))
            }
        }
    }

    private fun publish() {
        val language = _uiState.value.currentLanguage
        val contacts = rawContacts.map { dto ->
            val last = dto.lastBody?.let {
                val mine = dto.lastSenderId == currentUserId
                val display = when {
                    mine -> dto.lastBody.orEmpty()

                    language == TranslationLanguage.ENGLISH ->
                        dto.lastEngBody ?: dto.lastBody.orEmpty()

                    else -> translated[dto.contactId] ?: dto.lastBody.orEmpty()
                }
                ChatMessage(
                    body = display,
                    senderId = dto.lastSenderId.orEmpty(),
                    createdAt = dto.lastCreatedAt?.toEpochMillis() ?: 0L,
                    engBody = dto.lastEngBody,
                    readAt = dto.lastReadAt,
                )
            }
            ContactWithLastMessage(
                username = dto.username,
                contactId = dto.contactId,
                lastMessage = last,
                originalLastBody = dto.lastBody,
                unread = dto.lastSenderId != null &&
                    dto.lastSenderId != currentUserId &&
                    dto.lastReadAt == null,
            )
        }
        _uiState.update { it.copy(contacts = contacts) }
    }

    private fun scheduleTranslations() {
        if (!languageReady) return
        val language = _uiState.value.currentLanguage
        if (language == TranslationLanguage.ENGLISH) return
        if (translationJob?.isActive == true) return

        translationJob = viewModelScope.launch {
            try {
                while (true) {
                    val pending = rawContacts.filter { dto ->
                        dto.lastSenderId != currentUserId &&
                            !dto.lastEngBody.isNullOrBlank() &&
                            translated[dto.contactId] == null
                    }
                    if (pending.isEmpty()) break
                    val results = translations.translateBatch(
                        texts = pending.map { it.lastEngBody.orEmpty() },
                        from = TranslationLanguage.ENGLISH,
                        to = language,
                    )
                    var any = false
                    results.forEachIndexed { index, result ->
                        result.onSuccess { value ->
                            translated[pending[index].contactId] = value
                            any = true
                        }
                    }
                    if (!any) break
                    publish()
                }
            } catch (_: Exception) {
                _events.tryEmit(HomeEvent.Error("Preview translation failed"))
            } finally {
                translationJob = null
            }
        }
    }

    override fun onCleared() {
        translationJob?.cancel()
        super.onCleared()
    }
}
