@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.dsyphr.screens.home

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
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
import io.github.dsyphr.data.repo.ContactsRepository
import io.github.dsyphr.enums.ReadStatus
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
    val scope = rememberCoroutineScope()
    val repository = remember { ContactsRepository() }
    val supabase = remember { SupabaseProvider.supabase }
    val channelName = remember(userId) { "home:$userId:${java.util.UUID.randomUUID()}" }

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
        runCatching { refresh() }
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
                ChatSearchBar()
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
            LazyColumn {
                items(contactsWithMessages.size) { contact ->
                    val item = contactsWithMessages[contact]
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
                        last = item.lastMessage,
                        readStatus = readStatus,
                    )
                }
            }
        }
    }
}
