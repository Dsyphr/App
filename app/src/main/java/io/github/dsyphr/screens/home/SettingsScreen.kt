package io.github.dsyphr.screens.home

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.dsyphr.BuildConfig
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.components.DsyphrLinks
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.TranslationStats
import io.github.dsyphr.ui.components.Avatar
import io.github.dsyphr.ui.components.Chevron
import io.github.dsyphr.ui.components.DsyphrBottomSheet
import io.github.dsyphr.ui.components.DsyphrDialog
import io.github.dsyphr.ui.components.DsyphrTextField
import io.github.dsyphr.ui.components.DsyphrTopBar
import io.github.dsyphr.ui.components.EmptyState
import io.github.dsyphr.ui.components.ErrorBanner
import io.github.dsyphr.ui.components.ListRow
import io.github.dsyphr.ui.components.LoadingState
import io.github.dsyphr.ui.components.SectionHeader
import io.github.dsyphr.ui.components.SurfaceCard
import io.github.dsyphr.ui.settings.SettingsEvent
import io.github.dsyphr.ui.settings.SettingsViewModel
import io.github.dsyphr.ui.theme.DarkDsyphrPalette
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrShapes
import io.github.dsyphr.ui.theme.DsyphrSpacing
import io.github.dsyphr.ui.theme.LightDsyphrPalette
import io.github.dsyphr.ui.theme.ThemeMode
import io.github.dsyphr.ui.theme.ThemePreferences
import kotlinx.coroutines.flow.StateFlow

@Composable
fun SettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as DsyphrApplication
    val factory = remember { SettingsViewModel.factory(app.container) }
    val viewModel: SettingsViewModel = viewModel(key = "settings", factory = factory)
    val state by viewModel.uiState.collectAsState()
    val updateManager = app.container.updateManager
    val wifiOnly by updateManager.wifiOnly.collectAsState()

    val themeMode by ThemePreferences.mode.collectAsState()
    var showAppearanceDialog by remember { mutableStateOf(false) }
    var showUsernameDialog by remember { mutableStateOf(false) }
    var usernameDraft by remember { mutableStateOf("") }
    var showLanguageSheet by remember { mutableStateOf(false) }
    var showBlockedSheet by remember { mutableStateOf(false) }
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
                            title = "Appearance",
                            subtitle = themeMode.label,
                            onClick = { showAppearanceDialog = true },
                            trailing = { Chevron() },
                        )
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
                item { SectionHeader("Updates") }
                item {
                    SettingsCard {
                        ListRow(
                            title = "Check for updates",
                            subtitle = "Dsyphr ${BuildConfig.VERSION_NAME}",
                            onClick = updateManager::checkNow,
                            trailing = { Chevron() },
                        )
                        ListRow(
                            title = "Wi-Fi only",
                            subtitle = if (wifiOnly) {
                                "Check and download updates on Wi-Fi"
                            } else {
                                "Mobile data is allowed for updates"
                            },
                            onClick = { updateManager.setWifiOnly(!wifiOnly) },
                            trailing = {
                                Switch(
                                    checked = wifiOnly,
                                    onCheckedChange = null,
                                )
                            },
                        )
                    }
                }
                item { SectionHeader("Diagnostics (beta)") }
                item { DebugDiagnostics(app.container.translations.stats) }
                item { SectionHeader("Privacy & safety") }
                item {
                    SettingsCard {
                        ListRow(
                            title = "Blocked users",
                            subtitle = if (state.blockedUsers.isEmpty()) {
                                "Manage the people you have blocked"
                            } else {
                                "${state.blockedUsers.size} blocked"
                            },
                            onClick = {
                                showBlockedSheet = true
                                viewModel.loadBlockedUsers()
                            },
                            trailing = { Chevron() },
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
                        ListRow("Licences and credits", "Open-source notices and AI4Bharat", onClick = {
                            DsyphrLinks.open(context, DsyphrLinks.LICENSES)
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

    if (showBlockedSheet) {
        DsyphrBottomSheet(onDismissRequest = { showBlockedSheet = false }) {
            Text(
                "Blocked users",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = DsyphrSpacing.xxl),
            )
            Text(
                "Blocked people cannot message you or appear in your conversations.",
                style = MaterialTheme.typography.bodySmall,
                color = DsyphrColors.TextSecondary,
                modifier = Modifier.padding(
                    start = DsyphrSpacing.xxl,
                    end = DsyphrSpacing.xxl,
                    top = 4.dp,
                    bottom = DsyphrSpacing.md,
                ),
            )
            when {
                state.blockedLoading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DsyphrSpacing.xl),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = DsyphrColors.Primary,
                        strokeWidth = 2.dp,
                    )
                }

                state.blockedUsers.isEmpty() -> EmptyState(
                    title = "No blocked users",
                    message = "People you block will appear here so you can unblock them.",
                    modifier = Modifier.padding(horizontal = DsyphrSpacing.xxl),
                )

                else -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DsyphrSpacing.xl),
                ) {
                    state.blockedUsers.forEach { blocked ->
                        ListRow(
                            title = blocked.username,
                            subtitle = "Blocked",
                            trailing = {
                                TextButton(onClick = { viewModel.unblock(blocked.id) }) {
                                    Text("Unblock")
                                }
                            },
                        )
                    }
                }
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
    if (showAppearanceDialog) {
        DsyphrBottomSheet(onDismissRequest = { showAppearanceDialog = false }) {
            Text(
                "Appearance",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = DsyphrSpacing.xxl),
            )
            Text(
                "Match your phone or choose the canvas you prefer.",
                style = MaterialTheme.typography.bodySmall,
                color = DsyphrColors.TextSecondary,
                modifier = Modifier.padding(
                    start = DsyphrSpacing.xxl,
                    end = DsyphrSpacing.xxl,
                    top = 4.dp,
                    bottom = DsyphrSpacing.lg,
                ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
                    .padding(horizontal = DsyphrSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(DsyphrSpacing.sm),
            ) {
                ThemeMode.entries.forEach { mode ->
                    AppearanceOption(
                        mode = mode,
                        selected = mode == themeMode,
                        onSelect = {
                            ThemePreferences.set(context, mode)
                            showAppearanceDialog = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppearanceOption(mode: ThemeMode, selected: Boolean, onSelect: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val description = when (mode) {
        ThemeMode.SYSTEM -> "Follow your phone's theme"
        ThemeMode.LIGHT -> "Bright surfaces, dark text"
        ThemeMode.DARK -> "Quiet Signal's dark canvas"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) {
                    DsyphrColors.Primary.copy(alpha = 0.10f)
                } else {
                    DsyphrColors.Surface
                },
            )
            .border(
                1.dp,
                if (selected) DsyphrColors.Primary else DsyphrColors.Border,
                shape,
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .padding(DsyphrSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThemeSwatch(mode)
        Spacer(Modifier.width(DsyphrSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                mode.label,
                style = MaterialTheme.typography.titleSmall,
                color = DsyphrColors.TextPrimary,
            )
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = DsyphrColors.TextSecondary,
            )
        }
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = "Selected",
                tint = DsyphrColors.Primary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun ThemeSwatch(mode: ThemeMode) {
    val shape = RoundedCornerShape(10.dp)
    val border = Modifier
        .size(42.dp)
        .clip(shape)
        .border(1.dp, DsyphrColors.Border, shape)

    when (mode) {
        ThemeMode.SYSTEM -> Row(modifier = border) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(LightDsyphrPalette.canvas),
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(DarkDsyphrPalette.canvas),
            )
        }

        ThemeMode.LIGHT -> Box(
            modifier = border.background(LightDsyphrPalette.canvas),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(LightDsyphrPalette.primary),
            )
        }

        ThemeMode.DARK -> Box(
            modifier = border.background(DarkDsyphrPalette.canvas),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(DarkDsyphrPalette.primary),
            )
        }
    }
}

@Composable
private fun AccountCard(username: String, email: String) {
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
private fun DebugDiagnostics(statsFlow: StateFlow<TranslationStats>?) {
    if (statsFlow == null) return
    val stats by statsFlow.collectAsState()
    val idle = stats.count == 0L
    SettingsCard {
        DiagnosticRow("Last translation", if (idle) "—" else "${stats.lastMs} ms")
        DiagnosticRow("Average", if (idle) "—" else "${stats.averageMs} ms (${stats.count})")
        DiagnosticRow(
            "Last log-prob",
            if (idle) "—" else "%.2f".format(stats.lastConfidence),
        )
        DiagnosticRow(
            "Last margin",
            if (idle) "—" else "%.2f".format(stats.lastMargin),
        )
        DiagnosticRow("JVM heap", if (idle) "—" else "${stats.heapUsedMb} MB")
        DiagnosticRow("Native heap", if (idle) "—" else "${stats.nativeHeapMb} MB")
        DiagnosticRow("Available RAM", if (idle) "—" else "${stats.availableMb} MB")
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DsyphrSpacing.lg, vertical = DsyphrSpacing.sm),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = DsyphrColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = DsyphrColors.TextPrimary, style = MaterialTheme.typography.bodyMedium)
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
