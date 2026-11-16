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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Design C: Bold Vibrant — Dark-mode-first with vibrant orange accent.
 *
 * Brand seed: #FF6B35 (orange)
 * Dark background: #1B263B
 * Surface: #1B263B with glassmorphism (alpha 0.06)
 *
 * - On Android 12+ (API 31+): uses dynamic color schemes
 *   with BrandSeed as the seed.
 * - On older Android: uses Material 3 default dark/light schemes
 *   generated from BrandSeed.
 * - Respects system theme via isSystemInDarkTheme, but defaults
 *   to dark mode when no preference is set.
 */
private val BrandSeed = Color(0xFFFF6B35)

// Dark scheme — primary palette
private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFFF6B35),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF3D2010),
    onPrimaryContainer = Color(0xFFFFDCC8),
    secondary = Color(0xFFFF8A50),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF3D2818),
    onSecondaryContainer = Color(0xFFFFDCC8),
    tertiary = Color(0xFFFFD700),
    onTertiary = Color(0xFF3D3500),
    tertiaryContainer = Color(0xFF3D3500),
    onTertiaryContainer = Color(0xFFFFF0C0),
    background = Color(0xFF1B263B),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1B263B),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF243447),
    onSurfaceVariant = Color(0xFF90A4AE),
    outline = Color(0xFF546E7A),
    outlineVariant = Color(0xFF2C3E50),
    error = Color(0xFFCF6679),
    onError = Color(0xFF000000),
    errorContainer = Color(0xFF3D1515),
    onErrorContainer = Color(0xFFFFB4AB),
)

// Light scheme — for users who prefer light mode
private val LightColorScheme = lightColorScheme(
    primary = Color(0xFFE65100),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDCC8),
    onPrimaryContainer = Color(0xFF3D1500),
    secondary = Color(0xFFFF8A50),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFFDCC8),
    onSecondaryContainer = Color(0xFF3D2818),
    tertiary = Color(0xFFB8860B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFF0C0),
    onTertiaryContainer = Color(0xFF3D3500),
    background = Color(0xFFF8F9FA),
    onBackground = Color(0xFF1B263B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B263B),
    surfaceVariant = Color(0xFFE8EAF0),
    onSurfaceVariant = Color(0xFF546E7A),
    outline = Color(0xFF90A4AE),
    outlineVariant = Color(0xFFDEE2E6),
    error = Color(0xFFB00020),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()

    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) {
            dynamicDarkColorScheme(context)
        } else {
            dynamicLightColorScheme(context)
        }
    } else {
        if (darkTheme) DarkColorScheme else LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}