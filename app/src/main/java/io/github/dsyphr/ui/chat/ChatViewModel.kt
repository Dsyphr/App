package io.github.dsyphr.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.dsyphr.TranslationProvider
import io.github.dsyphr.data.model.MessageDto
import io.github.dsyphr.data.model.toEpochMillis
import io.github.dsyphr.data.repo.ChatProfileSource
import io.github.dsyphr.data.repo.ChatRepository
import io.github.dsyphr.data.repo.MessageChange
import io.github.dsyphr.data.repo.SafetyRepository
import io.github.dsyphr.data.repo.generateChatId
import io.github.dsyphr.dataClasses.MessageItem
import io.github.dsyphr.dataClasses.User
import io.github.dsyphr.di.AppContainer
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.ModelDownloadState
import io.github.dsyphr.ui.TransferProgress
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val otherUser: User,
    val currentLanguage: TranslationLanguage = TranslationLanguage.HINDI,
    val messages: List<MessageItem> = emptyList(),
    val isLoading: Boolean = true,
    val isLoadingOlder: Boolean = false,
    val hasMore: Boolean = false,
    val searchOpen: Boolean = false,
    val searchQuery: String = "",
    val draft: String = "",
    val sending: Boolean = false,
    val batchActive: Boolean = false,
    val batchFraction: Float = 0f,
    val modelLoading: Boolean = false,
    val download: TransferProgress? = null,
) {
    val visibleMessages: List<MessageItem>
        get() {
            val query = searchQuery.trim()
            if (query.isBlank()) return messages
            return messages.filter { item ->
                item.message.contains(query, ignoreCase = true) ||
                    item.originalMessage.contains(query, ignoreCase = true)
            }
        }
}

sealed interface ChatEvent {
    data class Error(val message: String) : ChatEvent
    data object UserBlocked : ChatEvent
    data object UserReported : ChatEvent
}

class ChatViewModel(
    private val chatId: String,
    private val currentUserId: String,
    private val otherUser: User,
    private val chatRepository: ChatRepository,
    private val profileSource: ChatProfileSource,
    private val translations: TranslationProvider,
    private val safetyRepository: SafetyRepository,
) : ViewModel() {

    companion object {
        fun factory(container: AppContainer, currentUserId: String, otherUser: User): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ChatViewModel(
                        chatId = generateChatId(currentUserId, otherUser.uid),
                        currentUserId = currentUserId,
                        otherUser = otherUser,
                        chatRepository = container.chatRepository,
                        profileSource = container.profileSource,
                        translations = container.translations,
                        safetyRepository = container.safetyRepository,
                    )
                }
            }
    }

    private val _uiState = MutableStateFlow(ChatUiState(otherUser = otherUser))
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ChatEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ChatEvent> = _events.asSharedFlow()

    private val raw = LinkedHashMap<String, MessageDto>()
    private val translated = HashMap<String, String>()
    private val lowConfidence = HashMap<String, Boolean>()
    private val readRequests = Channel<Unit>(Channel.CONFLATED)

    private var currentUsername = "You"
    private var oldestCursor: String? = null
    private var loadingOlder = false
    private var translationJob: Job? = null
    private var chatEnsured = false
    private var languageReady = false

    init {
        viewModelScope.launch {
            for (ignored in readRequests) {
                runCatching { chatRepository.markChatRead(chatId, currentUserId) }
            }
        }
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
            val profile = runCatching { profileSource.currentProfile() }.getOrNull()
            currentUsername = profile?.username?.takeIf { it.isNotBlank() } ?: "You"
            val language = profile?.language
                ?.let(TranslationLanguage::fromFlores)
                ?: TranslationLanguage.HINDI
            applyLanguage(language, force = true)
            languageReady = true
            scheduleTranslations()
            chatEnsured = runCatching {
                chatRepository.ensureChat(currentUserId, otherUser.uid)
            }.onFailure {
                _events.tryEmit(ChatEvent.Error("Could not open conversation"))
            }.isSuccess
            loadInitial()
        }
        viewModelScope.launch {
            chatRepository.observeMessages(chatId)
                .catch { error ->
                    _events.tryEmit(
                        ChatEvent.Error(error.message ?: "Live updates unavailable"),
                    )
                }
                .collect(::onChange)
        }
    }

    fun onDraftChange(value: String) {
        _uiState.update { it.copy(draft = value) }
    }

    fun onSearchOpenChange(open: Boolean) {
        _uiState.update {
            it.copy(searchOpen = open, searchQuery = if (open) it.searchQuery else "")
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun loadOlder() {
        val cursor = oldestCursor ?: return
        if (loadingOlder || !_uiState.value.hasMore) return
        loadingOlder = true
        _uiState.update { it.copy(isLoadingOlder = true) }
        viewModelScope.launch {
            try {
                val page = chatRepository.messages(
                    chatId = chatId,
                    before = cursor,
                    limit = ChatRepository.PAGE_SIZE,
                )
                page.forEach { dto -> raw.putIfAbsent(dto.id, dto) }
                if (page.isNotEmpty()) {
                    oldestCursor = page.last().createdAt
                }
                _uiState.update {
                    it.copy(
                        hasMore = page.size == ChatRepository.PAGE_SIZE,
                        isLoadingOlder = false,
                    )
                }
                if (page.any { it.senderId != currentUserId && it.readAt == null }) {
                    readRequests.trySend(Unit)
                }
                refresh()
            } catch (error: Exception) {
                _uiState.update { it.copy(isLoadingOlder = false) }
                _events.tryEmit(ChatEvent.Error("Could not load older messages"))
            } finally {
                loadingOlder = false
            }
        }
    }

    fun sendMessage() {
        val text = _uiState.value.draft.trim()
        if (text.isEmpty() || _uiState.value.sending) return
        _uiState.update { it.copy(sending = true) }
        viewModelScope.launch {
            try {
                if (!chatEnsured) {
                    chatRepository.ensureChat(currentUserId, otherUser.uid)
                    chatEnsured = true
                }
                val dto = chatRepository.sendMessage(
                    chatId = chatId,
                    senderId = currentUserId,
                    body = text,
                )
                raw[dto.id] = dto
                translated.remove(dto.id)
                _uiState.update { it.copy(draft = "", sending = false) }
                refresh()

                if (_uiState.value.currentLanguage != TranslationLanguage.ENGLISH) {
                    viewModelScope.launch {
                        val english = translations.translate(
                            text,
                            _uiState.value.currentLanguage,
                            TranslationLanguage.ENGLISH,
                        ).getOrNull()
                        if (!english.isNullOrBlank()) {
                            runCatching {
                                chatRepository.updateEngBody(dto.id, english)
                            }
                        }
                    }
                }
            } catch (error: Exception) {
                _uiState.update { it.copy(sending = false) }
                _events.tryEmit(ChatEvent.Error("Failed to send message"))
            }
        }
    }

    private suspend fun loadInitial() {
        try {
            val initial = chatRepository.messages(
                chatId = chatId,
                limit = ChatRepository.PAGE_SIZE,
            )
            // Keep any newer Realtime row that arrived while this query ran.
            initial.forEach { dto -> raw.putIfAbsent(dto.id, dto) }
            oldestCursor = initial.lastOrNull()?.createdAt
            _uiState.update {
                it.copy(
                    isLoading = false,
                    hasMore = initial.size == ChatRepository.PAGE_SIZE,
                )
            }
            if (initial.any { it.senderId != currentUserId && it.readAt == null }) {
                readRequests.trySend(Unit)
            }
            refresh()
        } catch (error: Exception) {
            _uiState.update { it.copy(isLoading = false) }
            _events.tryEmit(ChatEvent.Error("Failed to load messages"))
        }
    }

    private fun onChange(change: MessageChange) {
        when (change) {
            is MessageChange.Upserted -> {
                val dto = change.message
                val previous = raw.put(dto.id, dto)
                if (previous?.engBody != dto.engBody) {
                    translated.remove(dto.id)
                    lowConfidence.remove(dto.id)
                }
                if (dto.senderId != currentUserId && dto.readAt == null) {
                    readRequests.trySend(Unit)
                }
                refresh()
            }

            is MessageChange.Deleted -> {
                raw.remove(change.id)
                translated.remove(change.id)
                refresh()
            }
        }
    }

    private fun applyLanguage(language: TranslationLanguage, force: Boolean = false) {
        val previous = _uiState.value.currentLanguage
        if (!force && previous == language) {
            scheduleTranslations()
            return
        }
        translationJob?.cancel()
        translationJob = null
        if (previous != language) {
            translated.clear()
            lowConfidence.clear()
        }
        _uiState.update { it.copy(currentLanguage = language) }
        refresh()
    }

    private fun refresh() {
        val items = raw.values
            .sortedByDescending { it.createdAt.toEpochMillis() }
            .map { dto ->
                val mine = dto.senderId == currentUserId
                val display = when {
                    mine -> dto.body

                    _uiState.value.currentLanguage == TranslationLanguage.ENGLISH ->
                        dto.engBody ?: dto.body

                    else -> translated[dto.id] ?: dto.body
                }
                MessageItem(
                    message = display,
                    sender = if (mine) {
                        User(currentUsername, currentUserId)
                    } else {
                        otherUser
                    },
                    seconds = dto.createdAt.toEpochMillis() / 1000,
                    originalMessage = dto.body,
                    pivotMessage = dto.engBody,
                    id = dto.id,
                    read = dto.readAt != null,
                    lowConfidence = lowConfidence[dto.id] == true,
                    transliterated = !mine &&
                        MessageSource.isTransliterated(dto.body, dto.engBody),
                )
            }
        _uiState.update { it.copy(messages = items) }
        scheduleTranslations()
    }

    private fun scheduleTranslations() {
        if (!languageReady) return
        val language = _uiState.value.currentLanguage
        if (language == TranslationLanguage.ENGLISH) return
        if (translationJob?.isActive == true) return

        translationJob = viewModelScope.launch {
            try {
                while (true) {
                    val pending = raw.values
                        .filter { dto ->
                            dto.senderId != currentUserId &&
                                !dto.engBody.isNullOrBlank() &&
                                translated[dto.id] == null
                        }
                        .sortedBy { it.createdAt.toEpochMillis() }
                    if (pending.isEmpty()) break

                    val results = translations.translateBatchWithConfidence(
                        texts = pending.map { it.engBody.orEmpty() },
                        from = TranslationLanguage.ENGLISH,
                        to = language,
                    )
                    var anyTranslated = false
                    results.forEachIndexed { index, result ->
                        result.onSuccess { value ->
                            translated[pending[index].id] = value.text
                            val heuristic = TranslationConfidence.isLow(
                                source = pending[index].engBody.orEmpty(),
                                output = value.text,
                                target = language,
                            )
                            // Decoder log-prob/margin were measured but do not
                            // separate good from bad translations (held-out
                            // AUC ~0.5), so they are diagnostics only.
                            lowConfidence[pending[index].id] = heuristic
                            anyTranslated = true
                        }
                    }
                    if (!anyTranslated) break
                    refresh()
                }
            } catch (error: Exception) {
                _events.tryEmit(ChatEvent.Error("Translation failed"))
            } finally {
                translationJob = null
            }
        }
    }

    fun blockUser() {
        viewModelScope.launch {
            runCatching { safetyRepository.block(otherUser.uid) }
                .onSuccess { _events.tryEmit(ChatEvent.UserBlocked) }
                .onFailure { _events.tryEmit(ChatEvent.Error("Could not block this user.")) }
        }
    }

    fun reportUser(reason: String, details: String?) {
        viewModelScope.launch {
            runCatching { safetyRepository.report(otherUser.uid, reason, details) }
                .onSuccess { _events.tryEmit(ChatEvent.UserReported) }
                .onFailure { _events.tryEmit(ChatEvent.Error("Could not submit the report.")) }
        }
    }

    override fun onCleared() {
        translationJob?.cancel()
        super.onCleared()
    }
}
