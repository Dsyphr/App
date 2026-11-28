package io.github.dsyphr.screens.loginScreen

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import io.github.dsyphr.R
import io.github.dsyphr.components.LegalFooter
import io.github.dsyphr.data.repo.AuthRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(navController: NavController) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { AuthRepository() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.width(8.dp))
                        Image(
                            painter = painterResource(id = R.drawable.logo2),
                            contentDescription = "Logo of Dsyphr",
                            modifier = Modifier.size(40.dp),
                        )
                        Box(modifier = Modifier.width(12.dp))
                        Text(
                            "Dsyphr",
                            style = TextStyle(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color(0xFFF45DFF), Color(0xFF7907FF)),
                                )
                            ),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .background(color = MaterialTheme.colorScheme.background)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Log in to your account",
                style = TextStyle(color = MaterialTheme.colorScheme.primary, fontSize = 20.sp),
            )
            Spacer(modifier = Modifier.size(16.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading,
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(),
                enabled = !loading,
            )
            Spacer(modifier = Modifier.padding(16.dp))

            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        try {
                            auth.signIn(email.trim(), password)
                            val user = auth.currentUser()
                            when {
                                user == null -> Toast.makeText(
                                    context, "Sign in failed", Toast.LENGTH_SHORT
                                ).show()

                                user.emailConfirmedAt == null -> {
                                    // Do not send another confirmation email on every
                                    // login attempt: repeated sends to invalid or
                                    // abandoned addresses cause bounce-backs and can
                                    // get the project's email sending restricted.
                                    Toast.makeText(
                                        context,
                                        "Please verify your email before signing in.",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }

                                else -> navController.navigate("home") {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        } catch (e: Exception) {
                            val message = e.message ?: "Sign in failed"
                            if (message.contains("confirm", ignoreCase = true)) {
                                Toast.makeText(
                                    context,
                                    "Please verify your email before signing in.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            } else {
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        } finally {
                            loading = false
                        }
                    }
                },
                enabled = password.isNotEmpty() && email.isNotEmpty() && !loading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("Sign in", color = MaterialTheme.colorScheme.onPrimary)
                }
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        loading = true
                        runCatching { auth.signInWithGoogle() }
                            .onFailure {
                                Toast.makeText(
                                    context,
                                    "Google sign-in failed: ${it.message}",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        loading = false
                    }
                },
                enabled = !loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                Text("Continue with Google")
            }

            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = { navController.navigate("signup") },
                enabled = !loading,
            ) {
                Text("Don't have an account? Sign up")
            }

            LegalFooter(modifier = Modifier.padding(top = 8.dp))
        }
    }
}
