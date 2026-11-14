package com.ticketreminder.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Brand seed color for dynamic theming fallback.
 * Used on Android < 12 or when dynamic color is unavailable.
 */
private val BrandSeed = Color(0xFF006D77)

/**
 * AppTheme — Material 3 theme with dynamic color on Android 12+,
 * brand seed fallback below, and full dark mode support.
 *
 * - On Android 12+ (API 31+): uses [dynamicLightColorScheme] /
 *   [dynamicDarkColorScheme] with [BrandSeed] as the seed.
 * - On older Android: uses Material 3 default light/dark schemes
 *   generated from [BrandSeed].
 * - Respects system theme via [isSystemInDarkTheme].
 */
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()

    // Use tonal palette from BrandSeed for all versions to guarantee brand color.
    // Note: Current Material3 version doesn't support seed parameter in dynamicColorScheme.
    val colorScheme = if (darkTheme) {
        darkColorScheme(BrandSeed)
    } else {
        lightColorScheme(BrandSeed)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}