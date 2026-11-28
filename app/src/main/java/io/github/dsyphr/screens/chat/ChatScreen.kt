package io.github.dsyphr.screens.chat

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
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
import io.github.dsyphr.translation.android.ModelDownloadState
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeOldRecord
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.launch

enum class AppLanguage {
    HINDI, BENGALI, ENGLISH
}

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
    var currentUsername by remember { mutableStateOf("You") }
    var displayLanguage by remember { mutableStateOf<AppLanguage?>(null) }
    var currentLanguage by remember { mutableStateOf(AppLanguage.HINDI) }
    var showLanguageMenu by remember { mutableStateOf(false) }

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

    // Load the profile/initial messages, then subscribe to new/updated rows.
    LaunchedEffect(chatId) {
        currentUsername = runCatching { profileRepository.currentProfile()?.username }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "You"

        runCatching {
            chatRepository.ensureChat(currentUserId, secondUser.uid)
            val initial = chatRepository.messages(chatId)
            rawItems.clear()
            rawItems.addAll(
                initial.map { it.toMessageItem(currentUserId, currentUsername, secondUser) }
                    .sortedByDescending { it.seconds ?: 0L }
            )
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
                        is PostgresAction.Insert ->
                            upsertRaw(
                                action.decodeRecord<MessageDto>()
                                    .toMessageItem(currentUserId, currentUsername, secondUser)
                            )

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
                    message = previous ?: if (currentLanguage == AppLanguage.ENGLISH) {
                        item.pivotMessage ?: item.originalMessage
                    } else {
                        item.originalMessage
                    }
                )
            }
        )
        displayLanguage = currentLanguage

        if (currentLanguage == AppLanguage.ENGLISH) return@LaunchedEffect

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
            from = AppLanguage.ENGLISH,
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
                    TextButton(
                        onClick = { showLanguageMenu = true },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                    ) {
                        Text(
                            text = when (currentLanguage) {
                                AppLanguage.HINDI -> "हिं"
                                AppLanguage.BENGALI -> "বাং"
                                AppLanguage.ENGLISH -> "En"
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    DropdownMenu(
                        expanded = showLanguageMenu,
                        onDismissRequest = { showLanguageMenu = false },
                    ) {
                        listOf(
                            Triple(AppLanguage.HINDI, "हिन्दी (Hindi)", "हिं"),
                            Triple(AppLanguage.ENGLISH, "English", "En"),
                            Triple(AppLanguage.BENGALI, "বাংলা (Bengali)", "বাং"),
                        ).forEach { (language, label, _) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    currentLanguage = language
                                    showLanguageMenu = false
                                },
                                leadingIcon = {
                                    if (currentLanguage == language) {
                                        Icon(Icons.Default.Check, contentDescription = null)
                                    }
                                },
                            )
                        }
                    }

                    IconButton(onClick = {}) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "options")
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
        Column(modifier = Modifier.fillMaxSize()) {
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

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                reverseLayout = true,
                contentPadding = innerPadding,
            ) {
                items(displayItems, key = { it.id }) { messageItem ->
                    MessageCard(messageItem, secondUser)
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
    currentLanguage: AppLanguage,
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
                    when (currentLanguage) {
                        AppLanguage.HINDI -> "संदेश लिखें..."
                        AppLanguage.BENGALI -> "বার্তা লিখুন..."
                        AppLanguage.ENGLISH -> "Send a message"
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
                        if (sentLanguage != AppLanguage.ENGLISH) {
                            scope.launch {
                                val english = when (sentLanguage) {
                                    AppLanguage.HINDI ->
                                        translationManager.translateHindiToEnglish(text)

                                    AppLanguage.BENGALI ->
                                        translationManager.translateBengaliToEnglish(text)

                                    AppLanguage.ENGLISH -> Result.success(text)
                                }.getOrNull()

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
