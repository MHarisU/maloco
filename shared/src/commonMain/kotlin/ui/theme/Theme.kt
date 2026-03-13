package ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * Dark color scheme for Maloco theme.
 *
 * Optimized for chat interfaces with:
 * - Deep purple primary for AI assistant elements
 * - Blue secondary for user elements
 * - Dark backgrounds for reduced eye strain
 */
private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    onPrimary = DarkBackground,
    primaryContainer = Purple40,
    onPrimaryContainer = OnBackground,

    secondary = Blue80,
    onSecondary = DarkBackground,
    secondaryContainer = Blue40,
    onSecondaryContainer = OnBackground,

    tertiary = Green80,
    onTertiary = DarkBackground,
    tertiaryContainer = Green40,
    onTertiaryContainer = OnBackground,

    background = DarkBackground,
    onBackground = OnBackground,

    surface = DarkSurface,
    onSurface = OnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = OnSurfaceVariant,

    outline = OnSurfaceVariant,
    outlineVariant = DarkSurfaceVariant,

    error = ErrorColor,
    onError = OnBackground,
    errorContainer = ErrorColor.copy(alpha = 0.2f),
    onErrorContainer = ErrorColor
)

/**
 * Maloco theme composable.
 *
 * Currently only supports dark theme as the app is designed
 * for AI chat interfaces which benefit from reduced eye strain.
 *
 * @param darkTheme Whether to use dark theme (defaults to system setting)
 * @param content The content to theme
 */
@Composable
fun MalocoTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Always use dark scheme for chat app
    val colorScheme = DarkColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MalocoTypography,
        content = content
    )
}