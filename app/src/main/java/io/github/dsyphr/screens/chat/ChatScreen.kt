package io.github.dsyphr.screens.chat

import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.dataClasses.User
import io.github.dsyphr.screens.chat.components.MessageCard
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.ui.chat.ChatEvent
import io.github.dsyphr.ui.chat.ChatUiState
import io.github.dsyphr.ui.chat.ChatViewModel
import io.github.dsyphr.ui.components.Avatar
import io.github.dsyphr.ui.components.DsyphrDialog
import io.github.dsyphr.ui.components.DsyphrTextField
import io.github.dsyphr.ui.components.EmptyState
import io.github.dsyphr.ui.components.LoadingState
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrShapes
import io.github.dsyphr.ui.theme.DsyphrSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(modifier: Modifier = Modifier, secondUser: User, currentUserId: String, onBack: () -> Unit = {}) {
    if (currentUserId.isBlank()) {
        Text("Not signed in", modifier = modifier.padding(16.dp))
        return
    }

    // Back with the keyboard open should dismiss the keyboard, not pop the
    // chat and leave an empty IME-sized window on some OEM skins.
    val rootView = LocalView.current
    BackHandler(enabled = WindowInsets.isImeVisible) {
        rootView.context.getSystemService(InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(rootView.windowToken, 0)
    }

    val context = LocalContext.current
    val app = context.applicationContext as DsyphrApplication
    val factory = remember(currentUserId, secondUser.uid) {
        ChatViewModel.factory(app.container, currentUserId, secondUser)
    }
    val chatViewModel: ChatViewModel = viewModel(
        key = "chat:$currentUserId:${secondUser.uid}",
        factory = factory,
    )
    val state by chatViewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    var animateMessages by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("Spam") }
    var reportDetails by remember { mutableStateOf("") }

    LaunchedEffect(state.isLoading) {
        if (!state.isLoading) {
            delay(350)
            animateMessages = true
        } else {
            animateMessages = false
        }
    }

    LaunchedEffect(chatViewModel) {
        chatViewModel.events.collect { event ->
            when (event) {
                is ChatEvent.Error ->
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()

                ChatEvent.UserBlocked -> {
                    Toast.makeText(context, "User blocked", Toast.LENGTH_SHORT).show()
                    onBack()
                }

                ChatEvent.UserReported -> {
                    showReportDialog = false
                    Toast.makeText(context, "Report submitted", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    // The reverse list's last visible index is the top (oldest) edge.
    LaunchedEffect(listState, state.visibleMessages.size, state.hasMore, state.searchOpen) {
        if (state.searchOpen) return@LaunchedEffect
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (state.hasMore && lastVisible >= state.visibleMessages.size - 3) {
                    chatViewModel.loadOlder()
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(secondUser.username, size = 38.dp)
                        Column(modifier = Modifier.padding(start = 10.dp)) {
                            Text(
                                text = secondUser.username,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (state.currentLanguage == TranslationLanguage.ENGLISH) {
                                    "English conversation"
                                } else {
                                    "Translated to ${state.currentLanguage.label}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
                            chatViewModel.onSearchOpenChange(!state.searchOpen)
                        },
                    ) {
                        Icon(
                            imageVector = if (state.searchOpen) {
                                Icons.Filled.Close
                            } else {
                                Icons.Filled.Search
                            },
                            contentDescription = if (state.searchOpen) {
                                "Close message search"
                            } else {
                                "Search messages"
                            },
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showOverflow,
                            onDismissRequest = { showOverflow = false },
                            shape = DsyphrShapes.medium,
                            containerColor = DsyphrColors.SurfaceRaised,
                            tonalElevation = 0.dp,
                            shadowElevation = 10.dp,
                            border = BorderStroke(1.dp, DsyphrColors.Border),
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Report",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Flag,
                                        contentDescription = null,
                                        tint = DsyphrColors.Primary,
                                    )
                                },
                                colors = MenuDefaults.itemColors(
                                    textColor = DsyphrColors.TextPrimary,
                                ),
                                onClick = {
                                    showOverflow = false
                                    showReportDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Block",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.Block,
                                        contentDescription = null,
                                        tint = DsyphrColors.Danger,
                                    )
                                },
                                colors = MenuDefaults.itemColors(
                                    textColor = DsyphrColors.TextPrimary,
                                ),
                                onClick = {
                                    showOverflow = false
                                    showBlockDialog = true
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            ChatInputBar(
                state = state,
                onDraftChange = chatViewModel::onDraftChange,
                onSend = chatViewModel::sendMessage,
            )
        },
        modifier = modifier.imePadding(),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            AnimatedVisibility(
                visible = state.searchOpen,
                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                exit = fadeOut(tween(160)) + shrinkVertically(tween(220)),
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = chatViewModel::onSearchQueryChange,
                    placeholder = { Text("Search messages") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { chatViewModel.onSearchQueryChange("") }) {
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

            TranslationProgress(state)

            if (state.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (state.isLoading && state.messages.isEmpty()) {
                LoadingState("Loading conversation…", Modifier.weight(1f))
            } else if (state.visibleMessages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyState(
                        title = if (state.searchQuery.isBlank()) {
                            "No messages yet"
                        } else {
                            "No matches"
                        },
                        message = if (state.searchQuery.isBlank()) {
                            "Say hello to ${secondUser.username}. Messages are translated on this device."
                        } else {
                            "Try a different word or phrase."
                        },
                        icon = Icons.Outlined.ChatBubbleOutline,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    reverseLayout = true,
                    contentPadding = PaddingValues(
                        bottom = innerPadding.calculateBottomPadding(),
                    ),
                ) {
                    items(state.visibleMessages, key = { it.id }) { messageItem ->
                        MessageCard(
                            messageItem = messageItem,
                            secondUser = secondUser,
                            modifier = Modifier.then(
                                if (animateMessages) Modifier.animateItem() else Modifier,
                            ),
                        )
                    }
                    if (state.isLoadingOlder && !state.searchOpen) {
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
    if (showBlockDialog) {
        DsyphrDialog(
            onDismissRequest = { showBlockDialog = false },
            title = "Block ${secondUser.username}?",
            confirmButton = {
                TextButton(
                    onClick = {
                        showBlockDialog = false
                        chatViewModel.blockUser()
                    },
                ) {
                    Text("Block", color = DsyphrColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) { Text("Cancel") }
            },
            icon = Icons.Filled.Block,
            iconTint = DsyphrColors.Danger,
        ) {
            Text(
                "You will not see their messages or be able to message them. You can unblock them in Settings.",
                color = DsyphrColors.TextSecondary,
            )
        }
    }

    if (showReportDialog) {
        val reasons = listOf("Spam", "Harassment", "Scam", "Other")
        DsyphrDialog(
            onDismissRequest = { showReportDialog = false },
            title = "Report ${secondUser.username}",
            confirmButton = {
                TextButton(
                    onClick = {
                        chatViewModel.reportUser(reportReason, reportDetails)
                        reportDetails = ""
                    },
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            },
            icon = Icons.Filled.Flag,
            iconTint = DsyphrColors.Primary,
        ) {
            Text(
                "Why are you reporting this person?",
                color = DsyphrColors.TextSecondary,
            )
            Spacer(Modifier.height(DsyphrSpacing.sm))
            Column(Modifier.selectableGroup()) {
                reasons.forEach { reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = reportReason == reason,
                                role = Role.RadioButton,
                                onClick = { reportReason = reason },
                            )
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = reportReason == reason,
                            onClick = null,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = DsyphrColors.Primary,
                                unselectedColor = DsyphrColors.ControlOutline,
                            ),
                        )
                        Spacer(Modifier.width(DsyphrSpacing.sm))
                        Text(reason)
                    }
                }
            }
            Spacer(Modifier.height(DsyphrSpacing.sm))
            DsyphrTextField(
                value = reportDetails,
                onValueChange = { reportDetails = it },
                label = "Details (optional)",
                singleLine = false,
            )
        }
    }
}

@Composable
private fun TranslationProgress(state: ChatUiState) {
    val download = state.download
    when {
        download != null -> {
            Text(
                "Preparing translation model… " +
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
            Text(
                "Loading translation engine…",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        state.batchActive -> {
            LinearProgressIndicator(
                progress = { state.batchFraction },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ChatInputBar(state: ChatUiState, onDraftChange: (String) -> Unit, onSend: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 15.dp, horizontal = 15.dp),
    ) {
        OutlinedTextField(
            shape = MaterialTheme.shapes.large,
            value = state.draft,
            onValueChange = onDraftChange,
            modifier = Modifier.weight(1f),
            enabled = !state.sending,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            placeholder = {
                Text(
                    if (state.currentLanguage == TranslationLanguage.ENGLISH) {
                        "Send a message"
                    } else {
                        "Message in ${state.currentLanguage.label}"
                    },
                )
            },
        )

        FilledIconButton(
            onClick = onSend,
            modifier = Modifier
                .padding(start = 10.dp)
                .size(50.dp),
            shape = MaterialTheme.shapes.extraLarge,
            enabled = !state.sending && state.draft.isNotBlank(),
        ) {
            if (state.sending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "send",
                )
            }
        }
    }
}
