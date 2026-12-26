package com.ticketreminder.ui.routes

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.Route
import com.ticketreminder.ui.theme.GlassCard
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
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

    val timeFormatter = remember { DateTimeFormatter.ofPattern("h:mm a", Locale.US) }
    val timeRange = "${route.departureTime.format(timeFormatter)} – ${route.arrivalTime.format(timeFormatter)}"

    val shape = RoundedCornerShape(22.dp)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dismissThreshold = with(LocalDensity.current) { 120.dp.toPx() }
    var swipeOffset by remember(route.id) { mutableFloatStateOf(0f) }
    val draggableState = rememberDraggableState { delta ->
        swipeOffset = (swipeOffset + delta).coerceIn(-dismissThreshold * 1.5f, 0f)
    }
    val deleteRoute = {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onDelete()
    }

    Box(modifier.fillMaxWidth().clip(shape)) {
        // Keep the delete affordance completely hidden through the glass at rest.
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = (-swipeOffset / dismissThreshold).coerceIn(0f, 1f) }
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(end = 28.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
        }

        GlassCard(
            onClick = onClick,
            strong = true,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1) }
                .graphicsLayer { translationX = if (rtl) -swipeOffset else swipeOffset }
                .draggable(
                    state = draggableState,
                    orientation = Orientation.Horizontal,
                    reverseDirection = rtl,
                    onDragStopped = { velocity ->
                        val deliberateFling = swipeOffset < -dismissThreshold / 2 && velocity < -500f
                        if (swipeOffset < -dismissThreshold || deliberateFling) {
                            deleteRoute()
                        } else {
                            // A new finger drag can interrupt the return animation.
                            scope.launch {
                                draggableState.drag {
                                    animate(
                                        swipeOffset, 0f,
                                        animationSpec = tween(MotionMedium, easing = MotionEasing),
                                    ) { x, _ -> dragBy(x - swipeOffset) }
                                }
                            }
                        }
                    },
                ),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = shape,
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
                            .background(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(16.dp),
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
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
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = deleteRoute) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete route",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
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

                // Keep the destructive action separate from tracking and reminders.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    // Travel class badge
                    Box(
                        modifier = Modifier
                            .background(
                                color = travelClassColor,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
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
                                .background(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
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
                    TextButton(onClick = onTrack) {
                        Text("Track")
                    }
                }
                SetRemindersButton(onClick = onNewTrip)
            }
        }
    }
}

@Composable
internal fun SetRemindersButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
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
        TravelClass.CHAIR_CAR -> Color(0xFF9A4A08) // Dark amber for white text
        TravelClass.EXEC_CHAIR -> Color(0xFF6A1B9A) // Deep Purple
    }
}
