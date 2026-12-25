package com.ticketreminder.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val LocalGlassEnabled = staticCompositionLocalOf { true }

/** Two soft pools of light behind the panes. Brushes are cached until the layout changes. */
@Composable
internal fun Modifier.glassBackdrop(): Modifier {
    val colors = MaterialTheme.colorScheme
    if (!LocalGlassEnabled.current) return background(colors.background)
    val dark = colors.background.luminance() < 0.5f
    val cool = if (dark) Color(0xFF227E9E) else Color(0xFF95CFF5)
    val warm = if (dark) Color(0xFFAF6942) else Color(0xFFFFBE79)
    return background(colors.background).drawWithCache {
        val radius = maxOf(size.minDimension, size.maxDimension * .58f)
        val blue = Brush.radialGradient(
            listOf(cool.copy(alpha = .48f), cool.copy(alpha = 0f)),
            center = Offset(size.width * .05f, size.height * .15f), radius = radius,
        )
        val amber = Brush.radialGradient(
            listOf(warm.copy(alpha = .38f), warm.copy(alpha = 0f)),
            center = Offset(size.width, size.height * .7f), radius = radius * .86f,
        )
        onDrawBehind { drawRect(blue); drawRect(amber) }
    }
}

/** Translucent fill and a directional edge highlight, with no live screen capture or blur pass. */
@Composable
internal fun Modifier.glassPane(radius: Dp = 24.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    val colors = MaterialTheme.colorScheme
    if (!LocalGlassEnabled.current) return clip(shape).background(colors.surfaceContainerLow)
    val dark = colors.surface.luminance() < 0.5f
    val tint = if (dark) Color(0xFF1B3047) else Color.White
    val rim = Color.White.copy(alpha = if (dark) .32f else .94f)
    return clip(shape)
        .background(Brush.linearGradient(listOf(tint.copy(alpha = .87f), tint.copy(alpha = .55f),
            colors.surface.copy(alpha = .8f))))
        .border(1.dp, Brush.linearGradient(listOf(rim, colors.outline.copy(alpha = .12f), rim.copy(alpha = .45f))), shape)
}
