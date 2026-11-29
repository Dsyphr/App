package io.github.dsyphr.screens.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.dsyphr.data.model.ChatMessage
import io.github.dsyphr.enums.ReadStatus
import io.github.dsyphr.screens.chat.components.customLocaleDateFormat
import io.github.dsyphr.ui.components.Avatar
import io.github.dsyphr.ui.components.StatusTicks
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrShapes
import io.github.dsyphr.ui.theme.DsyphrSpacing

@Composable
fun ContactListItem(
    modifier: Modifier,
    name: String = "Default Contact",
    last: ChatMessage?,
    readStatus: Enum<ReadStatus> = ReadStatus.RECEIVED,
    unread: Boolean = false,
) {
    val timestamp = last?.createdAt?.let { it / 1000 }
    val ownMessage = readStatus == ReadStatus.SENT || readStatus == ReadStatus.READ
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DsyphrSpacing.xl, vertical = DsyphrSpacing.xs)
            .clip(DsyphrShapes.large)
            .background(DsyphrColors.Surface)
            .border(1.dp, DsyphrColors.Border, DsyphrShapes.large)
            .padding(DsyphrSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsyphrSpacing.md),
    ) {
        Avatar(name, size = 52.dp)
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                    color = DsyphrColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (unread) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(DsyphrColors.Coral)
                            .semantics { contentDescription = "Unread message" },
                    )
                    Spacer(Modifier.width(6.dp))
                }
                if (timestamp != null) {
                    Text(
                        customLocaleDateFormat(timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = DsyphrColors.TextMuted,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    last?.body.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = DsyphrColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (ownMessage) {
                    StatusTicks(isRead = readStatus == ReadStatus.READ)
                }
            }
        }
    }
}
