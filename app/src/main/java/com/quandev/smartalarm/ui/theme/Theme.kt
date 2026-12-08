package com.quandev.smartalarm.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

// The app is dark-only by design; every surface comes from this single scheme.
// The extra container/outline roles are mapped explicitly so Material components never
// fall back to the purple baseline palette.
private val SmartAlarmColorScheme = darkColorScheme(
    primary = Accent,
    onPrimary = Background,
    primaryContainer = SurfaceHigh,
    onPrimaryContainer = TextPrimary,
    inversePrimary = Accent,
    secondary = Accent,
    onSecondary = Background,
    secondaryContainer = SurfaceHigh,
    onSecondaryContainer = TextPrimary,
    tertiary = Accent,
    onTertiary = Background,
    tertiaryContainer = SurfaceHigh,
    onTertiaryContainer = TextPrimary,
    background = Background,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceTint = Accent,
    surfaceDim = Background,
    surfaceBright = SurfaceHigh,
    surfaceContainerLowest = Background,
    surfaceContainerLow = Surface,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHigh,
    inverseSurface = TextPrimary,
    inverseOnSurface = Background,
    error = Accent,
    onError = Background,
    errorContainer = SurfaceHigh,
    onErrorContainer = TextPrimary,
    outline = TextSecondary,
    outlineVariant = SurfaceHigh,
    scrim = Background,
)

/**
 * Project theme. [darkTheme] is accepted for API compatibility with the standard
 * Compose template but the palette itself never switches to light.
 */
@Composable
fun SmartAlarmTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SmartAlarmColorScheme,
        typography = Typography,
        content = content,
    )
}
