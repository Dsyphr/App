@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.dsyphr.screens.home

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.model.ChatMessage
import io.github.dsyphr.data.model.ContactSummaryDto
import io.github.dsyphr.data.model.toEpochMillis
import io.github.dsyphr.TranslationManager
import io.github.dsyphr.data.repo.ContactsRepository
import io.github.dsyphr.data.repo.ProfileRepository
import io.github.dsyphr.enums.ReadStatus
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.ModelDownloadState
import io.github.dsyphr.screens.home.components.ChatSearchBar
import io.github.dsyphr.screens.home.components.ContactListItem
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.launch

data class ContactWithLastMessage(
    val username: String,
    val contactId: String,
    val lastMessage: ChatMessage?,
)

private fun ContactSummaryDto.toChatMessage(): ChatMessage? {
    val body = lastBody ?: return null
    return ChatMessage(
        body = body,
        senderId = lastSenderId.orEmpty(),
        createdAt = lastCreatedAt?.toEpochMillis() ?: 0L,
        engBody = lastEngBody,
        readAt = lastReadAt,
    )
}

@Composable
fun HomeScreen(
    onContactClick: (String, String) -> Unit = { _, _ -> },
    navController: NavController,
    uid: String?,
) {
    val userId = uid ?: SupabaseProvider.currentUserId().orEmpty()
    val contactsWithMessages = remember { mutableStateListOf<ContactWithLastMessage>() }
    val translatedPreviews = remember { mutableStateMapOf<String, String>() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember { ContactsRepository() }
    val profiles = remember { ProfileRepository() }
    val translationManager = remember { TranslationManager.getInstance(context) }
    val supabase = remember { SupabaseProvider.supabase }
    val channelName = remember(userId) { "home:$userId:${java.util.UUID.randomUUID()}" }
    var currentLanguage by remember { mutableStateOf(TranslationLanguage.HINDI) }
    var searchQuery by remember { mutableStateOf("") }
    val batchProgress by translationManager.batchProgressFlow().collectAsState()
    val modelState by translationManager.modelState().collectAsState()
    val activeDownload = modelState.values
        .filterIsInstance<ModelDownloadState.Downloading>()
        .maxByOrNull { it.totalBytes }
    val modelLoading = modelState.values.any { it is ModelDownloadState.Loading }

    suspend fun refresh() {
        val rows = repository.getContacts()
        contactsWithMessages.clear()
        contactsWithMessages.addAll(
            rows.map {
                ContactWithLastMessage(
                    username = it.username,
                    contactId = it.contactId,
                    lastMessage = it.toChatMessage(),
                )
            }
        )
    }

    LaunchedEffect(userId) {
        currentLanguage = runCatching { profiles.currentProfile()?.language }
            .getOrNull()
            ?.let(TranslationLanguage::fromFlores)
            ?: TranslationLanguage.HINDI
        runCatching { refresh() }
    }

    // Translate each contact's latest English pivot into the reader's language.
    // The list renders originals immediately and updates when the batch ends.
    LaunchedEffect(contactsWithMessages.toList(), currentLanguage, userId) {
        val snapshot = contactsWithMessages.toList()
        translatedPreviews.clear()
        if (currentLanguage == TranslationLanguage.ENGLISH) {
            snapshot.forEach { item ->
                val last = item.lastMessage ?: return@forEach
                if (last.senderId != userId) {
                    translatedPreviews[item.contactId] = last.engBody ?: last.body
                }
            }
            return@LaunchedEffect
        }

        val pending = snapshot.mapNotNull { item ->
            val last = item.lastMessage ?: return@mapNotNull null
            if (last.senderId == userId) return@mapNotNull null
            val pivot = last.engBody?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Triple(item.contactId, last, pivot)
        }
        if (pending.isEmpty()) return@LaunchedEffect

        val results = translationManager.translateBatch(
            texts = pending.map { it.third },
            from = TranslationLanguage.ENGLISH,
            to = currentLanguage,
        )
        results.forEachIndexed { index, result ->
            result.onSuccess { translated ->
                translatedPreviews[pending[index].first] = translated
            }
        }
    }

    // A new message anywhere the user can see should refresh the summaries.
    DisposableEffect(userId) {
        if (userId.isBlank()) {
            onDispose {}
        } else {
            val channel = supabase.channel(channelName)
            val changes = channel.postgresChangeFlow<PostgresAction>("public") {
                table = "messages"
            }
            val job = scope.launch {
                runCatching {
                    channel.subscribe(blockUntilSubscribed = true)
                    changes.collect { runCatching { refresh() } }
                }
            }
            onDispose {
                job.cancel()
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    runCatching { channel.unsubscribe() }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                TopAppBar(
                    title = {
                        Text(
                            "Dsyphr",
                            style = TextStyle(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color(0xFFF45DFF), Color(0xFF7907FF)),
                                )
                            ),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(),
                    actions = {
                        IconButton(onClick = { navController.navigate("settings") }) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Settings",
                            )
                        }
                    },
                )
                ChatSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                )
                if (activeDownload != null) {
                    Text(
                        "Preparing translation… " +
                            "${activeDownload.downloadedBytes / (1024 * 1024)} / " +
                            "${activeDownload.totalBytes / (1024 * 1024)} MB",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                    LinearProgressIndicator(
                        progress = {
                            (activeDownload.downloadedBytes.toFloat() /
                                activeDownload.totalBytes.coerceAtLeast(1))
                                .coerceIn(0f, 1f)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else if (modelLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else if (batchProgress.active) {
                    LinearProgressIndicator(
                        progress = { batchProgress.fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                containerColor = MaterialTheme.colorScheme.primary,
                onClick = { navController.navigate("addContact") },
            ) {
                Icon(Icons.Filled.Create, contentDescription = "Create a chat")
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            val query = searchQuery.trim()
            val visibleContacts = if (query.isBlank()) {
                contactsWithMessages
            } else {
                contactsWithMessages.filter { item ->
                    item.username.contains(query, ignoreCase = true) ||
                        item.lastMessage?.body?.contains(query, ignoreCase = true) == true ||
                        translatedPreviews[item.contactId]
                            ?.contains(query, ignoreCase = true) == true
                }
            }
            LazyColumn {
                if (visibleContacts.isEmpty()) {
                    item {
                        Text(
                            if (query.isBlank()) {
                                "No contacts yet."
                            } else {
                                "No contacts match \"$query\"."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                items(visibleContacts.size) { contact ->
                    val item = visibleContacts[contact]
                    val readStatus = when {
                        item.lastMessage == null -> ReadStatus.RECEIVED_READ
                        item.lastMessage.senderId == userId ->
                            if (item.lastMessage.readAt != null) ReadStatus.READ else ReadStatus.SENT
                        else -> ReadStatus.RECEIVED_READ
                    }
                    ContactListItem(
                        modifier = Modifier.combinedClickable {
                            onContactClick(item.username, item.contactId)
                        },
                        name = item.username,
                        last = item.lastMessage?.let { message ->
                            translatedPreviews[item.contactId]?.let { preview ->
                                message.copy(body = preview)
                            } ?: message
                        },
                        readStatus = readStatus,
                    )
                }
            }
        }
    }
}
