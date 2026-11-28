package io.github.dsyphr.screens.chat.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.dsyphr.dataClasses.MessageItem
import io.github.dsyphr.dataClasses.User
import io.github.dsyphr.ui.components.StatusTicks
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun MessageCard(
    messageItem: MessageItem,
    secondUser: User,
    modifier: Modifier = Modifier,
) {
    var translatedOrOriginal by remember {
        mutableStateOf(messageItem.sender.username == secondUser.username)
    }
    val isMine = messageItem.sender.uid != secondUser.uid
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
                            Brush.horizontalGradient(DsyphrColors.OwnBubbleGradient)
                        )
                    } else {
                        Modifier
                            .background(DsyphrColors.SurfaceRaised)
                            .border(1.dp, DsyphrColors.Border, shape)
                    }
                )
                .combinedClickable(
                    onClick = {},
                    onLongClickLabel = "Show original text",
                    onLongClick = { translatedOrOriginal = !translatedOrOriginal },
                )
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
            if (isMine) {
                StatusTicks(isRead = messageItem.read)
            }
        }
    }
}

fun customLocaleDateFormat(timestamp: Long): String {
    val time = Instant.ofEpochSecond(timestamp).atZone(ZoneId.systemDefault()).toLocalDateTime()
    return time.format(DateTimeFormatter.ofPattern("hh:mm"))
}
