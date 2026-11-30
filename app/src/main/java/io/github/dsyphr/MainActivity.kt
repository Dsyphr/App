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
import androidx.activity.viewModels
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import io.github.dsyphr.data.OnboardingPreferences
import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.dataClasses.User
import io.github.dsyphr.screens.chat.ChatScreen
import io.github.dsyphr.screens.home.AddContact
import io.github.dsyphr.screens.home.HomeScreen
import io.github.dsyphr.screens.home.SettingsScreen
import io.github.dsyphr.screens.loginScreen.LoginScreen
import io.github.dsyphr.screens.onboarding.OnboardingScreen
import io.github.dsyphr.ui.root.RootNavigation
import io.github.dsyphr.ui.root.RootViewModel
import io.github.dsyphr.ui.theme.DsyphrTheme
import io.github.dsyphr.ui.theme.ThemePreferences
import io.github.dsyphr.update.UpdateHost
import io.github.jan.supabase.auth.status.SessionStatus

class MainActivity : ComponentActivity() {

    private val rootViewModel: RootViewModel by viewModels {
        RootViewModel.factory((application as DsyphrApplication).container)
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* FCM can still receive data messages if notifications are denied. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        ThemePreferences.load(this)
        SupabaseProvider.init(this)
        if (SupabaseProvider.isConfigured) {
            intent.getStringExtra("chat_id")?.let(rootViewModel::onChatIntent)
            intent.removeExtra("chat_id")
            SupabaseProvider.handleDeeplinks(intent)
        }
        createNotificationChannel()
        askNotificationPermission()

        setContent {
            DsyphrTheme {
                Surface {
                    if (!SupabaseProvider.isConfigured && !BuildConfig.DEMO_SCREENSHOTS) {
                        ConfigurationScreen()
                    } else {
                        AppRoot(rootViewModel)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (SupabaseProvider.isConfigured) {
            intent.getStringExtra("chat_id")?.let(rootViewModel::onChatIntent)
            intent.removeExtra("chat_id")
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
private fun AppRoot(rootViewModel: RootViewModel) {
    val navController = rememberNavController()
    val status by rootViewModel.sessionStatus.collectAsState()
    val context = LocalContext.current
    val container = remember {
        (context.applicationContext as DsyphrApplication).container
    }
    val updateManager = remember { container.updateManager }
    var onboardingComplete by remember {
        mutableStateOf(OnboardingPreferences.isComplete(context))
    }

    if (status is SessionStatus.NotAuthenticated && !onboardingComplete) {
        OnboardingScreen(
            onComplete = {
                OnboardingPreferences.complete(context)
                onboardingComplete = true
            },
        )
        return
    }

    when (status) {
        SessionStatus.Initializing -> LoadingScreen()

        else -> {
            LaunchedEffect(rootViewModel, navController, status) {
                rootViewModel.navigation.collect { destination ->
                    val route = navController.currentDestination?.route
                    when (destination) {
                        RootNavigation.Login -> {
                            if (route != "login") {
                                navController.navigate("login") {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }

                        RootNavigation.Home -> {
                            if (route == null || route == "login") {
                                navController.navigate("home") {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }

                        is RootNavigation.Chat -> {
                            navController.navigate(
                                "contact/${Uri.encode(destination.username)}/${destination.uid}",
                            ) {
                                launchSingleTop = true
                            }
                        }
                    }
                }
            }
            val start = if (status is SessionStatus.Authenticated) "home" else "login"
            NavHost(
                navController = navController,
                startDestination = start,
                enterTransition = {
                    fadeIn(tween(240)) + slideInHorizontally(tween(320)) { it / 8 }
                },
                exitTransition = {
                    fadeOut(tween(140)) + slideOutHorizontally(tween(260)) { -it / 3 }
                },
                popEnterTransition = {
                    fadeIn(tween(240)) + slideInHorizontally(tween(320)) { -it / 8 }
                },
                popExitTransition = {
                    fadeOut(tween(140)) + slideOutHorizontally(tween(260)) { it / 3 }
                },
            ) {
                composable("login") { LoginScreen() }
                composable("settings") { SettingsScreen(navController) }
                composable("addContact") {
                    AddContact(navController, container.currentUserId)
                }
                composable("home") {
                    HomeScreen(
                        onContactClick = { username, uid ->
                            navController.navigate("contact/$username/$uid")
                        },
                        navController = navController,
                        uid = container.currentUserId,
                    )
                }
                composable(
                    "contact/{username}/{uid}",
                    arguments = listOf(
                        navArgument("username") { type = NavType.StringType },
                        navArgument("uid") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val username = entry.arguments?.getString("username").orEmpty()
                    val uid = entry.arguments?.getString("uid").orEmpty()
                    ChatScreen(
                        secondUser = User(username, uid),
                        currentUserId = container.currentUserId.orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
            }
            UpdateHost(updateManager)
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
