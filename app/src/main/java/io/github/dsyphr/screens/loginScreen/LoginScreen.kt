package io.github.dsyphr.screens.loginScreen

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dsyphr.BuildConfig
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.R
import io.github.dsyphr.data.GoogleSignInResult
import io.github.dsyphr.data.NativeGoogleSignIn
import io.github.dsyphr.components.LegalFooter
import io.github.dsyphr.ui.auth.LoginEvent
import io.github.dsyphr.ui.auth.LoginViewModel
import io.github.dsyphr.ui.components.ErrorBanner
import io.github.dsyphr.ui.components.GoogleSignInButton
import io.github.dsyphr.ui.components.SurfaceCard
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrSpacing
import kotlinx.coroutines.launch

@Composable
fun LoginScreen() {
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(false) }
    var nativeLoading by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val app = context.applicationContext as DsyphrApplication
    val factory = remember { LoginViewModel.factory(app.container) }
    val viewModel: LoginViewModel = viewModel(key = "login", factory = factory)
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) { visible = true }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is LoginEvent.Error -> errorMessage = event.message
            }
        }
    }

    AuthBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DsyphrSpacing.xxl, vertical = DsyphrSpacing.xxxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DsyphrBrand()
            Spacer(Modifier.height(DsyphrSpacing.xxxl))

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(320)) +
                    slideInVertically(tween(360)) { it / 10 },
            ) {
                SurfaceCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .animateContentSize(),
                ) {
                    Text("Welcome to Dsyphr", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Use your Google account. No password, no confirmation links.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DsyphrColors.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )

                    Spacer(Modifier.height(DsyphrSpacing.xxl))
                    GoogleSignInButton(
                        onClick = {
                            val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
                            if (clientId.isBlank() || activity == null) {
                                viewModel.signInWithGoogle()
                            } else {
                                scope.launch {
                                    nativeLoading = true
                                    try {
                                        when (
                                            val result = NativeGoogleSignIn.signIn(
                                                activity,
                                                clientId,
                                            )
                                        ) {
                                            is GoogleSignInResult.Success ->
                                                viewModel.signInWithGoogleIdToken(
                                                    result.idToken,
                                                    result.nonce,
                                                )
                                            GoogleSignInResult.Cancelled -> Unit
                                            is GoogleSignInResult.Unavailable -> {
                                                Log.w(
                                                    "Dsyphr",
                                                    "Native Google unavailable: ${result.message}",
                                                )
                                                viewModel.signInWithGoogle()
                                            }
                                        }
                                    } finally {
                                        nativeLoading = false
                                    }
                                }
                            }
                        },
                        loading = state.loading || nativeLoading,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    AnimatedVisibility(visible = errorMessage != null) {
                        errorMessage?.let {
                            ErrorBanner(it, modifier = Modifier.padding(top = DsyphrSpacing.md))
                        }
                    }

                    Text(
                        "Google verifies your email address. Dsyphr does not read your Gmail, contacts or files.",
                        style = MaterialTheme.typography.labelSmall,
                        color = DsyphrColors.TextMuted,
                        modifier = Modifier.padding(top = DsyphrSpacing.lg),
                    )
                }
            }

            Spacer(Modifier.height(DsyphrSpacing.xl))
            LegalFooter()
        }
    }
}

@Composable
internal fun AuthBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        DsyphrColors.Canvas,
                        Color(0xFF130C1D),
                        DsyphrColors.Canvas,
                    )
                )
            ),
        content = content,
    )
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
internal fun DsyphrBrand() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painter = painterResource(id = R.drawable.logo2),
            contentDescription = "Logo of Dsyphr",
            modifier = Modifier.size(44.dp),
        )
        Spacer(Modifier.width(DsyphrSpacing.md))
        Text(
            "Dsyphr",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.ExtraBold,
            color = DsyphrColors.Primary,
        )
    }
}
