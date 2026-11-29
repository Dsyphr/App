package io.github.dsyphr.ui.theme

import androidx.compose.ui.graphics.Color

/** Dsyphr "Quiet Signal" palette. */
object DsyphrColors {
    val Canvas = Color(0xFF09070D)
    val Surface = Color(0xFF14101D)
    val SurfaceRaised = Color(0xFF1C1628)
    val Border = Color(0xFF2E2540)
    val ControlOutline = Color(0xFF6F6386)

    val Violet = Color(0xFFA855F7)
    val Fuchsia = Color(0xFFD946EF)
    val Primary = Color(0xFFE879F9)
    val Coral = Color(0xFFFB7185)

    val TextPrimary = Color(0xFFF7F2FF)
    val TextSecondary = Color(0xFFB9AECF)
    val TextMuted = Color(0xFF948BA8)
    val Danger = Color(0xFFF43F5E)
    val Success = Color(0xFF34D399)

    val BrandGradient = listOf(Violet, Fuchsia)

    /** Deeper bubble gradient with white text: 5.4–6.0:1 contrast. */
    val OwnBubbleGradient = listOf(Color(0xFF7C3AED), Color(0xFFA21CAF))
    val OnOwnBubble = Color(0xFFFFF7FF)
}
