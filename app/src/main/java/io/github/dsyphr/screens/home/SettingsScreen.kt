package io.github.dsyphr.screens.home

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { AuthRepository() }
    val profiles = remember { ProfileRepository() }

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
            }
        }
    }
}
