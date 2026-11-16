package com.ticketreminder.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceComposable
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderEngine
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.RouteDraft
import com.ticketreminder.data.AppContainer
import com.ticketreminder.data.Trip
import com.ticketreminder.ui.toDraft
import kotlinx.coroutines.flow.first
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/**
 * GlanceAppWidget for the booking reminder.
 * Minimal implementation for Task 8.
 */
class BookingWidget : GlanceAppWidget() {

    override suspend fun provideGlance(
        context: Context,
        glanceId: GlanceId,
    ) {
        val container = AppContainer(context)
        val dao = container.database.appDao()
        val clock = container.clock

        // Fetch all trips synchronously using runBlocking
        val trips: List<Trip> = kotlinx.coroutines.runBlocking {
            dao.observeTrips().first()
        }

        // Compute widget state
        val widgetState = computeWidgetState(trips, dao, clock)

        provideContent {
            BookingWidgetContent(widgetState = widgetState)
        }
    }

    companion object {
        /**
         * Computes the widget state from all trips.
         * Returns the next upcoming reminder across all trips (PENDING/SCHEDULED only),
         * or null if no trips or no pending reminders.
         */
        fun computeWidgetState(
            trips: List<Trip>,
            dao: com.ticketreminder.data.AppDao,
            clock: Clock,
        ): WidgetState {
            if (trips.isEmpty()) {
                return WidgetState.NoTrips
            }

            var nextReminder: Reminder? = null
            var nextReminderTrip: Trip? = null
            var nextReminderRoute: com.ticketreminder.data.Route? = null
            var minFireAt: ZonedDateTime? = null

            for (trip in trips) {
                // Get the route for this trip
                val route = kotlinx.coroutines.runBlocking { dao.routeById(trip.routeId) } ?: continue

                // Get DB states for this trip
                val states = mapOf(
                    ReminderType.ARP to trip.arpState,
                    ReminderType.BOOKING to trip.bookingState,
                    ReminderType.TATKAL to trip.tatkalState,
                    ReminderType.CHART to trip.chartState,
                )

                // Compute reminders via engine
                val reminders = ReminderEngine.compute(
                    route = route.toDraft(),
                    journeyDate = trip.journeyDate,
                    clock = clock,
                )

                // Merge with DB states
                val mergedReminders = reminders.map { reminder ->
                    reminder.copy(state = states[reminder.type] ?: reminder.state)
                }

                // Find next PENDING/SCHEDULED reminder
                for (reminder in mergedReminders) {
                    if (reminder.state == AlertState.PENDING || reminder.state == AlertState.SCHEDULED) {
                        if (minFireAt == null || reminder.fireAt.isBefore(minFireAt!!)) {
                            minFireAt = reminder.fireAt
                            nextReminder = reminder
                            nextReminderTrip = trip
                            nextReminderRoute = route
                        }
                    }
                }
            }

            return if (nextReminder != null && nextReminderTrip != null && nextReminderRoute != null) {
                WidgetState.HasReminder(
                    trainNumber = nextReminderRoute.trainNumber,
                    trainName = nextReminderRoute.name,
                    fromStation = nextReminderRoute.fromStationCode,
                    toStation = nextReminderRoute.toStationCode,
                    travelClassCode = nextReminderRoute.travelClass.code,
                    reminderType = nextReminder.type.name,
                    reminderTitle = nextReminder.title,
                    countdown = formatCountdown(nextReminder.fireAt, clock.now),
                    deepLink = nextReminder.deepLink,
                )
            } else {
                WidgetState.NoPendingReminders
            }
        }

        private fun formatCountdown(fireAt: ZonedDateTime, now: ZonedDateTime): String {
            if (fireAt <= now) return "now"
            val diffMillis = fireAt.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()
            val days = TimeUnit.MILLISECONDS.toDays(diffMillis)
            val hours = TimeUnit.MILLISECONDS.toHours(diffMillis) % 24
            val minutes = TimeUnit.MILLISECONDS.toMinutes(diffMillis) % 60

            return buildString {
                if (days > 0) append("$days d ")
                if (hours > 0 || days > 0) append("${hours}h ")
                append("${minutes}m")
            }
        }
    }
}

/**
 * Widget state sealed class.
 */
sealed interface WidgetState {
    data class HasReminder(
        val trainNumber: String,
        val trainName: String,
        val fromStation: String,
        val toStation: String,
        val travelClassCode: String,
        val reminderType: String,
        val reminderTitle: String,
        val countdown: String,
        val deepLink: String,
    ) : WidgetState

    object NoTrips : WidgetState
    object NoPendingReminders : WidgetState
}

/**
 * Glance composable for the widget content - minimal version.
 */
@GlanceComposable
@Composable
fun BookingWidgetContent(widgetState: WidgetState) {
    val primaryColor = ColorProvider(Color(0xFFFF6B35))
    val secondaryColor = ColorProvider(Color(0xFF90A4AE))
    val whiteColor = ColorProvider(Color.White)
    val backgroundColor = ColorProvider(Color(0xFF1B263B))

    Column(
        horizontalAlignment = Alignment.Start,
    ) {
        when (widgetState) {
            is WidgetState.HasReminder -> {
                Text(
                    text = "${widgetState.trainNumber} ${widgetState.trainName}",
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = primaryColor,
                    ),
                )
                Text(
                    text = "${widgetState.fromStation} → ${widgetState.toStation} • ${widgetState.travelClassCode}",
                    style = TextStyle(
                        fontSize = 14.sp,
                        color = secondaryColor,
                    ),
                )
                Text(
                    text = "${widgetState.reminderTitle} in ${widgetState.countdown}",
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = primaryColor,
                    ),
                )
                Box(
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Open IRCTC",
                        style = TextStyle(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = whiteColor,
                            textAlign = TextAlign.Center,
                        ),
                    )
                }
            }
            WidgetState.NoTrips, WidgetState.NoPendingReminders -> {
                Text(
                    text = "No trips yet",
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = secondaryColor,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }
    }
}