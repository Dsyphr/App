package io.github.dsyphr.screens.chat.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.dsyphr.R
import io.github.dsyphr.dataClasses.MessageItem
import io.github.dsyphr.dataClasses.User
import io.github.dsyphr.ui.components.StatusTicks
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun MessageCard(messageItem: MessageItem, secondUser: User, modifier: Modifier = Modifier) {
    var translatedOrOriginal by remember {
        mutableStateOf(messageItem.sender.username == secondUser.username)
    }
    val isMine = messageItem.sender.uid != secondUser.uid
    val canToggle = messageItem.message != messageItem.originalMessage
    val stateLabel = buildString {
        when {
            isMine && messageItem.read -> append("Your message, read")

            isMine -> append("Your message, sent")

            canToggle && translatedOrOriginal ->
                append("Message from ${messageItem.sender.username}, translated")

            else -> append("Message from ${messageItem.sender.username}, original")
        }
        if (!isMine && canToggle && translatedOrOriginal) {
            if (messageItem.transliterated) {
                append(", romanized input, accuracy may vary")
            }
            if (messageItem.lowConfidence) {
                append(", low-confidence translation")
            }
        }
    }
    val toggleLabel = if (translatedOrOriginal) "Show original text" else "Show translated text"
    val interaction = if (canToggle) {
        Modifier
            .pointerInput(canToggle) {
                detectTapGestures(
                    onLongPress = { translatedOrOriginal = !translatedOrOriginal },
                )
            }
            .semantics {
                stateDescription = stateLabel
                onLongClick(label = toggleLabel) {
                    translatedOrOriginal = !translatedOrOriginal
                    true
                }
            }
    } else {
        Modifier.semantics { stateDescription = stateLabel }
    }
    val shape = if (isMine) {
        RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp)
    } else {
        RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DsyphrSpacing.xl, vertical = 3.dp),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(shape)
                .animateContentSize()
                .then(
                    if (isMine) {
                        Modifier.background(
                            Brush.horizontalGradient(DsyphrColors.OwnBubbleGradient),
                        )
                    } else {
                        Modifier
                            .background(DsyphrColors.SurfaceRaised)
                            .border(1.dp, DsyphrColors.Border, shape)
                    },
                )
                .then(interaction)
                .padding(horizontal = DsyphrSpacing.lg, vertical = DsyphrSpacing.md),
        ) {
            Text(
                text = if (translatedOrOriginal) {
                    messageItem.message
                } else {
                    messageItem.originalMessage
                },
                style = MaterialTheme.typography.bodyLarge,
                color = if (isMine) DsyphrColors.OnOwnBubble else DsyphrColors.TextPrimary,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
        ) {
            Text(
                customLocaleDateFormat(messageItem.seconds ?: 0),
                style = MaterialTheme.typography.labelSmall,
                color = DsyphrColors.TextMuted,
            )
            if (!isMine && translatedOrOriginal && messageItem.lowConfidence) {
                Text(
                    "Check translation",
                    style = MaterialTheme.typography.labelSmall,
                    color = DsyphrColors.Danger,
                )
            }
            if (isMine) {
                StatusTicks(isRead = messageItem.read)
            }
        }
        if (!isMine && canToggle) {
            if (translatedOrOriginal && messageItem.transliterated) {
                Text(
                    stringResource(R.string.chat_transliterated_disclaimer),
                    style = MaterialTheme.typography.labelSmall,
                    color = DsyphrColors.TextMuted,
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 1.dp),
                )
            }
            InlineAction(
                text = stringResource(
                    if (translatedOrOriginal) {
                        R.string.chat_view_original
                    } else {
                        R.string.chat_view_translation
                    },
                ),
                onClick = { translatedOrOriginal = !translatedOrOriginal },
            )
        }
    }
}

@Composable
private fun InlineAction(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = DsyphrColors.Primary,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(role = Role.Button, onClickLabel = text, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 2.dp),
    )
}

fun customLocaleDateFormat(timestamp: Long): String {
    val time = Instant.ofEpochSecond(timestamp).atZone(ZoneId.systemDefault()).toLocalDateTime()
    return time.format(
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(Locale.getDefault()),
    )
}
