package io.github.dsyphr.screens.chat

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.dsyphr.TranslationManager
import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.model.MessageDto
import io.github.dsyphr.data.model.toEpochMillis
import io.github.dsyphr.data.repo.ChatRepository
import io.github.dsyphr.data.repo.ProfileRepository
import io.github.dsyphr.data.repo.generateChatId
import io.github.dsyphr.dataClasses.MessageItem
import io.github.dsyphr.dataClasses.User
import io.github.dsyphr.screens.chat.components.MessageCard
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.ModelDownloadState
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeOldRecord
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private fun MessageDto.toMessageItem(
    currentUserId: String,
    currentUsername: String,
    secondUser: User,
): MessageItem {
    val sender = if (senderId == secondUser.uid) secondUser else User(currentUsername, currentUserId)
    return MessageItem(
        message = engBody ?: body,
        sender = sender,
        seconds = createdAt.toEpochMillis() / 1000,
        originalMessage = body,
        pivotMessage = engBody,
        id = id,
        read = readAt != null,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(modifier: Modifier = Modifier, secondUser: User, onBack: () -> Unit = {}) {
    val currentUserId = SupabaseProvider.currentUserId().orEmpty()
    if (currentUserId.isBlank()) {
        Text("Not signed in", modifier = modifier.padding(16.dp))
        return
    }

    val chatId = generateChatId(currentUserId, secondUser.uid)
    val context = LocalContext.current
    val translationManager = remember { TranslationManager.getInstance(context) }
    val chatRepository = remember { ChatRepository() }
    val profileRepository = remember { ProfileRepository() }
    val scope = rememberCoroutineScope()

    val rawItems = remember { mutableStateListOf<MessageItem>() }
    val channelName = remember(chatId) { "messages:$chatId:${java.util.UUID.randomUUID()}" }
    val displayItems = remember { mutableStateListOf<MessageItem>() }
    val listState = rememberLazyListState()
    var hasMore by remember(chatId) { mutableStateOf(true) }
    var loadingOlder by remember(chatId) { mutableStateOf(false) }
    var oldestCursor by remember(chatId) { mutableStateOf<String?>(null) }
    var currentUsername by remember { mutableStateOf("You") }
    var displayLanguage by remember { mutableStateOf<TranslationLanguage?>(null) }
    var currentLanguage by remember { mutableStateOf(TranslationLanguage.HINDI) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val batchProgress by translationManager.batchProgressFlow().collectAsState()
    val modelState by translationManager.modelState().collectAsState()
    val activeDownload = modelState.values
        .filterIsInstance<ModelDownloadState.Downloading>()
        .maxByOrNull { it.totalBytes }
    val modelLoading = modelState.values.any { it is ModelDownloadState.Loading }

    fun upsertRaw(item: MessageItem) {
        val index = rawItems.indexOfFirst { it.id == item.id }
        if (index >= 0) rawItems[index] = item else rawItems.add(item)
        rawItems.sortByDescending { it.seconds ?: 0L }
    }

    suspend fun loadOlder() {
        val cursor = oldestCursor ?: return
        if (loadingOlder || !hasMore) return
        loadingOlder = true
        try {
            val page = chatRepository.messages(
                chatId = chatId,
                before = cursor,
                limit = ChatRepository.PAGE_SIZE,
            )
            page.forEach { dto ->
                if (rawItems.none { it.id == dto.id }) {
                    rawItems.add(
                        dto.toMessageItem(currentUserId, currentUsername, secondUser)
                    )
                }
            }
            rawItems.sortByDescending { it.seconds ?: 0L }
            if (page.isNotEmpty()) {
                oldestCursor = page.last().createdAt
                if (page.any { it.senderId != currentUserId && it.readAt == null }) {
                    runCatching { chatRepository.markChatRead(chatId, currentUserId) }
                }
            }
            hasMore = page.size == ChatRepository.PAGE_SIZE
        } catch (_: Exception) {
            // Keep the current page; the user can retry by scrolling again.
        } finally {
            loadingOlder = false
        }
    }

    // Load the profile/initial messages, then subscribe to new/updated rows.
    LaunchedEffect(chatId) {
        val profile = runCatching { profileRepository.currentProfile() }.getOrNull()
        currentUsername = profile?.username?.takeIf { it.isNotBlank() } ?: "You"
        currentLanguage = profile?.language
            ?.let(TranslationLanguage::fromFlores)
            ?: TranslationLanguage.HINDI

        runCatching {
            chatRepository.ensureChat(currentUserId, secondUser.uid)
            val initial = chatRepository.messages(chatId, limit = ChatRepository.PAGE_SIZE)
            rawItems.clear()
            rawItems.addAll(
                initial.map { it.toMessageItem(currentUserId, currentUsername, secondUser) }
                    .sortedByDescending { it.seconds ?: 0L }
            )
            oldestCursor = initial.lastOrNull()?.createdAt
            hasMore = initial.size == ChatRepository.PAGE_SIZE
            if (initial.any { it.senderId != currentUserId && it.readAt == null }) {
                runCatching { chatRepository.markChatRead(chatId, currentUserId) }
            }
        }.onFailure {
            Toast.makeText(context, "Failed to load messages", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(chatId) {
        val supabase = SupabaseProvider.supabase
        val channel = supabase.channel(channelName)
        val changes = channel.postgresChangeFlow<PostgresAction>("public") {
            table = "messages"
            filter("chat_id", FilterOperator.EQ, chatId)
        }
        val job = scope.launch {
            runCatching {
                channel.subscribe(blockUntilSubscribed = true)
                changes.collect { action ->
                    when (action) {
                        is PostgresAction.Insert -> {
                            val dto = action.decodeRecord<MessageDto>()
                            upsertRaw(
                                dto.toMessageItem(currentUserId, currentUsername, secondUser)
                            )
                            if (dto.senderId != currentUserId && dto.readAt == null) {
                                runCatching { chatRepository.markChatRead(chatId, currentUserId) }
                            }
                        }

                        is PostgresAction.Update ->
                            upsertRaw(
                                action.decodeRecord<MessageDto>()
                                    .toMessageItem(currentUserId, currentUsername, secondUser)
                            )

                        is PostgresAction.Delete -> {
                            val old = action.decodeOldRecord<MessageDto>()
                            rawItems.removeAll { it.id == old.id }
                            displayItems.removeAll { it.id == old.id }
                        }

                        is PostgresAction.Select -> Unit
                    }
                }
            }
        }
        onDispose {
            job.cancel()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                runCatching { channel.unsubscribe() }
            }
        }
    }

    // Load older messages when the user reaches the top (the last index in the
    // reverseLayout list). Searching disables automatic paging for now.
    LaunchedEffect(listState, displayItems.size, hasMore, loadingOlder, searchQuery) {
        if (searchQuery.isNotBlank()) return@LaunchedEffect
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (hasMore && !loadingOlder && lastVisible >= displayItems.size - 3) {
                    loadOlder()
                }
            }
    }

    // Show messages immediately, then translate the pivots in one sequential
    // batch off the main thread. Preserve translations across Realtime updates
    // while the same language is selected.
    LaunchedEffect(rawItems.toList(), currentLanguage) {
        val snapshot = rawItems.toList()
        if (snapshot.isEmpty()) {
            displayItems.clear()
            return@LaunchedEffect
        }

        val preserve = displayLanguage == currentLanguage
        val prior = if (preserve) displayItems.associateBy { it.id } else emptyMap()
        displayItems.clear()
        displayItems.addAll(
            snapshot.map { item ->
                val previous = prior[item.id]?.message
                item.copy(
                    message = previous ?: if (currentLanguage == TranslationLanguage.ENGLISH) {
                        item.pivotMessage ?: item.originalMessage
                    } else {
                        item.originalMessage
                    }
                )
            }
        )
        displayLanguage = currentLanguage

        if (currentLanguage == TranslationLanguage.ENGLISH) return@LaunchedEffect

        val indices = ArrayList<Int>()
        val texts = ArrayList<String>()
        snapshot.forEachIndexed { index, item ->
            val pivot = item.pivotMessage
            if (!pivot.isNullOrBlank()) {
                indices += index
                texts += pivot
            }
        }
        if (texts.isEmpty()) return@LaunchedEffect

        val results = translationManager.translateBatch(
            texts = texts,
            from = TranslationLanguage.ENGLISH,
            to = currentLanguage,
        )

        val updated = snapshot.toMutableList()
        results.forEachIndexed { i, result ->
            result.onSuccess { translated ->
                val index = indices[i]
                updated[index] = updated[index].copy(message = translated)
            }
        }
        displayItems.clear()
        displayItems.addAll(updated)
        displayLanguage = currentLanguage
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = secondUser.profileImg,
                            contentDescription = secondUser.username,
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            text = secondUser.username,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                    ) {
                        Icon(
                            imageVector = if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = if (showSearch) {
                                "Close message search"
                            } else {
                                "Search messages"
                            },
                        )
                    }
                },
            )
        },
        bottomBar = {
            BasicChatInput(
                chatId = chatId,
                currentUserId = currentUserId,
                currentLanguage = currentLanguage,
                onMessageSent = { dto ->
                    upsertRaw(dto.toMessageItem(currentUserId, currentUsername, secondUser))
                },
            )
        },
        modifier = modifier.navigationBarsPadding(),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search messages") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (activeDownload != null) {
                val total = activeDownload.totalBytes.coerceAtLeast(1)
                Text(
                    "Preparing translation model… " +
                        "${activeDownload.downloadedBytes / (1024 * 1024)} / " +
                        "${activeDownload.totalBytes / (1024 * 1024)} MB",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                LinearProgressIndicator(
                    progress = {
                        (activeDownload.downloadedBytes.toFloat() / total).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (modelLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    "Loading translation engine…",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else if (batchProgress.active) {
                LinearProgressIndicator(
                    progress = { batchProgress.fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            val query = searchQuery.trim()
            val visibleItems = if (query.isBlank()) {
                displayItems
            } else {
                displayItems.filter { item ->
                    item.message.contains(query, ignoreCase = true) ||
                        item.originalMessage.contains(query, ignoreCase = true)
                }
            }
            if (visibleItems.isEmpty() && query.isNotBlank()) {
                Text(
                    "No messages match \"$query\".",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                reverseLayout = true,
                contentPadding = PaddingValues(
                    bottom = innerPadding.calculateBottomPadding(),
                ),
            ) {
                items(visibleItems, key = { it.id }) { messageItem ->
                    MessageCard(messageItem, secondUser)
                }
                if (loadingOlder && searchQuery.isBlank()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BasicChatInput(
    modifier: Modifier = Modifier,
    chatId: String,
    currentUserId: String,
    currentLanguage: TranslationLanguage,
    onMessageSent: (MessageDto) -> Unit = {},
) {
    val context = LocalContext.current
    val translationManager = remember { TranslationManager.getInstance(context) }
    val chatRepository = remember { ChatRepository() }
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 15.dp, horizontal = 15.dp),
    ) {
        OutlinedTextField(
            shape = MaterialTheme.shapes.extraLarge,
            value = message,
            onValueChange = { message = it },
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(
                    if (currentLanguage == TranslationLanguage.ENGLISH) {
                        "Send a message"
                    } else {
                        "Message in ${currentLanguage.label}"
                    }
                )
            },
        )

        FilledIconButton(
            onClick = {
                val text = message.trim()
                if (text.isEmpty()) return@FilledIconButton

                sending = true
                val sentLanguage = currentLanguage
                scope.launch {
                    try {
                        val dto = chatRepository.sendMessage(
                            chatId = chatId,
                            senderId = currentUserId,
                            body = text,
                        )
                        message = ""
                        sending = false
                        onMessageSent(dto)

                        // Compute the English pivot after delivery; never block
                        // the send button on the model.
                        if (sentLanguage != TranslationLanguage.ENGLISH) {
                            scope.launch {
                                val english = translationManager
                                    .translate(text, sentLanguage, TranslationLanguage.ENGLISH)
                                    .getOrNull()
                                if (!english.isNullOrBlank()) {
                                    runCatching {
                                        chatRepository.updateEngBody(dto.id, english)
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Toast.makeText(context, "Failed to send message", Toast.LENGTH_SHORT)
                            .show()
                    } finally {
                        sending = false
                    }
                }
            },
            modifier = Modifier
                .padding(start = 10.dp)
                .size(50.dp),
            shape = MaterialTheme.shapes.extraLarge,
            enabled = !sending,
        ) {
            if (sending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "send",
                    modifier = modifier,
                )
            }
        }
    }
}
