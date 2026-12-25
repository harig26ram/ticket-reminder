package com.ticketreminder.ui.routes

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.Route
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.StaggerDelay
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * RouteCard — displays a single route with:
 * - Train number chip
 * - Route name
 * - FROM → TO station codes
 * - Travel class badge
 * - Tatkal badge (if enabled)
 * - Staggered entrance animation
 * - Swipe-to-dismiss (end-to-start) with delete button fallback
 */
@Composable
fun RouteCard(
    route: Route,
    index: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onNewTrip: () -> Unit,
    onTrack: () -> Unit = {},
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val travelClassColor = travelClassBadgeColor(route.travelClass)
    val travelClassLabel = route.travelClass.displayName
    
    // Time formatter for display
    val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    val timeRange = "${route.departureTime.format(timeFormatter)} – ${route.arrivalTime.format(timeFormatter)}"

    // Swipe-to-dismiss state
    val swipeOffsetX = remember { mutableStateOf(0f) }
    val isDismissed = remember { mutableStateOf(false) }
    val view = LocalView.current
    val density = LocalDensity.current
    val dismissThreshold = with(density) { 120.dp.toPx() } // Threshold to trigger dismiss

    // Draggable state for horizontal swipe
    val draggableState = rememberDraggableState { delta ->
        // Only allow leftward drag (negative delta)
        val newOffset = (swipeOffsetX.value + delta).coerceAtMost(0f)
        swipeOffsetX.value = newOffset.coerceAtLeast(-dismissThreshold * 1.5f)
    }

    // Animatable for spring animation
    val animatedOffsetX = remember { Animatable(0f) }

    // Animate to target value when swipe offset or dismiss state changes
    LaunchedEffect(swipeOffsetX.value, isDismissed.value) {
        val targetValue = if (isDismissed.value) -dismissThreshold * 2 else swipeOffsetX.value
        animatedOffsetX.animateTo(targetValue, spring(dampingRatio = 0.8f, stiffness = 1000f))
    }

    // Handle dismiss completion
    LaunchedEffect(isDismissed.value) {
        if (isDismissed.value) {
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onDelete()
        }
    }

    // Staggered entrance animation
    AnimatedVisibility(
        visible = !isDismissed.value,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(
                durationMillis = MotionMedium,
                delayMillis = index * StaggerDelay,
                easing = MotionEasing,
            ),
        ) + fadeIn(
            animationSpec = tween(
                durationMillis = MotionMedium,
                delayMillis = index * StaggerDelay,
                easing = MotionEasing,
            ),
        ),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(
                durationMillis = MotionMedium,
                easing = MotionEasing,
            ),
        ) + fadeOut(
            animationSpec = tween(
                durationMillis = MotionMedium,
                easing = MotionEasing,
            ),
        ),
    ) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(16.dp)
                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)), // Background for swipe reveal
        ) {
            // Background delete icon (revealed during swipe)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(end = 24.dp),
                )
            }

            // Foreground card with swipe gesture — Clean Transit style
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { translationX = animatedOffsetX.value }
                    .draggable(
                        state = draggableState,
                        orientation = Orientation.Horizontal,
                        enabled = !isDismissed.value,
                        onDragStopped = { velocity ->
                            val shouldDismiss = swipeOffsetX.value < -dismissThreshold || velocity < -500
                            if (shouldDismiss) {
                                isDismissed.value = true
                            } else {
                                // Snap back
                                swipeOffsetX.value = 0f
                            }
                        }
                    )
                    .clickable { onClick() },
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Train number chip + name
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Train number as a colored box with text
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(16.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = route.trainNumber,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }

                        Text(
                            text = route.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }

                    // FROM → TO with time range
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = route.fromStationCode,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowForward,
                                contentDescription = "to",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = route.toStationCode,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        // Time range
                        Text(
                            text = timeRange,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    // Badges row: travel class + tatkal + delete fallback
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Travel class badge
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .background(
                                    color = travelClassColor,
                                    shape = RoundedCornerShape(8.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = travelClassLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }

                        if (route.tatkalEnabled) {
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .background(
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        shape = RoundedCornerShape(8.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Tatkal Quota",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }

                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "Track",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable { onTrack() }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete route",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(24.dp)
                                .padding(start = 8.dp, end = 8.dp)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    isDismissed.value = true
                                }
                                .padding(8.dp),
                        )
                    }
                    SetRemindersButton(onClick = onNewTrip)
                }
            }
        }
    }
}

@Composable
internal fun SetRemindersButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
    ) {
        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Set reminders")
    }
}

/**
 * Maps [TravelClass] to a distinct badge color.
 */
@Composable
fun travelClassBadgeColor(travelClass: TravelClass): Color {
    return when (travelClass) {
        TravelClass.ANUBHOG -> Color(0xFF6A1B9A) // Deep Purple
        TravelClass.FIRST -> Color(0xFF6A1B9A) // Deep Purple
        TravelClass.TWO_TIER -> Color(0xFF1565C0) // Blue
        TravelClass.THREE_TIER -> Color(0xFF00695C) // Teal
        TravelClass.SLEEPER -> Color(0xFF2E7D32) // Green
        TravelClass.SECOND_SITTING -> Color(0xFF424242) // Grey
        TravelClass.CHAIR_CAR -> Color(0xFFF57F17) // Amber
        TravelClass.EXEC_CHAIR -> Color(0xFF6A1B9A) // Deep Purple
    }
}
