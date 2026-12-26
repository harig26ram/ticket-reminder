package com.ticketreminder.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val LocalGlassEnabled = staticCompositionLocalOf { true }

/** Cache the light pools behind the screen. No snapshots, blur passes or idle animation. */
@Composable
internal fun Modifier.glassBackdrop(): Modifier {
    val base = MaterialTheme.colorScheme.background
    if (!LocalGlassEnabled.current) return background(base)
    val dark = base.luminance() < .5f
    val cool = if (dark) Color(0xFF157D9B) else Color(0xFF78C8F5)
    val warm = if (dark) Color(0xFFB56637) else Color(0xFFFFB965)
    val blue = if (dark) Color(0xFF4052AB) else Color(0xFFA0A9F4)
    return background(base).drawWithCache {
        val radius = minOf(size.maxDimension * .76f, size.minDimension * 1.25f)
        fun light(color: Color, strength: Float, x: Float, y: Float) = Brush.radialGradient(
            listOf(color.copy(alpha = strength), color.copy(alpha = 0f)),
            center = Offset(size.width * x, size.height * y), radius = radius.coerceAtLeast(1f),
        )
        val sky = light(cool, .55f, .04f, .08f)
        val sun = light(warm, .42f, 1.05f, .58f)
        val dusk = light(blue, .34f, .06f, 1.12f)
        onDrawBehind {
            drawRect(sky)
            drawRect(sun)
            drawRect(dusk)
        }
    }
}

@Composable
internal fun Modifier.glassPane(radius: Dp = 24.dp, strong: Boolean = false): Modifier {
    val shape = RoundedCornerShape(radius)
    if (!LocalGlassEnabled.current) return clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLow)
    return pane(shape, MaterialTheme.colorScheme.surface, strong)
}

/** Preserve tinted status surfaces. Use a denser fill on maps and behind dialog text. */
@Composable
private fun Modifier.pane(shape: Shape, container: Color, strong: Boolean): Modifier {
    val palette = MaterialTheme.colorScheme
    val source = container.takeOrElse { palette.surface }
    val neutral = source == Color.Transparent || source == palette.surface || source == palette.surfaceVariant ||
        source == palette.surfaceContainer || source == palette.surfaceContainerLow ||
        source == palette.surfaceContainerHigh || source == palette.surfaceContainerHighest
    val dark = palette.background.luminance() < .5f
    val tint = if (!neutral) source else if (dark) Color(0xFF192D43) else Color.White
    val shine = if (dark) .32f else .95f
    val opacity = when {
        strong -> .94f
        !neutral -> .80f
        dark -> .68f
        else -> .58f
    }
    val edge = Brush.linearGradient(
        0f to Color.White.copy(alpha = shine),
        .38f to palette.outline.copy(alpha = .16f),
        .76f to Color.White.copy(alpha = shine * .24f),
        1f to Color.White.copy(alpha = shine * .92f),
    )
    val fill = Brush.linearGradient(
        0f to lerp(tint, Color.White, if (dark) .05f else .18f).copy(alpha = .96f),
        .45f to tint.copy(alpha = opacity),
        1f to tint.copy(alpha = (opacity + .13f).coerceAtMost(1f)),
    )
    return clip(shape).background(fill).border(1.dp, edge, shape)
}

/** Animate the pressed layer, without changing its measured size or hit area. */
@Composable
private fun Modifier.pressFeedback(source: MutableInteractionSource?): Modifier {
    if (source == null || !LocalGlassEnabled.current) return this
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) .983f else 1f,
        tween(if (pressed) MotionShort else MotionMedium, easing = MotionEasing),
        label = "Panel press",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
internal fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    colors: CardColors = CardDefaults.cardColors(),
    elevation: CardElevation = CardDefaults.cardElevation(),
    border: BorderStroke? = null,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = LocalGlassEnabled.current && enabled
    val source = if (onClick != null) remember { MutableInteractionSource() } else null
    val panel = if (glass) modifier.pressFeedback(source).pane(shape, colors.containerColor, strong) else modifier
    val fill = if (glass) colors.copy(containerColor = Color.Transparent) else colors
    val depth = if (glass) CardDefaults.cardElevation() else elevation
    val stroke = if (glass) null else border
    if (onClick == null) {
        Card(panel, shape, fill, depth, stroke, content)
    } else {
        Card(onClick, panel, enabled, shape, fill, depth, stroke, source, content)
    }
}

@Composable
internal fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color),
    tonalElevation: Dp = 0.dp,
    shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val glass = LocalGlassEnabled.current && enabled
    val source = if (onClick != null) remember { MutableInteractionSource() } else null
    val panel = if (glass) modifier.pressFeedback(source).pane(shape, color, strong) else modifier
    val fill = if (glass) Color.Transparent else color
    val shadow = if (glass) 0.dp else shadowElevation
    val tone = if (glass) 0.dp else tonalElevation
    val stroke = if (glass) null else border
    if (onClick == null) {
        Surface(panel, shape, fill, contentColor, tone, shadow, stroke, content)
    } else {
        Surface(onClick, panel, enabled, shape, fill, contentColor, tone, shadow, stroke, source, content)
    }
}

@Composable
internal fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    val glass = LocalGlassEnabled.current
    AlertDialog(
        onDismissRequest = onDismissRequest, confirmButton = confirmButton, dismissButton = dismissButton,
        title = title, text = text, icon = icon,
        modifier = if (glass) Modifier.glassPane(28.dp, strong = true) else Modifier,
        containerColor = if (glass) Color.Transparent else AlertDialogDefaults.containerColor,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun glassTopBarColors(): TopAppBarColors {
    if (!LocalGlassEnabled.current) return TopAppBarDefaults.topAppBarColors()
    val surface = MaterialTheme.colorScheme.surface
    return TopAppBarDefaults.topAppBarColors(
        containerColor = surface.copy(alpha = .48f),
        scrolledContainerColor = surface.copy(alpha = .94f),
    )
}

@Composable
internal fun glassFieldColors(): TextFieldColors {
    if (!LocalGlassEnabled.current) return OutlinedTextFieldDefaults.colors()
    val colors = MaterialTheme.colorScheme
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.surface.copy(alpha = .74f),
        unfocusedContainerColor = colors.surface.copy(alpha = .42f),
        unfocusedBorderColor = colors.onSurfaceVariant.copy(alpha = .58f),
    )
}
