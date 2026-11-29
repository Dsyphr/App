package io.github.dsyphr.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = DsyphrColors.Primary,
    onPrimary = Color(0xFF21052F),
    primaryContainer = Color(0xFF4C1D95),
    onPrimaryContainer = Color(0xFFF5D0FE),
    secondary = DsyphrColors.Coral,
    onSecondary = Color(0xFF3B0710),
    tertiary = DsyphrColors.Violet,
    background = DsyphrColors.Canvas,
    onBackground = DsyphrColors.TextPrimary,
    surface = DsyphrColors.Surface,
    onSurface = DsyphrColors.TextPrimary,
    surfaceVariant = DsyphrColors.SurfaceRaised,
    onSurfaceVariant = DsyphrColors.TextSecondary,
    outline = DsyphrColors.ControlOutline,
    outlineVariant = DsyphrColors.Border,
    error = DsyphrColors.Danger,
    onError = Color.White,
    errorContainer = Color(0xFF4C0519),
    onErrorContainer = Color(0xFFFFE4E6),
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF7E22CE),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3E8FF),
    onPrimaryContainer = Color(0xFF3B0764),
    secondary = Color(0xFFBE123C),
    tertiary = Color(0xFF9333EA),
    background = Color(0xFFFBF7FF),
    onBackground = Color(0xFF1C1522),
    surface = Color.White,
    onSurface = Color(0xFF1C1522),
    surfaceVariant = Color(0xFFF3ECFA),
    onSurfaceVariant = Color(0xFF5F5470),
    outline = Color(0xFFD8CCE8),
    error = Color(0xFFBE123C),
)

/**
 * Dark-only for now. The light scheme remains available for the future theme
 * pass, but every shipped surface assumes the Quiet Signal dark canvas.
 */
@Composable
fun DsyphrTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = DsyphrTypography,
        shapes = DsyphrShapes,
        content = content,
    )
}
