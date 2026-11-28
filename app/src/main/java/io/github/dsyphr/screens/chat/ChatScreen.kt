package io.github.dsyphr.screens.chat

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.ValueEventListener
import io.github.dsyphr.TranslationManager
import io.github.dsyphr.dataClasses.DatabaseMessageItem
import io.github.dsyphr.dataClasses.MessageItem
import io.github.dsyphr.dataClasses.User
import io.github.dsyphr.screens.chat.components.MessageCard
import io.github.dsyphr.translation.android.ModelDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

enum class AppLanguage {
    HINDI, BENGALI, ENGLISH
}

fun generateChatId(uid1: String, uid2: String): String {
    return if (uid1 < uid2) "${uid1}_${uid2}" else "${uid2}_${uid1}"
}

val current_userID = FirebaseAuth.getInstance().currentUser?.uid.toString()

private suspend fun loadChatMessages(
    snapshot: DataSnapshot,
    fallbackSenderId: String,
): List<MessageItem> = withContext(Dispatchers.IO) {
    val parsed = snapshot.children.mapNotNull { message ->
        runCatching {
            val senderId = message.child("senderID").value?.toString() ?: fallbackSenderId
            val text = message.child("message").value?.toString() ?: return@runCatching null
            val engText = message.child("engMessage").value?.toString()?.takeIf { it != "null" }
            val seconds = message.child("timestamp").child("seconds").value as? Long ?: 0L
            Triple(senderId, text, engText) to seconds
        }.getOrNull()
    }

    // Resolve each distinct sender once, concurrently, instead of one serial
    // database read per message.
    val usernames = parsed.map { it.first.first }.toSet()
        .map { senderId ->
            async {
                senderId to (runCatching {
                    FirebaseDatabase.getInstance().reference.child("users").child(senderId)
                        .child("username").get().await().value?.toString()
                }.getOrNull() ?: "Unknown")
            }
        }
        .awaitAll()
        .toMap()

    parsed.map { (triple, seconds) ->
        val (senderId, text, engText) = triple
        MessageItem(
            message = engText ?: text,
            sender = User(usernames[senderId] ?: "Unknown", uid = senderId),
            seconds = seconds,
            originalMessage = text,
            pivotMessage = engText,
        )
    }.sortedByDescending { it.seconds }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(modifier: Modifier = Modifier, secondUser: User, onBack: () -> Unit = {}) {
    val currentChatId = generateChatId(current_userID, secondUser.uid)
    val database = FirebaseDatabase.getInstance().reference.child("chats").child(currentChatId).child("messages")
    val context = LocalContext.current
    val translationManager = remember { TranslationManager.getInstance(context) }
    val scope = rememberCoroutineScope()

    val rawItems = remember { mutableStateListOf<MessageItem>() }
    val displayItems = remember { mutableStateListOf<MessageItem>() }
    var currentLanguage by remember { mutableStateOf(AppLanguage.HINDI) }
    var showLanguageMenu by remember { mutableStateOf(false) }

    val batchProgress by translationManager.batchProgressFlow().collectAsState()
    val modelState by translationManager.modelState().collectAsState()
    val activeDownload = modelState.values
        .filterIsInstance<ModelDownloadState.Downloading>()
        .maxByOrNull { it.totalBytes }
    val modelLoading = modelState.values.any { it is ModelDownloadState.Loading }

    // One listener per chat. Removing it on dispose avoids the old leak where
    // every language toggle added another listener.
    DisposableEffect(currentChatId) {
        val listener = object : ValueEventListener {
            override fun onDataChange(dataSnapshot: DataSnapshot) {
                scope.launch {
                    val items = loadChatMessages(dataSnapshot, "Unknown")
                    rawItems.clear()
                    rawItems.addAll(items)
                    // Keep already-translated rows stable; only new messages
                    // start with their original text.
                    val previous = displayItems.associateBy {
                        Triple(it.originalMessage, it.seconds, it.sender.uid)
                    }
                    displayItems.clear()
                    displayItems.addAll(
                        items.map { item ->
                            val prior = previous[Triple(item.originalMessage, item.seconds, item.sender.uid)]
                            item.copy(message = prior?.message ?: item.originalMessage)
                        }
                    )
                }
            }

            override fun onCancelled(databaseError: DatabaseError) {
                Toast.makeText(context, "Failed to load messages", Toast.LENGTH_SHORT).show()
            }
        }
        database.addValueEventListener(listener)
        onDispose { database.removeEventListener(listener) }
    }

    // Translate only the pivots, sequentially, off the main thread.  The chat
    // list is already visible with original text while this runs.
    LaunchedEffect(rawItems.toList(), currentLanguage) {
        val snapshot = rawItems.toList()
        if (snapshot.isEmpty()) return@LaunchedEffect

        if (currentLanguage == AppLanguage.ENGLISH) {
            displayItems.clear()
            displayItems.addAll(
                snapshot.map { it.copy(message = it.pivotMessage ?: it.originalMessage) }
            )
            return@LaunchedEffect
        }

        val requestIndices = ArrayList<Int>()
        val requestTexts = ArrayList<String>()
        snapshot.forEachIndexed { index, item ->
            val pivot = item.pivotMessage
            if (!pivot.isNullOrBlank()) {
                requestIndices += index
                requestTexts += pivot
            }
        }
        if (requestTexts.isEmpty()) return@LaunchedEffect

        val results = translationManager.translateBatch(
            texts = requestTexts,
            from = AppLanguage.ENGLISH,
            to = currentLanguage,
        )

        val updated = snapshot.toMutableList()
        results.forEachIndexed { i, result ->
            result.onSuccess { translated ->
                val index = requestIndices[i]
                updated[index] = updated[index].copy(message = translated)
            }
        }
        displayItems.clear()
        displayItems.addAll(updated)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = secondUser.profileImg,
                            contentDescription = secondUser.username,
                            Modifier.size(40.dp)
                        )
                        Text(
                            text = secondUser.username,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { onBack() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    // Language toggle button
                    TextButton(
                        onClick = { showLanguageMenu = true },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Text(
                            text = when (currentLanguage) {
                                AppLanguage.HINDI -> "हिं"
                                AppLanguage.BENGALI -> "বাং"
                                AppLanguage.ENGLISH -> "En"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    DropdownMenu(
                        expanded = showLanguageMenu,
                        onDismissRequest = { showLanguageMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("हिन्दी (Hindi)") },
                            onClick = {
                                currentLanguage = AppLanguage.HINDI
                                showLanguageMenu = false
                            },
                            leadingIcon = {
                                if (currentLanguage == AppLanguage.HINDI) {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("English") },
                            onClick = {
                                currentLanguage = AppLanguage.ENGLISH
                                showLanguageMenu = false
                            },
                            leadingIcon = {
                                if (currentLanguage == AppLanguage.ENGLISH) {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("বাংলা (Bengali)") },
                            onClick = {
                                currentLanguage = AppLanguage.BENGALI
                                showLanguageMenu = false
                            },
                            leadingIcon = {
                                if (currentLanguage == AppLanguage.BENGALI) {
                                    Icon(Icons.Default.Check, contentDescription = null)
                                }
                            }
                        )
                    }

                    IconButton(onClick = {}) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "options"
                        )
                    }
                },
            )
        },
        bottomBar = {
            BasicChatInput(
                currentChatId = currentChatId,
                currentLanguage = currentLanguage
            )
        },
        modifier = modifier.navigationBarsPadding()
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize()) {
            if (activeDownload != null) {
                val total = activeDownload.totalBytes.coerceAtLeast(1)
                Text(
                    "Preparing translation model… " +
                        "${activeDownload.downloadedBytes / (1024 * 1024)} / " +
                        "${activeDownload.totalBytes / (1024 * 1024)} MB",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                LinearProgressIndicator(
                    progress = {
                        (activeDownload.downloadedBytes.toFloat() / total).coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (modelLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    "Loading translation engine…",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else if (batchProgress.active) {
                LinearProgressIndicator(
                    progress = { batchProgress.fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                reverseLayout = true,
                contentPadding = innerPadding
            ) {
                items(displayItems) { messageItem ->
                    MessageCard(messageItem, secondUser)
                }
            }
        }
    }
}

@Composable
fun BasicChatInput(
    modifier: Modifier = Modifier,
    currentChatId: String,
    currentLanguage: AppLanguage
) {
    val context = LocalContext.current
    val translationManager = remember { TranslationManager.getInstance(context) }
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    val database = FirebaseDatabase.getInstance().reference.child("chats").child(currentChatId).child("messages")
    var sending by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 15.dp, horizontal = 15.dp)
    ) {
        OutlinedTextField(
            shape = MaterialTheme.shapes.extraLarge,
            value = message,
            onValueChange = { newMessage: String -> message = newMessage },
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(
                    when (currentLanguage) {
                        AppLanguage.HINDI -> "संदेश लिखें..."
                        AppLanguage.BENGALI -> "বার্তা লিখুন..."
                        AppLanguage.ENGLISH -> "Send a message"
                    }
                )
            },
        )

        FilledIconButton(
            onClick = {
                val text = message.trim()
                if (text.isEmpty()) return@FilledIconButton

                sending = true
                val sentLanguage = currentLanguage
                val pending = DatabaseMessageItem(
                    message = text,
                    senderID = current_userID,
                    timestamp = Timestamp.now(),
                    engMessage = if (sentLanguage == AppLanguage.ENGLISH) text else null,
                )
                val messageRef = database.push()

                scope.launch {
                    try {
                        FirebaseDatabase.getInstance().reference.child("chats").child(currentChatId)
                            .child("lastmessage").setValue(pending).await()
                        messageRef.setValue(pending).await()

                        message = ""
                        sending = false

                        // The English pivot is computed after the message is
                        // already delivered; the sender never waits on the model.
                        if (sentLanguage != AppLanguage.ENGLISH) {
                            scope.launch {
                                val english = when (sentLanguage) {
                                    AppLanguage.HINDI ->
                                        translationManager.translateHindiToEnglish(text)

                                    AppLanguage.BENGALI ->
                                        translationManager.translateBengaliToEnglish(text)

                                    AppLanguage.ENGLISH -> Result.success(text)
                                }.getOrNull()

                                if (!english.isNullOrBlank()) {
                                    runCatching {
                                        messageRef.child("engMessage").setValue(english).await()
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        Toast.makeText(context, "Failed to send message", Toast.LENGTH_SHORT).show()
                    } finally {
                        sending = false
                    }
                }
            },
            modifier = Modifier
                .padding(start = 10.dp)
                .size(50.dp),
            shape = MaterialTheme.shapes.extraLarge,
            enabled = !sending
        ) {
            if (sending) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(
                    Icons.AutoMirrored.Filled.Send,
                    contentDescription = "send",
                    modifier = modifier
                )
            }
        }
    }
}
