package io.github.dsyphr.screens.home

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.dsyphr.BuildConfig
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.components.DsyphrLinks
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.ui.settings.SettingsEvent
import io.github.dsyphr.ui.settings.SettingsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavController) {
    val context = LocalContext.current
    val app = context.applicationContext as DsyphrApplication
    val factory = remember { SettingsViewModel.factory(app.container) }
    val viewModel: SettingsViewModel = viewModel(key = "settings", factory = factory)
    val state by viewModel.uiState.collectAsState()

    var showUsernameDialog by remember { mutableStateOf(false) }
    var usernameDraft by remember { mutableStateOf("") }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteText by remember { mutableStateOf("") }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.LoggedOut, SettingsEvent.Deleted -> {
                    navController.navigate("login") {
                        popUpTo(0) { inclusive = true }
                    }
                }

                SettingsEvent.UsernameUpdated -> {
                    showUsernameDialog = false
                    Toast.makeText(context, "Username updated", Toast.LENGTH_SHORT).show()
                }

                SettingsEvent.LanguageUpdated -> {
                    showLanguageDialog = false
                    Toast.makeText(context, "Chat language updated", Toast.LENGTH_SHORT).show()
                }

                is SettingsEvent.Error ->
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                TopAppBar(
                    title = {
                        Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    },
                    colors = TopAppBarDefaults.topAppBarColors(),
                )
            }
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState()),
        ) {
            if (state.isLoading) {
                CircularProgressIndicator()
            } else {
                ListItem(
                    headlineContent = { Text("Email") },
                    supportingContent = { Text(state.email) },
                )
                ListItem(
                    headlineContent = { Text("Username") },
                    supportingContent = { Text(state.username) },
                    trailingContent = { Text("Change", color = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clickable {
                        usernameDraft = state.username
                        showUsernameDialog = true
                    },
                )
                ListItem(
                    headlineContent = { Text("Chat language") },
                    supportingContent = {
                        Text("${state.language.nativeLabel} (${state.language.label})")
                    },
                    trailingContent = { Text("Change", color = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clickable { showLanguageDialog = true },
                )
                ListItem(
                    headlineContent = { Text("Log out") },
                    supportingContent = { Text("Sign out") },
                    modifier = Modifier.clickable(enabled = !state.signingOut) {
                        viewModel.logout()
                    },
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                ListItem(
                    headlineContent = { Text("Privacy policy") },
                    supportingContent = { Text("How Dsyphr handles your data") },
                    modifier = Modifier.clickable {
                        DsyphrLinks.open(context, DsyphrLinks.PRIVACY)
                    },
                )
                ListItem(
                    headlineContent = { Text("Terms of service") },
                    supportingContent = { Text("The rules for using Dsyphr") },
                    modifier = Modifier.clickable {
                        DsyphrLinks.open(context, DsyphrLinks.TERMS)
                    },
                )
                ListItem(
                    headlineContent = { Text("Support") },
                    supportingContent = { Text("Help, reports and data requests") },
                    modifier = Modifier.clickable {
                        DsyphrLinks.open(context, DsyphrLinks.SUPPORT)
                    },
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                ListItem(
                    headlineContent = {
                        Text("Delete account", color = MaterialTheme.colorScheme.error)
                    },
                    supportingContent = { Text("Permanently delete your account and data") },
                    modifier = Modifier.clickable(enabled = !state.deleting) {
                        deleteText = ""
                        showDeleteDialog = true
                    },
                )
                ListItem(
                    headlineContent = { Text("Version") },
                    supportingContent = {
                        Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    },
                )
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { if (!state.savingLanguage) showLanguageDialog = false },
            title = { Text("Chat language") },
            text = {
                Column {
                    Text(
                        "Messages you receive are translated into this language. " +
                            "Messages you send are translated from it."
                    )
                    Column(
                        modifier = Modifier
                            .heightIn(max = 420.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(top = 8.dp)
                    ) {
                        TranslationLanguage.entries.sortedBy { it.label }.forEach { candidate ->
                            ListItem(
                                headlineContent = { Text(candidate.nativeLabel) },
                                supportingContent = { Text(candidate.label) },
                                leadingContent = {
                                    RadioButton(
                                        selected = candidate == state.language,
                                        onClick = null,
                                    )
                                },
                                modifier = Modifier.clickable(enabled = !state.savingLanguage) {
                                    viewModel.updateLanguage(candidate)
                                },
                            )
                        }
                    }
                    state.languageError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLanguageDialog = false },
                    enabled = !state.savingLanguage,
                ) { Text("Close") }
            },
        )
    }

    if (showUsernameDialog) {
        AlertDialog(
            onDismissRequest = { if (!state.savingUsername) showUsernameDialog = false },
            title = { Text("Change username") },
            text = {
                Column {
                    Text(
                        "Other people find you by this username. Use 3–32 letters, " +
                            "numbers, dots, underscores, plus signs or hyphens."
                    )
                    OutlinedTextField(
                        value = usernameDraft,
                        onValueChange = { usernameDraft = it },
                        label = { Text("Username") },
                        singleLine = true,
                        enabled = !state.savingUsername,
                        isError = state.usernameError != null,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    state.usernameError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.updateUsername(usernameDraft) },
                    enabled = usernameDraft.trim().isNotEmpty() && !state.savingUsername,
                ) { Text(if (state.savingUsername) "Saving…" else "Save") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showUsernameDialog = false },
                    enabled = !state.savingUsername,
                ) { Text("Cancel") }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { if (!state.deleting) showDeleteDialog = false },
            title = { Text("Delete account?") },
            text = {
                Column {
                    Text(
                        "This permanently deletes your profile, contacts, chats " +
                            "and the messages you sent. It cannot be undone."
                    )
                    OutlinedTextField(
                        value = deleteText,
                        onValueChange = { deleteText = it },
                        label = { Text("Type DELETE to confirm") },
                        singleLine = true,
                        enabled = !state.deleting,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    state.deleteError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.deleteAccount() },
                    enabled = deleteText == "DELETE" && !state.deleting,
                ) { Text(if (state.deleting) "Deleting…" else "Delete account") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    enabled = !state.deleting,
                ) { Text("Cancel") }
            },
        )
    }
}
