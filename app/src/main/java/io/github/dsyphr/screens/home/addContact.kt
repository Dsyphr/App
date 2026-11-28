package io.github.dsyphr.screens.home

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.R
import io.github.dsyphr.ui.home.AddContactEvent
import io.github.dsyphr.ui.home.AddContactViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddContact(navController: NavController, currentUid: String?) {
    val context = LocalContext.current
    val app = context.applicationContext as DsyphrApplication
    val factory = remember(currentUid) {
        AddContactViewModel.factory(app.container, currentUid.orEmpty())
    }
    val viewModel: AddContactViewModel = viewModel(
        key = "addContact:${currentUid.orEmpty()}",
        factory = factory,
    )
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AddContactEvent.Added -> {
                    Toast.makeText(
                        context,
                        "Added ${event.username} to your contacts",
                        Toast.LENGTH_SHORT,
                    ).show()
                    navController.popBackStack()
                }

                is AddContactEvent.Error ->
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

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
                value = state.username,
                onValueChange = viewModel::onUsernameChange,
                label = { Text("Username") },
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.loading,
            )
            Spacer(modifier = Modifier.padding(16.dp))

            Button(
                onClick = viewModel::addContact,
                enabled = state.username.isNotEmpty() && !state.loading,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (state.loading) {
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
