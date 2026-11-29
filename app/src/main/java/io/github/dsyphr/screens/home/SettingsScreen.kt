package io.github.dsyphr.screens.home

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.dsyphr.BuildConfig
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.components.DsyphrLinks
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.ui.components.*
import io.github.dsyphr.ui.settings.SettingsEvent
import io.github.dsyphr.ui.settings.SettingsViewModel
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrShapes
import io.github.dsyphr.ui.theme.DsyphrSpacing

@Composable
fun SettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as DsyphrApplication
    val factory = remember { SettingsViewModel.factory(app.container) }
    val viewModel: SettingsViewModel = viewModel(key = "settings", factory = factory)
    val state by viewModel.uiState.collectAsState()

    var showUsernameDialog by remember { mutableStateOf(false) }
    var usernameDraft by remember { mutableStateOf("") }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var languageQuery by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteText by remember { mutableStateOf("") }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.LoggedOut, SettingsEvent.Deleted -> navController.navigate("login") {
                    popUpTo(0) { inclusive = true }
                }
                SettingsEvent.UsernameUpdated -> {
                    showUsernameDialog = false
                    Toast.makeText(context, "Username updated", Toast.LENGTH_SHORT).show()
                }
                SettingsEvent.LanguageUpdated -> {
                    showLanguageSheet = false
                    Toast.makeText(context, "Chat language updated", Toast.LENGTH_SHORT).show()
                }
                is SettingsEvent.Error -> Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = { DsyphrTopBar(title = "Settings", onBack = { navController.popBackStack() }) },
        containerColor = DsyphrColors.Canvas,
    ) { padding ->
        if (state.isLoading) {
            LoadingState("Loading your account…", Modifier.padding(padding))
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(bottom = DsyphrSpacing.xxl),
            ) {
                item {
                    AccountCard(
                        username = state.username,
                        email = state.email,
                    )
                }
                item { SectionHeader("Preferences") }
                item {
                    SettingsCard {
                        ListRow(
                            title = "Username",
                            subtitle = "Change how people find you",
                            onClick = {
                                usernameDraft = state.username
                                showUsernameDialog = true
                            },
                            trailing = { Chevron() },
                        )
                        ListRow(
                            title = "Chat language",
                            subtitle = "${state.language.nativeLabel} (${state.language.label})",
                            onClick = { showLanguageSheet = true },
                            trailing = { Chevron() },
                        )
                        ListRow(
                            title = "Sign out",
                            subtitle = "You can sign back in anytime",
                            onClick = viewModel::logout,
                            trailing = {
                                Icon(Icons.AutoMirrored.Filled.Logout, null, tint = DsyphrColors.TextMuted)
                            },
                        )
                    }
                }
                item { SectionHeader("Legal") }
                item {
                    SettingsCard {
                        ListRow("Privacy policy", "How Dsyphr handles your data", onClick = {
                            DsyphrLinks.open(context, DsyphrLinks.PRIVACY)
                        }, trailing = { Chevron() })
                        ListRow("Terms of service", "The rules for using Dsyphr", onClick = {
                            DsyphrLinks.open(context, DsyphrLinks.TERMS)
                        }, trailing = { Chevron() })
                        ListRow("Support", "Help, reports and data requests", onClick = {
                            DsyphrLinks.open(context, DsyphrLinks.SUPPORT)
                        }, trailing = { Chevron() })
                    }
                }
                item { SectionHeader("Danger zone") }
                item {
                    SettingsCard {
                        ListRow(
                            title = "Delete account",
                            subtitle = "Permanently delete your profile and data",
                            onClick = {
                                deleteText = ""
                                showDeleteDialog = true
                            },
                            trailing = {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    null,
                                    tint = DsyphrColors.Danger,
                                )
                            },
                        )
                    }
                }
                item {
                    Text(
                        "Dsyphr ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelSmall,
                        color = DsyphrColors.TextMuted,
                        modifier = Modifier.padding(
                            horizontal = DsyphrSpacing.xxl,
                            vertical = DsyphrSpacing.xl,
                        ),
                    )
                }
            }
        }
    }

    if (showLanguageSheet) {
        DsyphrBottomSheet(
            onDismissRequest = { if (!state.savingLanguage) showLanguageSheet = false },
        ) {
            Text(
                "Chat language",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = DsyphrSpacing.xxl),
            )
            Text(
                "Incoming messages are translated into this language.",
                style = MaterialTheme.typography.bodySmall,
                color = DsyphrColors.TextSecondary,
                modifier = Modifier.padding(
                    start = DsyphrSpacing.xxl,
                    end = DsyphrSpacing.xxl,
                    top = 4.dp,
                    bottom = DsyphrSpacing.md,
                ),
            )
            DsyphrTextField(
                value = languageQuery,
                onValueChange = { languageQuery = it },
                label = "Search languages",
                modifier = Modifier.padding(horizontal = DsyphrSpacing.xxl),
            )
            val languages = TranslationLanguage.entries
                .filter {
                    languageQuery.isBlank() ||
                        it.label.contains(languageQuery, true) ||
                        it.nativeLabel.contains(languageQuery, true)
                }
                .sortedBy { it.label }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .padding(top = DsyphrSpacing.sm),
            ) {
                items(languages, key = { it.flores }) { candidate ->
                    ListRow(
                        title = candidate.nativeLabel,
                        subtitle = candidate.label,
                        onClick = { viewModel.updateLanguage(candidate) },
                        selected = candidate == state.language,
                        trailing = {
                            if (candidate == state.language) {
                                Icon(Icons.Filled.Check, null, tint = DsyphrColors.Primary)
                            }
                        },
                    )
                }
            }
            AnimatedVisibility(visible = state.languageError != null) {
                state.languageError?.let { ErrorBanner(it, Modifier.padding(horizontal = DsyphrSpacing.xxl)) }
            }
        }
    }

    if (showUsernameDialog) {
        DsyphrDialog(
            onDismissRequest = { if (!state.savingUsername) showUsernameDialog = false },
            title = "Change username",
            confirmButton = {
                TextButton(
                    onClick = { viewModel.updateUsername(usernameDraft) },
                    enabled = usernameDraft.trim().isNotEmpty() && !state.savingUsername,
                ) { Text(if (state.savingUsername) "Saving…" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showUsernameDialog = false }, enabled = !state.savingUsername) {
                    Text("Cancel")
                }
            },
        ) {
            Text("Other people find you by this username.", color = DsyphrColors.TextSecondary)
            DsyphrTextField(
                value = usernameDraft,
                onValueChange = { usernameDraft = it },
                label = "Username",
                enabled = !state.savingUsername,
                isError = state.usernameError != null,
                modifier = Modifier.padding(top = DsyphrSpacing.md),
            )
            AnimatedVisibility(visible = state.usernameError != null) {
                state.usernameError?.let { ErrorBanner(it, Modifier.padding(top = DsyphrSpacing.sm)) }
            }
        }
    }

    if (showDeleteDialog) {
        DsyphrDialog(
            onDismissRequest = { if (!state.deleting) showDeleteDialog = false },
            title = "Delete account?",
            confirmButton = {
                TextButton(
                    onClick = { viewModel.deleteAccount() },
                    enabled = deleteText == "DELETE" && !state.deleting,
                ) {
                    Text(
                        if (state.deleting) "Deleting…" else "Delete account",
                        color = DsyphrColors.Danger,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }, enabled = !state.deleting) {
                    Text("Cancel")
                }
            },
        ) {
            Text(
                "This permanently deletes your profile, contacts, chats and messages. It cannot be undone.",
                color = DsyphrColors.TextSecondary,
            )
            DsyphrTextField(
                value = deleteText,
                onValueChange = { deleteText = it },
                label = "Type DELETE to confirm",
                enabled = !state.deleting,
                modifier = Modifier.padding(top = DsyphrSpacing.md),
            )
            AnimatedVisibility(visible = state.deleteError != null) {
                state.deleteError?.let { ErrorBanner(it, Modifier.padding(top = DsyphrSpacing.sm)) }
            }
        }
    }
}

@Composable
private fun AccountCard(
    username: String,
    email: String,
) {
    SurfaceCard(
        modifier = Modifier
            .padding(horizontal = DsyphrSpacing.xl, vertical = DsyphrSpacing.md)
            .fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DsyphrSpacing.md),
        ) {
            Avatar(username.ifBlank { "?" }, size = 58.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    username,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    email,
                    style = MaterialTheme.typography.bodySmall,
                    color = DsyphrColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    SurfaceCard(
        modifier = Modifier
            .padding(horizontal = DsyphrSpacing.xl, vertical = DsyphrSpacing.xs)
            .fillMaxWidth(),
    ) {
        Column(content = content)
    }
}
