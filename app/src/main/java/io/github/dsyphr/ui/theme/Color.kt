package io.github.dsyphr.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class DsyphrPalette(
    val canvas: Color,
    val canvasAlt: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val border: Color,
    val controlOutline: Color,
    val primary: Color,
    val onPrimary: Color,
    val onBrand: Color,
    val coral: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val danger: Color,
    val success: Color,
    val wordmarkGradient: List<Color>,
)

val DarkDsyphrPalette = DsyphrPalette(
    canvas = Color(0xFF09070D),
    canvasAlt = Color(0xFF130C1D),
    surface = Color(0xFF14101D),
    surfaceRaised = Color(0xFF1C1628),
    border = Color(0xFF2E2540),
    controlOutline = Color(0xFF6F6386),
    primary = Color(0xFFE879F9),
    onPrimary = Color(0xFF21052F),
    onBrand = Color(0xFF21052F),
    coral = Color(0xFFFB7185),
    textPrimary = Color(0xFFF7F2FF),
    textSecondary = Color(0xFFB9AECF),
    textMuted = Color(0xFF948BA8),
    danger = Color(0xFFF43F5E),
    success = Color(0xFF34D399),
    wordmarkGradient = listOf(Color(0xFFF45DFF), Color(0xFFC084FC)),
)

val LightDsyphrPalette = DsyphrPalette(
    canvas = Color(0xFFFBF8FF),
    canvasAlt = Color(0xFFF3ECFA),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFF7F2FF),
    border = Color(0xFFE4D8F2),
    controlOutline = Color(0xFF8B7AA6),
    primary = Color(0xFF7E22CE),
    onPrimary = Color(0xFFFFFFFF),
    onBrand = Color(0xFF21052F),
    coral = Color(0xFFBE123C),
    textPrimary = Color(0xFF1C1522),
    textSecondary = Color(0xFF5F5470),
    textMuted = Color(0xFF746784),
    danger = Color(0xFFBE123C),
    success = Color(0xFF047857),
    wordmarkGradient = listOf(Color(0xFF7E22CE), Color(0xFFA21CAF)),
)

val LocalDsyphrPalette = staticCompositionLocalOf { DarkDsyphrPalette }

/**
 * Theme-aware semantic colors. Existing call sites read these properties from
 * composables; the palette behind them switches with the theme.
 */
object DsyphrColors {
    val Canvas: Color @Composable get() = LocalDsyphrPalette.current.canvas
    val CanvasAlt: Color @Composable get() = LocalDsyphrPalette.current.canvasAlt
    val Surface: Color @Composable get() = LocalDsyphrPalette.current.surface
    val SurfaceRaised: Color @Composable get() = LocalDsyphrPalette.current.surfaceRaised
    val Border: Color @Composable get() = LocalDsyphrPalette.current.border
    val ControlOutline: Color @Composable get() = LocalDsyphrPalette.current.controlOutline
    val Primary: Color @Composable get() = LocalDsyphrPalette.current.primary
    val OnPrimary: Color @Composable get() = LocalDsyphrPalette.current.onPrimary
    val OnBrand: Color @Composable get() = LocalDsyphrPalette.current.onBrand
    val Coral: Color @Composable get() = LocalDsyphrPalette.current.coral
    val TextPrimary: Color @Composable get() = LocalDsyphrPalette.current.textPrimary
    val TextSecondary: Color @Composable get() = LocalDsyphrPalette.current.textSecondary
    val TextMuted: Color @Composable get() = LocalDsyphrPalette.current.textMuted
    val Danger: Color @Composable get() = LocalDsyphrPalette.current.danger
    val Success: Color @Composable get() = LocalDsyphrPalette.current.success
    val WordmarkGradient: List<Color> @Composable get() = LocalDsyphrPalette.current.wordmarkGradient

    // Brand constants stay stable in both themes.
    val Violet = Color(0xFFA855F7)
    val Fuchsia = Color(0xFFD946EF)
    val BrandGradient = listOf(Violet, Fuchsia)
    val OwnBubbleGradient = listOf(Color(0xFF7C3AED), Color(0xFFA21CAF))
    val OnOwnBubble = Color(0xFFFFF7FF)
}
