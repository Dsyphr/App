package io.github.dsyphr.screens.home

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import io.github.dsyphr.R
import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.repo.ContactsRepository
import io.github.dsyphr.data.repo.ProfileRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddContact(navController: NavController, currentUid: String?) {
    var username by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val profiles = remember { ProfileRepository() }
    val contacts = remember { ContactsRepository() }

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
                "Add a new contact",
                style = TextStyle(color = MaterialTheme.colorScheme.primary, fontSize = 20.sp),
            )
            Spacer(modifier = Modifier.size(16.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !loading,
            )
            Spacer(modifier = Modifier.padding(16.dp))

            Button(
                onClick = {
                    scope.launch {
                        loading = true
                        try {
                            val profile = profiles.findByUsername(username.trim())
                            when {
                                profile == null -> Toast.makeText(
                                    context,
                                    "User might not exist",
                                    Toast.LENGTH_SHORT,
                                ).show()

                                profile.id == (currentUid ?: SupabaseProvider.currentUserId()) ->
                                    Toast.makeText(
                                        context,
                                        "That's your own username",
                                        Toast.LENGTH_SHORT,
                                    ).show()

                                else -> {
                                    contacts.addContact(profile.id)
                                    Toast.makeText(
                                        context,
                                        "Added ${profile.username} to your contacts",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    navController.popBackStack()
                                }
                            }
                        } catch (e: Exception) {
                            Toast.makeText(
                                context,
                                "Could not add contact: ${e.message}",
                                Toast.LENGTH_LONG,
                            ).show()
                        } finally {
                            loading = false
                        }
                    }
                },
                enabled = username.isNotEmpty() && !loading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("Add contact", color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}
