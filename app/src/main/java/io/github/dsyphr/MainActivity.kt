package io.github.dsyphr

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.repo.AuthRepository
import io.github.dsyphr.data.repo.ProfileRepository
import io.github.dsyphr.data.repo.PushRepository
import io.github.dsyphr.dataClasses.User
import io.github.dsyphr.screens.chat.ChatScreen
import io.github.dsyphr.screens.home.AddContact
import io.github.dsyphr.screens.home.HomeScreen
import io.github.dsyphr.screens.home.SettingsScreen
import io.github.dsyphr.screens.loginScreen.LoginScreen
import io.github.dsyphr.screens.loginScreen.SignupScreen
import io.github.dsyphr.ui.theme.DsyphrTheme
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {

    private val pendingChatId = MutableStateFlow<String?>(null)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* FCM can still receive data messages if notifications are denied. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        SupabaseProvider.init()
        pendingChatId.value = intent.getStringExtra("chat_id")
        intent.removeExtra("chat_id")
        if (SupabaseProvider.isConfigured) {
            SupabaseProvider.handleDeeplinks(intent)
        }
        createNotificationChannel()
        askNotificationPermission()

        setContent {
            DsyphrTheme {
                Surface {
                    if (!SupabaseProvider.isConfigured) {
                        ConfigurationScreen()
                    } else {
                        AppRoot(pendingChatId)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("chat_id")?.let {
            pendingChatId.value = it
            intent.removeExtra("chat_id")
        }
        if (SupabaseProvider.isConfigured) {
            SupabaseProvider.handleDeeplinks(intent)
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "dsyphr_messages",
                "Messages",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "New chat messages" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}

@Composable
private fun AppRoot(pendingChatId: MutableStateFlow<String?>) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val auth = remember { AuthRepository() }
    val profiles = remember { ProfileRepository() }
    val status by auth.sessionStatus.collectAsState()
    val pendingChat by pendingChatId.collectAsState()

    LaunchedEffect(status, pendingChat) {
        // The effect can run before NavHost attaches its graph; wait for the
        // first destination before navigating.
        navController.currentBackStackEntryFlow.first()

        when (status) {
            is SessionStatus.Authenticated -> {
                runCatching { PushRepository.registerCurrentToken(context) }
                val target = pendingChat
                if (target != null) {
                    // chat_id is "<uid_a>_<uid_b>"; open the other participant.
                    val me = SupabaseProvider.currentUserId().orEmpty()
                    val otherUid = target.split('_')
                        .firstOrNull { it.isNotBlank() && it != me }
                    if (otherUid == null) {
                        pendingChatId.value = null
                        navController.navigate("home") {
                            popUpTo(0) { inclusive = true }
                        }
                    } else {
                        val username = runCatching {
                            profiles.findById(otherUid)?.username
                        }.getOrNull() ?: otherUid
                        navController.navigate(
                            "contact/${Uri.encode(username)}/$otherUid"
                        ) {
                            launchSingleTop = true
                        }
                        // Clear only after resolving and navigating; clearing
                        // earlier would cancel this effect at the next suspend.
                        pendingChatId.value = null
                    }
                } else {
                    val route = navController.currentDestination?.route
                    if (route == null || route == "login" || route == "signup") {
                        navController.navigate("home") {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            }

            is SessionStatus.NotAuthenticated -> {
                val route = navController.currentDestination?.route
                if (route != "login" && route != "signup") {
                    navController.navigate("login") {
                        popUpTo(0) { inclusive = true }
                    }
                }
            }

            else -> Unit
        }
    }

    when (status) {
        SessionStatus.Initializing -> LoadingScreen()
        else -> {
            val start = if (status is SessionStatus.Authenticated) "home" else "login"
            NavHost(navController, startDestination = start) {
                composable("login") { LoginScreen(navController) }
                composable("signup") { SignupScreen(navController) }
                composable("settings") { SettingsScreen(navController) }
                composable("addContact") {
                    AddContact(navController, SupabaseProvider.currentUserId())
                }
                composable("home") {
                    HomeScreen(
                        onContactClick = { username, uid ->
                            navController.navigate("contact/$username/$uid")
                        },
                        navController = navController,
                        uid = SupabaseProvider.currentUserId(),
                    )
                }
                composable(
                    "contact/{username}/{uid}",
                    arguments = listOf(
                        navArgument("username") { type = NavType.StringType },
                        navArgument("uid") { type = NavType.StringType },
                    ),
                    enterTransition = {
                        slideInHorizontally(
                            initialOffsetX = { it },
                            animationSpec = tween(durationMillis = 300),
                        )
                    },
                    exitTransition = {
                        slideOutHorizontally(
                            targetOffsetX = { it },
                            animationSpec = tween(durationMillis = 300),
                        )
                    },
                ) { entry ->
                    val username = entry.arguments?.getString("username").orEmpty()
                    val uid = entry.arguments?.getString("uid").orEmpty()
                    ChatScreen(
                        secondUser = User(username, uid),
                        currentUserId = SupabaseProvider.currentUserId().orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingScreen() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text("Loading Dsyphr…", modifier = Modifier.padding(top = 16.dp))
    }
}

@Composable
private fun ConfigurationScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Supabase is not configured", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Add SUPABASE_URL and SUPABASE_PUBLISHABLE_KEY to local.properties " +
                "(or the matching CI secrets), then rebuild.",
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
