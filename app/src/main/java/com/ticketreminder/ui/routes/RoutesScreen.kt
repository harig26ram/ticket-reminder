package com.ticketreminder.ui.routes

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ticketreminder.core.BookingStatus
import com.ticketreminder.core.IST
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.ui.theme.MotionEasing
import com.ticketreminder.ui.theme.MotionMedium
import com.ticketreminder.ui.theme.StaggerDelay
import java.time.LocalDate

/**
 * RoutesScreen — main screen showing all saved routes.
 *
 * Parameters are hoisted (no ViewModel in this task):
 * - [routes]: List of Route from DAO flow via collectAsStateWithLifecycle()
 * - [onAddRoute]: FAB click → navigate to route editor (new)
 * - [onEditRoute]: Route card click → navigate to route editor (edit)
 * - [onNewTrip]: "New trip" action on a route
 * - [onDeleteRoute]: Swipe-to-delete callback
 * - [exactAlarmGranted]: Test seam for degraded-mode banner visibility.
 *   When false, shows a banner prompting user to grant exact alarm permission.
 */
@Composable
fun RoutesScreen(
    routes: List<Route>,
    onAddRoute: () -> Unit,
    onEditRoute: (Long) -> Unit,
    onNewTrip: (Long) -> Unit,
    onTrackRoute: (Route) -> Unit = {},
    onDeleteRoute: (Long) -> Unit,
    modifier: Modifier = Modifier,
    exactAlarmGranted: Boolean = true,
    permissionGate: PermissionGate = PermissionGate.DEFAULT,
    trips: List<Trip> = emptyList(),
    today: LocalDate = LocalDate.now(IST),
    onViewTrip: (Long) -> Unit = {},
) {
    val context = LocalContext.current
    val nextTrips = rememberNextTrips(trips, today)

    // Compute degraded mode from permission gate if not explicitly provided via test seam
    val showDegradedBanner = !exactAlarmGranted && !permissionGate.canScheduleExact(context)

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Top,
        ) {
            // Degraded-mode banner at top
            if (showDegradedBanner) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Warning",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Exact alarms not granted — reminders may be delayed. Tap to fix.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        TextButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                context.startActivity(intent)
                            },
                            modifier = Modifier.padding(start = 8.dp),
                        ) {
                            Text("Fix", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
            ) {
                if (routes.isEmpty()) {
                    // Empty state
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Card(
                            onClick = onAddRoute,
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp),
                                )
                                Text(
                                    text = "No routes yet — add one",
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    // Routes list with staggered entrance
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 112.dp),
                    ) {
                        itemsIndexed(routes, key = { _, route -> route.id }) { index, route ->
                            RouteCard(
                                route = route,
                                index = index,
                                onClick = { onEditRoute(route.id) },
                                onEdit = { onEditRoute(route.id) },
                                onNewTrip = { onNewTrip(route.id) },
                                onTrack = { onTrackRoute(route) },
                                onDelete = { onDeleteRoute(route.id) },
                                nextTrip = nextTrips[route.id],
                                onViewTrip = onViewTrip,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(MotionMedium, index.coerceAtMost(3) * StaggerDelay, MotionEasing),
                                    placementSpec = tween(MotionMedium, easing = MotionEasing),
                                    fadeOutSpec = tween(MotionMedium / 2, easing = MotionEasing),
                                ),
                            )
                        }
                    }
                }
            }
        }

        // FAB - Add new route (bottom-right; align() on a fillMaxSize Box is a
        // no-op, so the position comes from contentAlignment)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomEnd,
        ) {
            FloatingActionButton(
                onClick = onAddRoute,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add route",
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
internal fun rememberNextTrips(trips: List<Trip>, today: LocalDate): Map<Long, Trip> =
    remember(trips, today) {
        trips.filter { trip ->
            trip.journeyDate >= today &&
                trip.bookingStatus != BookingStatus.CANCELLED &&
                trip.bookingStatus != BookingStatus.COMPLETED
        }.groupBy { it.routeId }
            .mapValues { (_, journeys) -> journeys.minBy { it.journeyDate } }
    }
