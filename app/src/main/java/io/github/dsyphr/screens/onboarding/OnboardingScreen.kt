package io.github.dsyphr.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.dsyphr.components.LegalFooter
import io.github.dsyphr.ui.components.AuthBackground
import io.github.dsyphr.ui.components.DsyphrBrand
import io.github.dsyphr.ui.components.PrimaryButton
import io.github.dsyphr.ui.components.SurfaceCard
import io.github.dsyphr.ui.theme.DsyphrColors
import io.github.dsyphr.ui.theme.DsyphrSpacing

@Composable
fun OnboardingScreen(onComplete: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var ageConfirmed by rememberSaveable { mutableStateOf(false) }
    var termsAccepted by rememberSaveable { mutableStateOf(false) }

    AuthBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DsyphrSpacing.xxl, vertical = DsyphrSpacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (step == 1) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = { step = 0 }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = DsyphrColors.TextPrimary,
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(8.dp))
            }

            DsyphrBrand()
            Spacer(Modifier.height(DsyphrSpacing.xl))

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 10 })
                        .togetherWith(
                            fadeOut(tween(140)) + slideOutHorizontally(tween(220)) { -it / 10 }
                        )
                },
                label = "onboarding-step",
            ) { current ->
                if (current == 0) {
                    WelcomeStep(onContinue = { step = 1 })
                } else {
                    AgeStep(
                        ageConfirmed = ageConfirmed,
                        termsAccepted = termsAccepted,
                        onAgeChange = { ageConfirmed = it },
                        onTermsChange = { termsAccepted = it },
                        onContinue = onComplete,
                    )
                }
            }

            Spacer(Modifier.height(DsyphrSpacing.lg))
            StepDots(step)
        }
    }
}

@Composable
private fun WelcomeStep(onContinue: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Chat across languages.",
            style = MaterialTheme.typography.headlineLarge,
            color = DsyphrColors.TextPrimary,
        )
        Text(
            "Read in yours.",
            style = MaterialTheme.typography.headlineLarge,
            color = DsyphrColors.Primary,
        )
        Spacer(Modifier.height(DsyphrSpacing.md))
        Text(
            "Write in the language you know. Every message arrives in the language you chose — translated on your phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = DsyphrColors.TextSecondary,
        )

        Spacer(Modifier.height(DsyphrSpacing.xl))
        TranslationCard()
        Spacer(Modifier.height(DsyphrSpacing.xl))

        FeatureRow(
            icon = Icons.Outlined.Translate,
            title = "On-device translation",
            body = "Messages are translated on your phone, not a server.",
        )
        Spacer(Modifier.height(DsyphrSpacing.lg))
        FeatureRow(
            icon = Icons.Outlined.Language,
            title = "Your language, your view",
            body = "21 Indic languages plus English. Change it anytime in Settings.",
        )
        Spacer(Modifier.height(DsyphrSpacing.lg))
        FeatureRow(
            icon = Icons.Outlined.Lock,
            title = "Private by design",
            body = "No ads, no analytics, no tracking.",
        )

        Spacer(Modifier.height(DsyphrSpacing.xxl))
        PrimaryButton(
            text = "Continue",
            onClick = onContinue,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AgeStep(
    ageConfirmed: Boolean,
    termsAccepted: Boolean,
    onAgeChange: (Boolean) -> Unit,
    onTermsChange: (Boolean) -> Unit,
    onContinue: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Before you sign in",
            style = MaterialTheme.typography.headlineSmall,
            color = DsyphrColors.TextPrimary,
        )
        Spacer(Modifier.height(DsyphrSpacing.sm))
        Text(
            "Dsyphr is a beta for adults. Please confirm you are 18 or older.",
            style = MaterialTheme.typography.bodyMedium,
            color = DsyphrColors.TextSecondary,
        )

        Spacer(Modifier.height(DsyphrSpacing.xl))
        SurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = ageConfirmed,
                        role = Role.Checkbox,
                        onValueChange = onAgeChange,
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = ageConfirmed,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(
                        checkedColor = DsyphrColors.Primary,
                        uncheckedColor = DsyphrColors.TextSecondary,
                    ),
                )
                Spacer(Modifier.width(DsyphrSpacing.sm))
                Column {
                    Text(
                        "I am 18 or older",
                        style = MaterialTheme.typography.titleSmall,
                        color = DsyphrColors.TextPrimary,
                    )
                    Text(
                        "Dsyphr is not intended for children.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DsyphrColors.TextMuted,
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = DsyphrSpacing.sm),
                color = DsyphrColors.Border,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = termsAccepted,
                        role = Role.Checkbox,
                        onValueChange = onTermsChange,
                    )
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = termsAccepted,
                    onCheckedChange = null,
                    colors = CheckboxDefaults.colors(
                        checkedColor = DsyphrColors.Primary,
                        uncheckedColor = DsyphrColors.TextSecondary,
                    ),
                )
                Spacer(Modifier.width(DsyphrSpacing.sm))
                Column {
                    Text(
                        "I accept the Terms and Privacy Policy",
                        style = MaterialTheme.typography.titleSmall,
                        color = DsyphrColors.TextPrimary,
                    )
                    Text(
                        "You must accept both to continue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DsyphrColors.TextMuted,
                    )
                }
            }
        }

        Spacer(Modifier.height(DsyphrSpacing.sm))
        LegalFooter()

        Spacer(Modifier.height(DsyphrSpacing.md))
        PrimaryButton(
            text = "Continue to sign in",
            onClick = onContinue,
            enabled = ageConfirmed && termsAccepted,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(DsyphrSpacing.md))
        Text(
            "Google verifies your email address. Dsyphr does not read your Gmail, contacts or files.",
            style = MaterialTheme.typography.bodySmall,
            color = DsyphrColors.TextSecondary,
        )
    }
}

@Composable
private fun TranslationCard() {
    SurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("മലയാളം", style = MaterialTheme.typography.labelSmall, color = DsyphrColors.TextMuted)
            Text("→", style = MaterialTheme.typography.labelSmall, color = DsyphrColors.TextMuted)
            Text("हिन्दी", style = MaterialTheme.typography.labelSmall, color = DsyphrColors.TextMuted)
        }
        Spacer(Modifier.height(DsyphrSpacing.md))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(DsyphrColors.SurfaceRaised)
                .padding(horizontal = DsyphrSpacing.md, vertical = DsyphrSpacing.sm),
        ) {
            Text(
                "നമസ്കാരം! സുഖമാണോ?",
                style = MaterialTheme.typography.bodyMedium,
                color = DsyphrColors.TextPrimary,
            )
        }
        Spacer(Modifier.height(DsyphrSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(DsyphrColors.OwnBubbleGradient))
                    .padding(horizontal = DsyphrSpacing.md, vertical = DsyphrSpacing.sm),
            ) {
                Text(
                    "नमस्ते! मैं ठीक हूँ।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DsyphrColors.OnOwnBubble,
                )
            }
        }
        Spacer(Modifier.height(DsyphrSpacing.sm))
        Text(
            "Translated on this phone",
            style = MaterialTheme.typography.bodySmall,
            color = DsyphrColors.TextSecondary,
        )
    }
}

@Composable
private fun FeatureRow(
    icon: ImageVector,
    title: String,
    body: String,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(DsyphrColors.Primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = DsyphrColors.Primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(DsyphrSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = DsyphrColors.TextPrimary,
            )
            Text(
                body,
                style = MaterialTheme.typography.bodySmall,
                color = DsyphrColors.TextSecondary,
            )
        }
    }
}

@Composable
private fun StepDots(step: Int) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(2) { index ->
            Box(
                modifier = Modifier
                    .size(if (index == step) 8.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        if (index == step) DsyphrColors.Primary else DsyphrColors.Border
                    ),
            )
        }
    }
}
