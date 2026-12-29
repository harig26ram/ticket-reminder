package com.ticketreminder.ui.routes

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    nextTrip: Trip? = null,
    onViewTrip: (Long) -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val dismissThreshold = with(LocalDensity.current) { 120.dp.toPx() }
    var swipeOffset by remember(route.id) { mutableFloatStateOf(0f) }
    var menuExpanded by remember(route.id) { mutableStateOf(false) }
    val draggableState = rememberDraggableState { delta ->
        swipeOffset = (swipeOffset + delta).coerceIn(-dismissThreshold * 1.5f, 0f)
    }
    val deleteRoute = {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        onDelete()
    }

    Box(modifier.fillMaxWidth().clip(shape)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = (-swipeOffset / dismissThreshold).coerceIn(0f, 1f) }
                .background(colors.errorContainer)
                .padding(end = 28.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                tint = colors.onErrorContainer,
            )
        }

        Card(
            onClick = onClick,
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
            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
            border = BorderStroke(1.dp, colors.outlineVariant),
            shape = shape,
        ) {
            Column(
                modifier = Modifier.padding(start = 18.dp, top = 12.dp, end = 18.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = route.trainNumber,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                        )
                        Text(
                            text = route.name,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Route options",
                                tint = colors.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Edit route") },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete route", color = colors.error) },
                                onClick = {
                                    menuExpanded = false
                                    deleteRoute()
                                },
                            )
                        }
                    }
                }

                RouteStations(route)

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = route.travelClass.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    if (route.tatkalEnabled) {
                        Text(
                            text = "Tatkal quota",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }

                if (nextTrip != null) {
                    NextJourney(nextTrip, onClick = { onViewTrip(nextTrip.id) })
                }

                HorizontalDivider(color = colors.outlineVariant)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    SetRemindersButton(
                        onClick = onNewTrip,
                        label = if (nextTrip == null) "Set reminders" else "Add reminders",
                        fillWidth = false,
                    )
                    TextButton(onClick = onTrack) { Text("Track") }
                }
            }
        }
    }
}

@Composable
internal fun RouteStations(route: Route) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RouteStation(route.fromStationCode, route.departureTime, Modifier.weight(1f))
        RouteConnector(Modifier.padding(top = 9.dp).size(width = 44.dp, height = 12.dp))
        RouteStation(route.toStationCode, route.arrivalTime, Modifier.weight(1f), end = true)
    }
}

@Composable
private fun RouteStation(code: String, time: LocalTime, modifier: Modifier, end: Boolean = false) {
    val timeFormatter = remember { DateTimeFormatter.ofPattern("h:mm a", Locale.US) }
    val alignment = if (end) Alignment.End else Alignment.Start
    val textAlign = if (end) TextAlign.End else TextAlign.Start

    Column(modifier, horizontalAlignment = alignment) {
        Text(
            text = code,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = textAlign,
        )
        Text(
            text = time.format(timeFormatter),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
        )
    }
}

@Composable
private fun RouteConnector(modifier: Modifier) {
    val accent = MaterialTheme.colorScheme.primary

    Canvas(modifier) {
        val radius = 3.dp.toPx()
        val start = Offset(radius, center.y)
        val end = Offset(size.width - radius, center.y)
        drawLine(accent, start, end, strokeWidth = 1.dp.toPx())
        drawCircle(accent, radius, start)
        drawCircle(accent, radius, end)
    }
}

@Composable
internal fun NextJourney(trip: Trip, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dateFormatter = remember { DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainerHigh)
            .clickable(onClickLabel = "View trip", role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "Next journey · ${trip.journeyDate.format(dateFormatter)}",
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = trip.bookingStatus.label,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun SetRemindersButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Set reminders",
    fillWidth: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = if (fillWidth) modifier.fillMaxWidth() else modifier,
        shape = RoundedCornerShape(18.dp),
    ) {
        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}
