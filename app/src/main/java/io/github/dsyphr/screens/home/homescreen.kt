@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.dsyphr.screens.home

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.enums.ReadStatus
import io.github.dsyphr.screens.home.components.ChatSearchBar
import io.github.dsyphr.screens.home.components.ContactListItem
import io.github.dsyphr.ui.components.EmptyState
import io.github.dsyphr.ui.components.SectionHeader
import io.github.dsyphr.ui.home.HomeEvent
import io.github.dsyphr.ui.home.HomeUiState
import io.github.dsyphr.ui.home.HomeViewModel
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.home.ContactWithLastMessage
import android.widget.Toast

@Composable
fun HomeScreen(
    onContactClick: (String, String) -> Unit = { _, _ -> },
    navController: NavController,
    uid: String?,
) {
    val userId = uid ?: SupabaseProvider.currentUserId().orEmpty()
    val context = LocalContext.current
    val app = context.applicationContext as DsyphrApplication
    val factory = remember(userId) {
        HomeViewModel.factory(app.container, userId)
    }
    val homeViewModel: HomeViewModel = viewModel(
        key = "home:$userId",
        factory = factory,
    )
    val state by homeViewModel.uiState.collectAsState()
    var animateItems by remember { mutableStateOf(false) }

    LaunchedEffect(state.isLoading, state.contacts.isNotEmpty()) {
        if (!state.isLoading && state.contacts.isNotEmpty()) {
            delay(350)
            animateItems = true
        } else if (state.contacts.isEmpty()) {
            animateItems = false
        }
    }

    LifecycleResumeEffect(homeViewModel) {
        homeViewModel.refresh()
        onPauseOrDispose { }
    }

    LaunchedEffect(homeViewModel) {
        homeViewModel.events.collect { event ->
            when (event) {
                is HomeEvent.Error ->
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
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
                                    colors = DsyphrColors.WordmarkGradient,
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
                    query = state.searchQuery,
                    onQueryChange = homeViewModel::onSearchQueryChange,
                )
                HomeProgress(state)
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                onClick = { navController.navigate("addContact") },
                icon = { Icon(Icons.Filled.Create, contentDescription = null) },
                text = { Text("New chat") },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            when {
                state.isLoading && state.contacts.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                state.error != null && state.contacts.isEmpty() -> {
                    Text(
                        state.error.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(24.dp),
                    )
                }

                else -> {
                    SectionHeader("Conversations")
                    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
                        if (state.visibleContacts.isEmpty()) {
                            item {
                                EmptyState(
                                    title = if (state.searchQuery.isBlank()) {
                                        "No conversations yet"
                                    } else {
                                        "No matches"
                                    },
                                    message = if (state.searchQuery.isBlank()) {
                                        "Start a chat with someone you know."
                                    } else {
                                        "Try a different name or message."
                                    },
                                )
                            }
                        }
                        items(state.visibleContacts, key = { it.contactId }) { item ->
                            ContactListItem(
                                modifier = Modifier
                                    .then(if (animateItems) Modifier.animateItem() else Modifier)
                                    .combinedClickable {
                                        onContactClick(item.username, item.contactId)
                                    },
                                name = item.username,
                                last = item.lastMessage,
                                readStatus = readStatusFor(item, userId),
                                unread = item.unread,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun readStatusFor(item: ContactWithLastMessage, userId: String): ReadStatus =
    when {
        item.lastMessage == null -> ReadStatus.RECEIVED_READ
        item.lastMessage.senderId == userId ->
            if (item.lastMessage.readAt != null) ReadStatus.READ else ReadStatus.SENT
        else -> ReadStatus.RECEIVED_READ
    }

@Composable
private fun HomeProgress(state: HomeUiState) {
    val download = state.download
    when {
        download != null -> {
            Text(
                "Preparing translation… " +
                    "${download.downloaded / (1024 * 1024)} / " +
                    "${download.total / (1024 * 1024)} MB",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            LinearProgressIndicator(
                progress = {
                    (download.downloaded.toFloat() / download.total.coerceAtLeast(1))
                        .coerceIn(0f, 1f)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        state.modelLoading -> {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        state.batchActive -> {
            LinearProgressIndicator(
                progress = { state.batchFraction },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
