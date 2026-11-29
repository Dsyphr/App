package io.github.dsyphr.update

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.dsyphr.ui.components.DsyphrDialog
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrSpacing
import java.util.Locale

@Composable
fun UpdateHost(manager: UpdateManager) {
    val context = LocalContext.current
    val state by manager.state.collectAsState()
    val changelog by manager.changelog.collectAsState()

    LaunchedEffect(manager) {
        manager.onAppOpened()
    }
    LaunchedEffect(manager) {
        manager.events.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    changelog?.let { info ->
        ChangelogDialog(info, onDismiss = manager::dismissChangelog)
        return
    }

    when (val current = state) {
        is UpdateState.Available -> AvailableDialog(
            update = current.update,
            onDownload = { manager.download(current.update) },
            onLater = manager::dismissCurrent,
        )

        is UpdateState.Downloading -> DownloadingDialog(
            state = current,
            onCancel = manager::cancelDownload,
        )

        is UpdateState.Ready -> ReadyDialog(
            state = current,
            onInstall = manager::installReady,
            onLater = manager::dismissCurrent,
        )

        is UpdateState.Error -> DsyphrDialog(
            onDismissRequest = manager::dismissCurrent,
            title = "Update failed",
            icon = Icons.Filled.Download,
            confirmButton = {
                TextButton(onClick = manager::dismissCurrent) { Text("Close") }
            },
        ) {
            Text(current.message, color = DsyphrColors.TextSecondary)
        }

        UpdateState.Idle -> Unit
    }
}

@Composable
private fun AvailableDialog(update: AvailableUpdate, onDownload: () -> Unit, onLater: () -> Unit) {
    val dismiss = if (update.mandatory) {
        {}
    } else {
        onLater
    }
    DsyphrDialog(
        onDismissRequest = dismiss,
        title = if (update.mandatory) "Update required" else "Update available",
        icon = Icons.Filled.Download,
        confirmButton = {
            TextButton(onClick = onDownload) { Text("Download") }
        },
        dismissButton = if (update.mandatory) {
            null
        } else {
            { TextButton(onClick = onLater) { Text("Later") } }
        },
    ) {
        Text(
            "Dsyphr ${update.versionName} is ready to install.",
            color = DsyphrColors.TextPrimary,
        )
        Spacer(Modifier.height(DsyphrSpacing.sm))
        Text(
            when {
                update.slim && update.requiresModels ->
                    "Download size: ${formatBytes(update.artifact.size)}. This uses the models already on this phone."

                update.slim ->
                    "Download size: ${formatBytes(
                        update.artifact.size,
                    )}. English does not need the translation models, so this update leaves them out."

                else ->
                    "Download size: ${formatBytes(update.artifact.size)}. This includes both translation models."
            },
            style = MaterialTheme.typography.bodySmall,
            color = DsyphrColors.TextSecondary,
        )
        if (update.mandatory) {
            Spacer(Modifier.height(DsyphrSpacing.sm))
            Text(
                "This update is required to keep using Dsyphr.",
                style = MaterialTheme.typography.bodySmall,
                color = DsyphrColors.Danger,
            )
        }
        if (update.notes.isNotBlank()) {
            Spacer(Modifier.height(DsyphrSpacing.md))
            UpdateNotes(update.notes)
        }
    }
}

@Composable
private fun DownloadingDialog(state: UpdateState.Downloading, onCancel: () -> Unit) {
    DsyphrDialog(
        onDismissRequest = onCancel,
        title = "Downloading update",
        icon = Icons.Filled.Download,
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        },
    ) {
        Text(
            "${formatBytes(state.downloaded)} of ${formatBytes(state.total)}",
            color = DsyphrColors.TextSecondary,
        )
        Spacer(Modifier.height(DsyphrSpacing.md))
        LinearProgressIndicator(
            progress = { state.fraction },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(DsyphrSpacing.md))
        Text(
            "Keep the app open or leave it in the background. Android will finish the download.",
            style = MaterialTheme.typography.bodySmall,
            color = DsyphrColors.TextMuted,
        )
    }
}

@Composable
private fun ReadyDialog(state: UpdateState.Ready, onInstall: () -> Unit, onLater: () -> Unit) {
    DsyphrDialog(
        onDismissRequest = onLater,
        title = "Update ready to install",
        icon = Icons.Filled.Download,
        confirmButton = {
            TextButton(onClick = onInstall) { Text("Install") }
        },
        dismissButton = {
            TextButton(onClick = onLater) { Text("Later") }
        },
    ) {
        Text(
            "Dsyphr ${state.update.versionName} has been downloaded and verified.",
            color = DsyphrColors.TextPrimary,
        )
        Spacer(Modifier.height(DsyphrSpacing.sm))
        Text(
            "Android will ask you to confirm the install. Your chats and translation models stay in place.",
            style = MaterialTheme.typography.bodySmall,
            color = DsyphrColors.TextSecondary,
        )
    }
}

@Composable
private fun ChangelogDialog(info: ChangelogInfo, onDismiss: () -> Unit) {
    DsyphrDialog(
        onDismissRequest = onDismiss,
        title = "What's new in ${info.versionName}",
        icon = Icons.Filled.Download,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Continue") }
        },
    ) {
        UpdateNotes(info.notes)
    }
}

@Composable
private fun UpdateNotes(notes: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            notes.ifBlank { "Bug fixes and improvements." },
            style = MaterialTheme.typography.bodySmall,
            color = DsyphrColors.TextSecondary,
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 MB"
    return if (bytes >= 1_000_000_000L) {
        String.format(Locale.US, "%.2f GB", bytes / 1_000_000_000.0)
    } else {
        String.format(Locale.US, "%.0f MB", bytes / 1_000_000.0)
    }
}
