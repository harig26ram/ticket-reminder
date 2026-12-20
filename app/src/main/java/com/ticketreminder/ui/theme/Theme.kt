package com.ticketreminder.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Ticket Reminder — Material Design 3 Theme System
 *
 * 4 switchable color schemes:
 * 1. Midnight Indigo — polished dark (default)
 * 2. Railway Saffron — Indian Railways inspired
 * 3. Arctic Light — clean light theme
 * 4. Neon Transit — bold dark with green accent
 *
 * - On Android 12+ (API 31+): uses dynamic color schemes with BrandSeed as the seed.
 * - On older Android: uses the selected color scheme.
 * - Respects system theme via isSystemInDarkTheme.
 */

// Theme enum
enum class ThemeOption(val id: String, val displayName: String) {
    MIDNIGHT("midnight", "Midnight Indigo"),
    SAFFRON("saffron", "Railway Saffron"),
    ARCTIC("arctic", "Arctic Light"),
    NEON("neon", "Neon Transit")
}

// CompositionLocal for current theme
val LocalThemeOption = compositionLocalOf { ThemeOption.MIDNIGHT }

// Brand seed for dynamic color (Android 12+)
private val BrandSeed = Color(0xFF6366F1)

// ============================================
// 1. Midnight Indigo — polished dark
// ============================================
private val MidnightDarkScheme = darkColorScheme(
    primary = Color(0xFF6366F1),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1E1B4B),
    onPrimaryContainer = Color(0xFFC7D2FE),
    secondary = Color(0xFF818CF8),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF1E1B4B),
    onSecondaryContainer = Color(0xFFC7D2FE),
    tertiary = Color(0xFF22C55E),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFF052E16),
    onTertiaryContainer = Color(0xFFBBF7D0),
    background = Color(0xFF101014),
    onBackground = Color(0xFFECECF0),
    surface = Color(0xFF16161B),
    onSurface = Color(0xFFECECF0),
    surfaceVariant = Color(0xFF1C1C22),
    onSurfaceVariant = Color(0xFF9898A0),
    outline = Color(0xFF2A2A32),
    outlineVariant = Color(0xFF35353E),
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

// Get color scheme for theme option
@Composable
fun getThemeScheme(themeOption: ThemeOption, darkTheme: Boolean): androidx.compose.material3.ColorScheme {
    val context = LocalContext.current

    return when (themeOption) {
        ThemeOption.MIDNIGHT -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (darkTheme) MidnightDarkScheme else ArcticLightScheme
            }
        }
        ThemeOption.SAFFRON -> SaffronDarkScheme
        ThemeOption.ARCTIC -> ArcticLightScheme
        ThemeOption.NEON -> NeonDarkScheme
    }
}

// Main theme composable
@Composable
fun AppTheme(
    themeOption: ThemeOption = ThemeOption.MIDNIGHT,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = when (themeMode) {
        ThemeMode.LIGHT -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dynamicLightColorScheme(LocalContext.current)
            else ArcticLightScheme
        }
        ThemeMode.DARK -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dynamicDarkColorScheme(LocalContext.current)
            else MidnightDarkScheme
        }
        ThemeMode.SYSTEM -> getThemeScheme(themeOption, darkTheme)
    }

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
