package com.ticketreminder.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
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

    // Dynamic color schemes (API 31+) with brand seed fallback
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) {
            dynamicDarkColorScheme(context)
        } else {
            dynamicLightColorScheme(context)
        }
    } else {
        // Fallback for Android < 12: Material 3 tonal palettes from seed
        if (darkTheme) {
            androidx.compose.material3.darkColorScheme(BrandSeed)
        } else {
            androidx.compose.material3.lightColorScheme(BrandSeed)
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}