package io.github.dsyphr.screens.home

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.ui.components.DsyphrTextField
import io.github.dsyphr.ui.components.DsyphrTopBar
import io.github.dsyphr.ui.components.PrimaryButton
import io.github.dsyphr.ui.components.SectionHeader
import io.github.dsyphr.ui.components.SurfaceCard
import io.github.dsyphr.ui.home.AddContactEvent
import io.github.dsyphr.ui.home.AddContactViewModel
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrSpacing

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
            DsyphrTopBar(
                title = "New contact",
                onBack = { navController.popBackStack() },
            )
        },
        containerColor = DsyphrColors.Canvas,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DsyphrSpacing.xl),
        ) {
            Text(
                "Add someone by their Dsyphr username. They'll appear in your conversations once you say hello.",
                style = MaterialTheme.typography.bodyMedium,
                color = DsyphrColors.TextSecondary,
                modifier = Modifier.padding(top = DsyphrSpacing.md),
            )

            SectionHeader("Username")

            SurfaceCard(modifier = Modifier.fillMaxWidth()) {
                DsyphrTextField(
                    value = state.username,
                    onValueChange = viewModel::onUsernameChange,
                    label = "Username",
                    placeholder = "e.g. priya.nair",
                    enabled = !state.loading,
                )
                Spacer(Modifier.height(DsyphrSpacing.md))
                PrimaryButton(
                    text = "Add contact",
                    onClick = viewModel::addContact,
                    enabled = state.username.isNotBlank() && !state.loading,
                    loading = state.loading,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Text(
                "Usernames are unique and not case-sensitive.",
                style = MaterialTheme.typography.labelSmall,
                color = DsyphrColors.TextMuted,
                modifier = Modifier.padding(top = DsyphrSpacing.md),
            )
        }
    }
}
