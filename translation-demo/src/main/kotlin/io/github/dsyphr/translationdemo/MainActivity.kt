package io.github.dsyphr.translationdemo

import android.os.Bundle
import android.util.Log
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.dsyphr.translation.TranslationLanguage
import io.github.dsyphr.translation.android.IndicTranslationManager
import io.github.dsyphr.translation.android.ModelDownloadState
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                TranslationDemoScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TranslationDemoScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val manager = remember { IndicTranslationManager(context) }
    val scope = rememberCoroutineScope()
    val modelState by manager.modelState.collectAsState()
    val batchProgress by manager.batchProgress.collectAsState()

    var from by remember { mutableStateOf(TranslationLanguage.HINDI) }
    var to by remember { mutableStateOf(TranslationLanguage.ENGLISH) }
    var input by remember {
        mutableStateOf(
            "यह एक परीक्षण वाक्य है। मौसम आज बहुत अच्छा है।\n" +
                "मुझे हिंदी फिल्में पसंद हैं।\n" +
                "कृपया मेरी मदद करें।"
        )
    }
    var output by remember { mutableStateOf("") }
    var batchResults by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var status by remember { mutableStateOf("Models are not loaded yet.") }
    var busy by remember { mutableStateOf(false) }
    var latencyMs by remember { mutableStateOf<Long?>(null) }


    Scaffold(
        topBar = { TopAppBar(title = { Text("Dsyphr Translate") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "IndicTrans2 200M · on-device · INT8 ONNX",
                style = MaterialTheme.typography.titleMedium,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LanguagePicker("From", from) { from = it }
                LanguagePicker("To", to) { to = it }
            }

            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                label = { Text("Text") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = {
                            busy = true
                            status = "Downloading / loading models…"
                            scope.launch {
                                runCatching { manager.prepare(from, to) }
                                    .onSuccess {
                                        status = "Models ready."
                                        Log.d("IT2Demo", "models ready")
                                    }
                                    .onFailure {
                                        status = "Prepare failed: ${it.message}"
                                        Log.e("IT2Demo", "prepare failed", it)
                                    }
                                busy = false
                            }
                        },
                    ) { Text("Download / load") }

                    Button(
                        enabled = !busy && input.isNotBlank() && from != to,
                        onClick = {
                            busy = true
                            output = ""
                            batchResults = emptyList()
                            latencyMs = null
                            status = "Translating…"
                            scope.launch {
                                val started = SystemClock.elapsedRealtime()
                                manager.translate(input, from, to)
                                    .onSuccess {
                                        output = it
                                        latencyMs = SystemClock.elapsedRealtime() - started
                                        Log.d("IT2Demo", "single ${latencyMs}ms -> $it")
                                        status = "Done."
                                    }
                                    .onFailure {
                                        status = "Translation failed: ${it.message}"
                                        Log.e("IT2Demo", "single failed", it)
                                    }
                                busy = false
                            }
                        },
                    ) { Text("Translate") }
                }

                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && from != to,
                    onClick = {
                        val lines = input.lines().map(String::trim).filter(String::isNotEmpty)
                        if (lines.isEmpty()) return@OutlinedButton
                        busy = true
                        output = ""
                        batchResults = emptyList()
                        latencyMs = null
                        status = "Translating ${lines.size} message(s) sequentially…"
                        scope.launch {
                            val started = SystemClock.elapsedRealtime()
                            val results = manager.translateBatch(lines, from, to)
                            batchResults = lines.zip(results).map { (source, result) ->
                                source to (result.getOrElse { "⚠ ${it.message}" })
                            }
                            latencyMs = SystemClock.elapsedRealtime() - started
                            Log.d("IT2Demo", "batch ${lines.size} in ${latencyMs}ms")
                            val failures = results.count { it.isFailure }
                            status = if (failures == 0) {
                                "Batch done: ${results.size} message(s)."
                            } else {
                                "Batch done with $failures failure(s)."
                            }
                            busy = false
                        }
                    },
                ) { Text("Translate batch") }
            }

            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.height(20.dp))
                    Spacer(Modifier.padding(6.dp))
                    Text(status)
                }
            } else {
                Text(status, style = MaterialTheme.typography.bodySmall)
            }

            if (batchProgress.total > 0) {
                Text(
                    "Batch: ${batchProgress.completed} / ${batchProgress.total}",
                    style = MaterialTheme.typography.bodySmall,
                )
                LinearProgressIndicator(
                    progress = { batchProgress.fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            ModelStatus(modelState)

            if (latencyMs != null) {
                Text(
                    "Latency: ${latencyMs} ms",
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (output.isNotBlank()) {
                Text("Translation", style = MaterialTheme.typography.titleSmall)
                Text(output, style = MaterialTheme.typography.bodyLarge)
            }

            if (batchResults.isNotEmpty()) {
                Text("Batch results", style = MaterialTheme.typography.titleSmall)
                batchResults.forEach { (source, translated) ->
                    Text(source, style = MaterialTheme.typography.labelSmall)
                    Text(translated, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                "First use downloads the INT8 model for the selected direction " +
                    "(about 234 MB indic→en, 282 MB en→indic) from Hugging Face. " +
                    "Later runs are fully offline.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun ModelStatus(state: Map<io.github.dsyphr.translation.TranslationDirection, ModelDownloadState>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Models", style = MaterialTheme.typography.titleSmall)
        state.forEach { (direction, downloadState) ->
            when (downloadState) {
                is ModelDownloadState.Downloading -> {
                    val total = downloadState.totalBytes.coerceAtLeast(1)
                    val fraction = (downloadState.downloadedBytes.toFloat() / total).coerceIn(0f, 1f)
                    Text(
                        "${direction.id}: ${formatMb(downloadState.downloadedBytes)} / " +
                            formatMb(downloadState.totalBytes),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is ModelDownloadState.Failed -> Text(
                    "${direction.id}: ${downloadState.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )

                ModelDownloadState.NotDownloaded -> Text(
                    "${direction.id}: not downloaded",
                    style = MaterialTheme.typography.bodySmall,
                )

                ModelDownloadState.Loading -> Text(
                    "${direction.id}: loading engine…",
                    style = MaterialTheme.typography.bodySmall,
                )

                ModelDownloadState.Ready -> Text(
                    "${direction.id}: ready",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun formatMb(bytes: Long): String = "%.1f MB".format(bytes / (1024.0 * 1024.0))

@Composable
private fun LanguagePicker(
    label: String,
    selected: TranslationLanguage,
    onSelect: (TranslationLanguage) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall)
        TextButton(onClick = { expanded = true }) {
            Text(selected.label)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            TranslationLanguage.entries.forEach { language ->
                DropdownMenuItem(
                    text = { Text(language.label) },
                    onClick = {
                        onSelect(language)
                        expanded = false
                    },
                )
            }
        }
    }
}
