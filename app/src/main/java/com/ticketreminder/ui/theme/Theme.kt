package com.ticketreminder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Ticket Reminder — Material Design 3 Theme System
 *
 * 4 switchable color schemes:
 * 1. Midnight Railway — navy and amber (default)
 * 2. Railway Saffron — Indian Railways inspired
 * 3. Arctic Light — clean light theme
 * 4. Neon Transit — bold dark with green accent
 *
 * - Midnight Railway follows the selected light/dark mode.
 */

// Theme enum
enum class ThemeOption(val id: String, val displayName: String) {
    MIDNIGHT("midnight", "Midnight Railway"),
    SAFFRON("saffron", "Railway Saffron"),
    ARCTIC("arctic", "Arctic Light"),
    NEON("neon", "Neon Transit")
}

// CompositionLocal for current theme
val LocalThemeOption = compositionLocalOf { ThemeOption.MIDNIGHT }

// ============================================
// 1. Midnight Indigo — polished dark
// ============================================
private val MidnightDarkScheme = darkColorScheme(
    primary = Color(0xFFFFBA66),
    onPrimary = Color(0xFF422500),
    primaryContainer = Color(0xFF503315),
    onPrimaryContainer = Color(0xFFFFDDB5),
    secondary = Color(0xFF90B9DE),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF233C54),
    onSecondaryContainer = Color(0xFFCDE5FF),
    tertiary = Color(0xFF22C55E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF052E16),
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = Color(0xFF0D1724),
    onBackground = Color(0xFFECECF0),
    surface = Color(0xFF142233),
    onSurface = Color(0xFFECECF0),
    surfaceVariant = Color(0xFF203247),
    onSurfaceVariant = Color(0xFF9898A0),
    outline = Color(0xFF465A70),
    outlineVariant = Color(0xFF304257),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF2D1515),
    onErrorContainer = Color(0xFFFFB4AB),
)

// ============================================
// 2. Railway Saffron — Indian Railways
// ============================================
private val SaffronDarkScheme = darkColorScheme(
    primary = Color(0xFFFF9933),
    onPrimary = Color(0xFF141420),
    primaryContainer = Color(0xFF3D2200),
    onPrimaryContainer = Color(0xFFFFE0B2),
    secondary = Color(0xFFFFB366),
    onSecondary = Color(0xFF141420),
    secondaryContainer = Color(0xFF3D2200),
    onSecondaryContainer = Color(0xFFFFE0B2),
    tertiary = Color(0xFF138808),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF0A2E05),
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = Color(0xFF141420),
    onBackground = Color(0xFFECECF0),
    surface = Color(0xFF1A1A2E),
    onSurface = Color(0xFFECECF0),
    surfaceVariant = Color(0xFF1F2436),
    onSurfaceVariant = Color(0xFF9898A8),
    outline = Color(0xFF2A2E42),
    outlineVariant = Color(0xFF353A52),
    error = Color(0xFFE53E3E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF2D1010),
    onErrorContainer = Color(0xFFFFB4AB),
)

// ============================================
// 3. Arctic Light — clean light theme
// ============================================
private val ArcticLightScheme = lightColorScheme(
    primary = Color(0xFF4F46E5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE8E8FF),
    onPrimaryContainer = Color(0xFF312E81),
    secondary = Color(0xFF6366F1),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8E8FF),
    onSecondaryContainer = Color(0xFF312E81),
    tertiary = Color(0xFF16A34A),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDCFCE7),
    onTertiaryContainer = Color(0xFF052E16),
    background = Color(0xFFF5F5F7),
    onBackground = Color(0xFF1A1A1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1A1E),
    surfaceVariant = Color(0xFFEEEEF0),
    onSurfaceVariant = Color(0xFF5C5C66),
    outline = Color(0xFFE2E2E8),
    outlineVariant = Color(0xFFD0D0D8),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF410002),
)

// ============================================
// 4. Neon Transit — bold dark with green
// ============================================
private val NeonDarkScheme = darkColorScheme(
    primary = Color(0xFF00E87B),
    onPrimary = Color(0xFF0C0C10),
    primaryContainer = Color(0xFF0A2E1A),
    onPrimaryContainer = Color(0xFFA0FFD0),
    secondary = Color(0xFF33ED95),
    onSecondary = Color(0xFF0C0C10),
    secondaryContainer = Color(0xFF0A2E1A),
    onSecondaryContainer = Color(0xFFA0FFD0),
    tertiary = Color(0xFF00E87B),
    onTertiary = Color(0xFF0C0C10),
    tertiaryContainer = Color(0xFF0A2E1A),
    onTertiaryContainer = Color(0xFFA0FFD0),
    background = Color(0xFF0C0C10),
    onBackground = Color(0xFFECECF0),
    surface = Color(0xFF121216),
    onSurface = Color(0xFFECECF0),
    surfaceVariant = Color(0xFF18181E),
    onSurfaceVariant = Color(0xFF888890),
    outline = Color(0xFF22222C),
    outlineVariant = Color(0xFF2E2E3A),
    error = Color(0xFFFF3366),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFF2D0A15),
    onErrorContainer = Color(0xFFFFB4AB),
)

enum class ThemeMode(val id: String, val displayName: String) {
    SYSTEM("SYSTEM", "System default"),
    LIGHT("LIGHT", "Light"),
    DARK("DARK", "Dark"),
}

@Composable
internal fun ThemeMode.isDarkTheme(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

// Get color scheme for theme option
@Composable
fun getThemeScheme(themeOption: ThemeOption, darkTheme: Boolean): androidx.compose.material3.ColorScheme {
    return when (themeOption) {
        ThemeOption.MIDNIGHT -> if (darkTheme) MidnightDarkScheme else ArcticLightScheme.copy(
            primary = Color(0xFF875000),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDDB5),
            onPrimaryContainer = Color(0xFF422500),
            background = Color(0xFFF4F6F9),
            surface = Color(0xFFFAFBFD),
        )
        ThemeOption.SAFFRON -> if (darkTheme) SaffronDarkScheme else ArcticLightScheme.copy(
            primary = Color(0xFF854A00),
            primaryContainer = Color(0xFFFFDDB5),
            onPrimaryContainer = Color(0xFF422500),
        )
        ThemeOption.ARCTIC -> if (darkTheme) MidnightDarkScheme.copy(
            primary = Color(0xFFA5B4FC),
            onPrimary = Color(0xFF172554),
            primaryContainer = Color(0xFF1E1B4B),
            onPrimaryContainer = Color(0xFFC7D2FE),
        ) else ArcticLightScheme
        ThemeOption.NEON -> if (darkTheme) NeonDarkScheme else ArcticLightScheme.copy(
            primary = Color(0xFF006D3B),
            primaryContainer = Color(0xFF9FF5BA),
            onPrimaryContainer = Color(0xFF00210F),
        )
    }
}

// Main theme composable
@Composable
fun AppTheme(
    themeOption: ThemeOption = ThemeOption.MIDNIGHT,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = themeMode.isDarkTheme()
    val base = getThemeScheme(themeOption, darkTheme)
    // The secondary text also needs contrast where a pane crosses a bright area.
    val colorScheme = if (LocalGlassEnabled.current && themeOption == ThemeOption.MIDNIGHT) {
        if (darkTheme) base.copy(
            onSurfaceVariant = Color(0xFFC0D1E1), outline = Color(0xFF91A9BE),
            surfaceContainerLow = Color(0xFF162639), surfaceContainer = Color(0xFF1C3046),
            surfaceContainerHigh = Color(0xFF20374E), surfaceContainerHighest = Color(0xFF29415A),
        ) else base.copy(
            onSurfaceVariant = Color(0xFF42546A), outline = Color(0xFF65778F),
            surfaceContainerLow = Color(0xFFF6F9FF), surfaceContainer = Color(0xFFEEF4FC),
            surfaceContainerHigh = Color(0xFFE4EDFA), surfaceContainerHighest = Color(0xFFDCE8F6),
        )
    } else base

    CompositionLocalProvider(LocalThemeOption provides themeOption) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}

// Legacy composable for backward compatibility
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    AppTheme(themeOption = ThemeOption.MIDNIGHT, themeMode = ThemeMode.SYSTEM, content = content)
}
