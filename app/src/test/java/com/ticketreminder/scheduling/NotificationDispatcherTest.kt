package com.ticketreminder.scheduling

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.IST
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.TravelClass
import com.ticketreminder.data.AppContainer
import com.ticketreminder.data.Route
import com.ticketreminder.data.Trip
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationDispatcherTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val manager get() = app.getSystemService(NotificationManager::class.java)!!
    private lateinit var container: AppContainer
    private val dao get() = container.database.appDao()
    private val reminder = Reminder(
        type = ReminderType.BOOKING,
        fireAt = LocalDate.parse("2027-01-20").atTime(7, 55).atZone(IST),
        title = "Booking opens in 5 minutes",
        body = "Test Express opens at 8 AM IST",
        deepLink = "https://www.irctc.co.in/nget/train-search",
        routeId = 1L,
        journeyDate = LocalDate.parse("2027-03-21"),
        state = AlertState.PENDING,
    )
    private var tripId = 0L

    @Before
    fun setUp() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        container = AppContainer(app)
        dao.upsertRoute(
            Route(
                id = reminder.routeId, name = "Test Express", trainNumber = "12009",
                fromStationCode = "AAA", toStationCode = "BBB",
                departureTime = LocalTime.of(6, 10), arrivalTime = LocalTime.of(14, 30),
                travelClass = TravelClass.TWO_TIER, createdAt = Instant.EPOCH,
            )
        )
        tripId = dao.insertTrip(
            Trip(
                routeId = reminder.routeId, journeyDate = reminder.journeyDate,
                bookingState = AlertState.SCHEDULED, createdAt = Instant.EPOCH,
            )
        )
    }

    @After
    fun tearDown() {
        container.database.close()
    }

    private suspend fun dispatch() {
        NotificationDispatcher.dispatch(app, container, reminder, tripId, 11)
    }

    @Test
    fun firstBookingAlertCreatesItsChannelAndRecordsDelivery() = runBlocking {
        dispatch()
        assertNotNull(manager.getNotificationChannel(Notifications.CHANNEL_BOOKING_CRITICAL))
        val posted = manager.activeNotifications.single()
        assertEquals(11, posted.id)
        assertEquals(Notifications.CHANNEL_BOOKING_CRITICAL, posted.notification.channelId)
        assertEquals(AlertState.FIRED, dao.observeTrip(tripId).first()!!.bookingState)
    }

    @Test
    fun deniedPermissionSkipsTheAlert() = runBlocking {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        dispatch()
        assertTrue(manager.activeNotifications.isEmpty())
        assertEquals(AlertState.SKIPPED, dao.observeTrip(tripId).first()!!.bookingState)
    }

    @Test
    fun disabledAppNotificationsSkipTheAlert() = runBlocking {
        shadowOf(manager).setNotificationsEnabled(false)
        dispatch()
        assertTrue(manager.activeNotifications.isEmpty())
        assertEquals(AlertState.SKIPPED, dao.observeTrip(tripId).first()!!.bookingState)
    }

    @Test
    fun disabledBookingChannelIsRespected() = runBlocking {
        manager.createNotificationChannel(
            NotificationChannel(Notifications.CHANNEL_BOOKING_CRITICAL, "Booking", NotificationManager.IMPORTANCE_NONE)
        )
        dispatch()
        assertTrue(manager.activeNotifications.isEmpty())
        assertEquals(AlertState.SKIPPED, dao.observeTrip(tripId).first()!!.bookingState)
    }

    @Test
    fun alarmForDeletedTripDoesNotPost() = runBlocking {
        dao.deleteRoute(reminder.routeId)
        dispatch()
        assertTrue(manager.activeNotifications.isEmpty())
    }

    @Test
    fun fallbackAfterExactAlarmDoesNotPostTwice() = runBlocking {
        dispatch()
        manager.cancelAll()
        dispatch()
        assertTrue(manager.activeNotifications.isEmpty())
        assertEquals(AlertState.FIRED, dao.observeTrip(tripId).first()!!.bookingState)
    }

    // Deliver the real action extras to a receiver whose goAsync result we can await.
    private fun pressAction(action: String) {
        val notification = manager.activeNotifications.single().notification
        val intent = notification.actions.map { shadowOf(it.actionIntent).savedIntent }
            .single { it.action == action }
        val receiver = AlarmReceiver()
        app.registerReceiver(receiver, IntentFilter(action), Context.RECEIVER_NOT_EXPORTED)
        try {
            app.sendBroadcast(Intent(intent).setComponent(null))
            shadowOf(Looper.getMainLooper()).idle()
            val broadcast = shadowOf(receiver)
            if (broadcast.wentAsync()) {
                shadowOf(broadcast.originalPendingResult).future.get(10, TimeUnit.SECONDS)
            }
        } finally {
            app.unregisterReceiver(receiver)
        }
    }

    @Test
    fun snoozeRearmsTheSameJourneyWithoutPostingAgain() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        dispatch()
        val earliest = container.clock.now.plusMinutes(5).toInstant().toEpochMilli()
        pressAction(Notifications.ACTION_SNOOZE)
        val latest = container.clock.now.plusMinutes(5).toInstant().toEpochMilli()
        assertTrue(manager.activeNotifications.isEmpty())
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)!!).scheduledAlarms.single()
        val intent = shadowOf(alarm.operation).savedIntent
        assertTrue(intent.getLongExtra(AlarmReceiver.EXTRA_FIRE_AT_MILLIS, -1) in earliest..latest)
        assertEquals(reminder.deepLink, intent.getStringExtra(AlarmReceiver.EXTRA_DEEP_LINK))
        assertEquals(reminder.journeyDate.toString(), intent.getStringExtra(AlarmReceiver.EXTRA_JOURNEY_DATE))
        assertEquals(AlertState.SCHEDULED, dao.observeTrip(tripId).first()!!.bookingState)
    }

    @Test
    fun dismissClearsTheNotification() = runBlocking {
        dispatch()
        pressAction(Notifications.ACTION_DISMISS)
        assertTrue(manager.activeNotifications.isEmpty())
        assertEquals(AlertState.FIRED, dao.observeTrip(tripId).first()!!.bookingState)
    }
}
