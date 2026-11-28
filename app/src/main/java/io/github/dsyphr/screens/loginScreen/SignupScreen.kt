package io.github.dsyphr.screens.loginScreen

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.components.LegalFooter
import io.github.dsyphr.ui.auth.SignupEvent
import io.github.dsyphr.ui.auth.SignupViewModel
import io.github.dsyphr.ui.components.DsyphrTextField
import io.github.dsyphr.ui.components.ErrorBanner
import io.github.dsyphr.ui.components.PrimaryButton
import io.github.dsyphr.ui.components.SurfaceCard
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrSpacing

@Composable
fun SignupScreen(navController: NavController) {
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var visible by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val app = context.applicationContext as DsyphrApplication
    val factory = remember { SignupViewModel.factory(app.container) }
    val viewModel: SignupViewModel = viewModel(key = "signup", factory = factory)
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) { visible = true }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SignupEvent.NeedsConfirmation -> {
                    Toast.makeText(
                        context,
                        "Check your email to confirm your account, then log in.",
                        Toast.LENGTH_LONG,
                    ).show()
                    navController.popBackStack()
                }
                is SignupEvent.Error -> errorMessage = event.message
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
                .padding(horizontal = DsyphrSpacing.xxl, vertical = DsyphrSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { navController.popBackStack() }) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = DsyphrColors.TextPrimary,
                    )
                }
            }
            DsyphrBrand()
            Spacer(Modifier.height(DsyphrSpacing.xl))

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
                    Text("Create your account", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "One account. Every conversation in your language.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = DsyphrColors.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )

                    Spacer(Modifier.height(DsyphrSpacing.xl))
                    DsyphrTextField(
                        value = username,
                        onValueChange = { username = it; errorMessage = null },
                        label = "Username",
                        enabled = !state.loading,
                    )
                    Spacer(Modifier.height(DsyphrSpacing.md))
                    DsyphrTextField(
                        value = email,
                        onValueChange = { email = it; errorMessage = null },
                        label = "Email",
                        enabled = !state.loading,
                    )
                    Spacer(Modifier.height(DsyphrSpacing.md))
                    DsyphrTextField(
                        value = password,
                        onValueChange = { password = it; errorMessage = null },
                        label = "Password",
                        enabled = !state.loading,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    Spacer(Modifier.height(DsyphrSpacing.md))
                    DsyphrTextField(
                        value = confirmPassword,
                        onValueChange = { confirmPassword = it; errorMessage = null },
                        label = "Confirm password",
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
                        text = "Create account",
                        onClick = {
                            viewModel.signUp(username, email, password, confirmPassword)
                        },
                        enabled = username.isNotBlank() && email.isNotBlank() &&
                            password.isNotBlank() && password == confirmPassword,
                        loading = state.loading,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = { navController.popBackStack() },
                        enabled = !state.loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = DsyphrSpacing.sm),
                    ) {
                        Text("Already have an account? Sign in", color = DsyphrColors.TextSecondary)
                    }
                }
            }

            Spacer(Modifier.height(DsyphrSpacing.lg))
            Text(
                "No email confirmation is required during the beta.",
                style = MaterialTheme.typography.bodySmall,
                color = DsyphrColors.TextMuted,
            )
            LegalFooter()
        }
    }
}
