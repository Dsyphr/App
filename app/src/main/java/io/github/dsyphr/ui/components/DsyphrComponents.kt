package io.github.dsyphr.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrShapes
import io.github.dsyphr.ui.theme.DsyphrSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsyphrTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = DsyphrColors.Canvas,
            titleContentColor = DsyphrColors.TextPrimary,
            navigationIconContentColor = DsyphrColors.TextPrimary,
            actionIconContentColor = DsyphrColors.TextPrimary,
        ),
    )
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val shape = DsyphrShapes.large
    val brush: Brush = if (enabled) {
        Brush.horizontalGradient(DsyphrColors.BrandGradient)
    } else {
        SolidColor(DsyphrColors.SurfaceRaised)
    }
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = DsyphrColors.OnBrand,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = DsyphrColors.TextMuted,
        ),
        contentPadding = PaddingValues(horizontal = DsyphrSpacing.xl, vertical = 14.dp),
        modifier = modifier
            .heightIn(min = 52.dp)
            .background(brush, shape),
    ) {
        AnimatedContent(
            targetState = loading,
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
            label = "primary-button-content",
        ) { isLoading ->
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = DsyphrColors.TextMuted,
                )
            } else {
                Text(text, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = DsyphrShapes.large,
        border = ButtonDefaults.outlinedButtonBorder(enabled).copy(
            brush = SolidColor(DsyphrColors.Border),
        ),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = DsyphrColors.TextPrimary,
            disabledContentColor = DsyphrColors.TextMuted,
        ),
        contentPadding = PaddingValues(horizontal = DsyphrSpacing.xl, vertical = 14.dp),
        modifier = modifier.heightIn(min = 52.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun DsyphrTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        enabled = enabled,
        isError = isError,
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        supportingText = supportingText,
        shape = DsyphrShapes.medium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = DsyphrColors.Primary,
            unfocusedBorderColor = DsyphrColors.ControlOutline,
            disabledBorderColor = DsyphrColors.ControlOutline,
            errorBorderColor = DsyphrColors.Danger,
            focusedContainerColor = DsyphrColors.Surface,
            unfocusedContainerColor = DsyphrColors.Surface,
            disabledContainerColor = DsyphrColors.Surface,
            errorContainerColor = DsyphrColors.Surface,
            focusedTextColor = DsyphrColors.TextPrimary,
            unfocusedTextColor = DsyphrColors.TextPrimary,
            disabledTextColor = DsyphrColors.TextMuted,
            cursorColor = DsyphrColors.Primary,
            focusedLabelColor = DsyphrColors.Primary,
            unfocusedLabelColor = DsyphrColors.TextMuted,
            errorLabelColor = DsyphrColors.Danger,
            focusedPlaceholderColor = DsyphrColors.TextMuted,
            unfocusedPlaceholderColor = DsyphrColors.TextMuted,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun SurfaceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = DsyphrShapes.large
    Column(
        modifier = modifier
            .clip(shape)
            .background(DsyphrColors.Surface)
            .border(1.dp, DsyphrColors.Border, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(DsyphrSpacing.lg),
        content = content,
    )
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = DsyphrColors.TextMuted,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(
            start = DsyphrSpacing.xl,
            end = DsyphrSpacing.xl,
            top = DsyphrSpacing.xxl,
            bottom = DsyphrSpacing.sm,
        ),
    )
}

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    selected: Boolean? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .semantics {
                if (selected != null) this.selected = selected
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .padding(horizontal = DsyphrSpacing.xl, vertical = DsyphrSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DsyphrSpacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = DsyphrColors.TextPrimary)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = DsyphrColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun Chevron() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = DsyphrColors.TextMuted,
        modifier = Modifier.size(20.dp),
    )
}

@Composable
fun Avatar(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(DsyphrColors.BrandGradient)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
            .clip(CircleShape)
            .background(DsyphrColors.Coral)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun StatusTicks(isRead: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = if (isRead) Icons.Filled.DoneAll else Icons.Filled.Done,
            contentDescription = null,
            tint = if (isRead) DsyphrColors.Success else DsyphrColors.TextMuted,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = if (isRead) "Read" else "Sent",
            style = MaterialTheme.typography.labelSmall,
            color = DsyphrColors.TextMuted,
        )
    }
}

@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    action: @Composable (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(DsyphrSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DsyphrSpacing.sm),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = DsyphrColors.TextMuted, modifier = Modifier.size(40.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, color = DsyphrColors.TextPrimary)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = DsyphrColors.TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        action?.invoke()
    }
}

@Composable
fun LoadingState(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(DsyphrSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = DsyphrColors.Primary, strokeWidth = 2.dp)
        Spacer(Modifier.height(DsyphrSpacing.md))
        Text(message, style = MaterialTheme.typography.bodySmall, color = DsyphrColors.TextSecondary)
    }
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .fillMaxWidth()
            .clip(DsyphrShapes.medium)
            .background(DsyphrColors.Danger.copy(alpha = 0.12f))
            .border(1.dp, DsyphrColors.Danger.copy(alpha = 0.35f), DsyphrShapes.medium)
            .padding(DsyphrSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = DsyphrColors.TextPrimary,
        )
    }
}

@Composable
fun DsyphrDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: ImageVector? = null,
    iconTint: Color = DsyphrColors.Primary,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 420.dp)
                .imePadding()
                .clip(DsyphrShapes.extraLarge)
                .background(DsyphrColors.SurfaceRaised)
                .border(
                    1.dp,
                    DsyphrColors.ControlOutline.copy(alpha = 0.55f),
                    DsyphrShapes.extraLarge,
                )
                .padding(DsyphrSpacing.xl),
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.height(DsyphrSpacing.md))
            }
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = DsyphrColors.TextPrimary,
            )
            Spacer(Modifier.height(DsyphrSpacing.md))
            Column(content = content)
            Spacer(Modifier.height(DsyphrSpacing.xl))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dismissButton?.invoke()
                if (dismissButton != null) {
                    Spacer(Modifier.width(DsyphrSpacing.sm))
                }
                confirmButton()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DsyphrBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = DsyphrColors.SurfaceRaised,
        contentColor = DsyphrColors.TextPrimary,
        shape = DsyphrShapes.extraLarge,
        dragHandle = { BottomSheetDefaults.DragHandle(color = DsyphrColors.Border) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = DsyphrSpacing.xxl),
            content = content,
        )
    }
}
