package io.github.dsyphr.screens.home

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import io.github.dsyphr.components.DsyphrLinks
import io.github.dsyphr.data.repo.AccountRepository
import io.github.dsyphr.data.repo.AuthRepository
import io.github.dsyphr.data.repo.ProfileRepository
import io.github.dsyphr.data.repo.PushRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavController) {
    var email by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var signingOut by remember { mutableStateOf(false) }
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
        username = runCatching { profiles.currentProfile()?.username }.getOrNull().orEmpty()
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
                .padding(paddingValues),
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
            }
        }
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
