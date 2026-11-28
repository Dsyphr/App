package io.github.dsyphr.screens.loginScreen

import android.widget.Toast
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.R
import io.github.dsyphr.components.LegalFooter
import io.github.dsyphr.ui.auth.LoginEvent
import io.github.dsyphr.ui.auth.LoginViewModel
import io.github.dsyphr.ui.components.DsyphrTextField
import io.github.dsyphr.ui.components.ErrorBanner
import io.github.dsyphr.ui.components.PrimaryButton
import io.github.dsyphr.ui.components.SecondaryButton
import io.github.dsyphr.ui.components.SurfaceCard
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrSpacing

@Composable
fun LoginScreen(navController: NavController) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val app = context.applicationContext as DsyphrApplication
    val factory = remember { LoginViewModel.factory(app.container) }
    val viewModel: LoginViewModel = viewModel(key = "login", factory = factory)
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) { visible = true }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                LoginEvent.NeedsConfirmation -> Toast.makeText(
                    context,
                    "Please verify your email before signing in.",
                    Toast.LENGTH_LONG,
                ).show()
                LoginEvent.ConfirmationResent -> Toast.makeText(
                    context,
                    "Confirmation email sent. Check your inbox.",
                    Toast.LENGTH_SHORT,
                ).show()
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
                    Text("Welcome back", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Sign in to keep the conversation going.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DsyphrColors.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )

                    Spacer(Modifier.height(DsyphrSpacing.xxl))
                    DsyphrTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMessage = null
                        },
                        label = "Email",
                        enabled = !state.loading,
                    )
                    Spacer(Modifier.height(DsyphrSpacing.md))
                    DsyphrTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                        },
                        label = "Password",
                        enabled = !state.loading,
                        visualTransformation = PasswordVisualTransformation(),
                    )

                    AnimatedVisibility(visible = errorMessage != null) {
                        errorMessage?.let {
                            ErrorBanner(it, modifier = Modifier.padding(top = DsyphrSpacing.md))
                        }
                    }

                    Spacer(Modifier.height(DsyphrSpacing.xl))
                    PrimaryButton(
                        text = "Sign in",
                        onClick = { viewModel.signIn(email, password) },
                        enabled = email.isNotBlank() && password.isNotBlank(),
                        loading = state.loading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(DsyphrSpacing.md))
                    SecondaryButton(
                        text = "Continue with Google",
                        onClick = viewModel::signInWithGoogle,
                        enabled = !state.loading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = { navController.navigate("signup") },
                        enabled = !state.loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = DsyphrSpacing.sm),
                    ) {
                        Text(
                            "Don't have an account? Sign up",
                            color = DsyphrColors.TextSecondary,
                        )
                    }

                    AnimatedVisibility(visible = state.needsConfirmation) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = DsyphrSpacing.md),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "Check your inbox for the confirmation link.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DsyphrColors.TextSecondary,
                            )
                            TextButton(
                                onClick = { viewModel.resendConfirmation(email) },
                                enabled = !state.resending && state.resendCooldownSeconds == 0,
                            ) {
                                Text(
                                    when {
                                        state.resending -> "Sending…"
                                        state.resendCooldownSeconds > 0 ->
                                            "Resend in ${state.resendCooldownSeconds}s"
                                        else -> "Resend confirmation email"
                                    }
                                )
                            }
                        }
                    }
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
