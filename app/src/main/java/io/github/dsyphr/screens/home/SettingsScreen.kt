package io.github.dsyphr.screens.home

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import io.github.dsyphr.BuildConfig
import io.github.dsyphr.components.DsyphrLinks
import io.github.dsyphr.data.repo.AccountRepository
import io.github.dsyphr.data.repo.AuthRepository
import io.github.dsyphr.data.repo.ProfileRepository
import io.github.dsyphr.data.repo.PushRepository
import io.github.dsyphr.translation.TranslationLanguage
import kotlinx.coroutines.launch

private val USERNAME_PATTERN = Regex("^[A-Za-z0-9._+-]{3,32}$")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavController) {
    var email by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var signingOut by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf(TranslationLanguage.HINDI) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var languageSaving by remember { mutableStateOf(false) }
    var languageError by remember { mutableStateOf<String?>(null) }
    var showUsernameDialog by remember { mutableStateOf(false) }
    var usernameDraft by remember { mutableStateOf("") }
    var usernameSaving by remember { mutableStateOf(false) }
    var usernameError by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteConfirmation by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { AuthRepository() }
    val profiles = remember { ProfileRepository() }
    val account = remember { AccountRepository() }

    LaunchedEffect(Unit) {
        val user = auth.currentUser()
        email = user?.email.orEmpty()
        val profile = runCatching { profiles.currentProfile() }.getOrNull()
        username = profile?.username.orEmpty()
        language = profile?.language
            ?.let(TranslationLanguage::fromFlores)
            ?: TranslationLanguage.HINDI
        isLoading = false
    }

    Scaffold(
        topBar = {
            Column(modifier = Modifier.padding(bottom = 10.dp)) {
                TopAppBar(
                    title = {
                        Text(
                            "Settings",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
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
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.Start,
        ) {
            if (isLoading) {
                CircularProgressIndicator()
            } else {
                ListItem(
                    headlineContent = { Text("Email") },
                    supportingContent = { Text(email) },
                )
                ListItem(
                    headlineContent = { Text("Username") },
                    supportingContent = { Text(username) },
                    trailingContent = {
                        Text(
                            "Change",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    modifier = Modifier.clickable {
                        usernameDraft = username
                        usernameError = null
                        showUsernameDialog = true
                    },
                )
                ListItem(
                    headlineContent = { Text("Chat language") },
                    supportingContent = {
                        Text("${language.nativeLabel} (${language.label})")
                    },
                    trailingContent = {
                        Text(
                            "Change",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    modifier = Modifier.clickable {
                        languageError = null
                        showLanguageDialog = true
                    },
                )
                ListItem(
                    headlineContent = { Text("Log out") },
                    supportingContent = { Text("Sign out") },
                    modifier = Modifier.clickable(enabled = !signingOut) {
                        scope.launch {
                            signingOut = true
                            runCatching { PushRepository.unregisterCurrentToken(context) }
                                .onFailure { Log.w("Dsyphr", "FCM unregister failed", it) }
                            runCatching { auth.signOut() }
                                .onFailure {
                                    Log.w("Dsyphr", "Sign out failed", it)
                                    signingOut = false
                                }
                            navController.navigate("login") {
                                popUpTo(0) { inclusive = true }
                            }
                        }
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
                        Text(
                            "Delete account",
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    supportingContent = {
                        Text("Permanently delete your account and data")
                    },
                    modifier = Modifier.clickable(enabled = !deleting) {
                        deleteConfirmation = ""
                        deleteError = null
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
            onDismissRequest = { if (!languageSaving) showLanguageDialog = false },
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
                        TranslationLanguage.entries
                            .sortedBy { it.label }
                            .forEach { candidate ->
                                ListItem(
                                    headlineContent = { Text(candidate.nativeLabel) },
                                    supportingContent = { Text(candidate.label) },
                                    leadingContent = {
                                        RadioButton(
                                            selected = candidate == language,
                                            onClick = null,
                                        )
                                    },
                                    modifier = Modifier.clickable(enabled = !languageSaving) {
                                        if (candidate == language) {
                                            showLanguageDialog = false
                                            return@clickable
                                        }
                                        scope.launch {
                                            languageSaving = true
                                            languageError = null
                                            runCatching {
                                                profiles.updateLanguage(candidate.flores)
                                            }.onSuccess {
                                                language = candidate
                                                languageSaving = false
                                                showLanguageDialog = false
                                                Toast.makeText(
                                                    context,
                                                    "Chat language updated",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }.onFailure { error ->
                                                languageSaving = false
                                                languageError = error.message
                                                    ?: "Could not update language."
                                            }
                                        }
                                    },
                                )
                            }
                    }
                    languageError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLanguageDialog = false },
                    enabled = !languageSaving,
                ) {
                    Text("Close")
                }
            },
        )
    }

    if (showUsernameDialog) {
        AlertDialog(
            onDismissRequest = { if (!usernameSaving) showUsernameDialog = false },
            title = { Text("Change username") },
            text = {
                Column {
                    Text(
                        "Other people find you by this username. Use 3–32 letters, " +
                            "numbers, dots, underscores, plus signs or hyphens."
                    )
                    OutlinedTextField(
                        value = usernameDraft,
                        onValueChange = {
                            usernameDraft = it
                            usernameError = null
                        },
                        label = { Text("Username") },
                        singleLine = true,
                        enabled = !usernameSaving,
                        isError = usernameError != null,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    usernameError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val candidate = usernameDraft.trim()
                        if (candidate == username) {
                            showUsernameDialog = false
                            return@TextButton
                        }
                        if (!USERNAME_PATTERN.matches(candidate)) {
                            usernameError =
                                "Use 3–32 letters, numbers, dots, underscores, plus signs or hyphens."
                            return@TextButton
                        }
                        scope.launch {
                            usernameSaving = true
                            usernameError = null
                            runCatching {
                                if (!candidate.equals(username, ignoreCase = true) &&
                                    !profiles.isUsernameAvailable(candidate)
                                ) {
                                    throw IllegalArgumentException("That username is already taken.")
                                }
                                profiles.updateUsername(candidate)
                            }.onSuccess {
                                username = candidate
                                usernameSaving = false
                                showUsernameDialog = false
                                Toast.makeText(context, "Username updated", Toast.LENGTH_SHORT).show()
                            }.onFailure { error ->
                                val message = error.message.orEmpty()
                                usernameSaving = false
                                usernameError = when {
                                    message.contains("duplicate", ignoreCase = true) ||
                                        message.contains("unique", ignoreCase = true) ||
                                        message.contains("already taken", ignoreCase = true) ->
                                        "That username is already taken."
                                    else -> error.message ?: "Could not update username. Try again."
                                }
                            }
                        }
                    },
                    enabled = usernameDraft.trim().isNotEmpty() && !usernameSaving,
                ) {
                    Text(if (usernameSaving) "Saving…" else "Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showUsernameDialog = false },
                    enabled = !usernameSaving,
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { if (!deleting) showDeleteDialog = false },
            title = { Text("Delete account?") },
            text = {
                Column {
                    Text(
                        "This permanently deletes your profile, contacts, chats " +
                            "and the messages you sent. It cannot be undone."
                    )
                    OutlinedTextField(
                        value = deleteConfirmation,
                        onValueChange = { deleteConfirmation = it },
                        label = { Text("Type DELETE to confirm") },
                        singleLine = true,
                        enabled = !deleting,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                    deleteError?.let { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            deleting = true
                            deleteError = null
                            runCatching { account.deleteAccount() }
                                .onSuccess {
                                    deleting = false
                                    showDeleteDialog = false
                                    navController.navigate("login") {
                                        popUpTo(0) { inclusive = true }
                                    }
                                }
                                .onFailure {
                                    deleting = false
                                    deleteError = it.message ?: "Account deletion failed"
                                }
                        }
                    },
                    enabled = deleteConfirmation == "DELETE" && !deleting,
                ) {
                    Text(if (deleting) "Deleting…" else "Delete account")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    enabled = !deleting,
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}
