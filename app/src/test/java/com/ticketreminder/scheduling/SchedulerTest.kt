package com.ticketreminder.scheduling

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.room.Room
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.WorkManager
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.core.Reminder
import com.ticketreminder.core.ReminderType
import com.ticketreminder.core.fixedClock
import com.ticketreminder.data.AppDatabase
import com.ticketreminder.data.AppDao
import com.ticketreminder.data.Trip
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.`is`
import org.hamcrest.MatcherAssert.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowPendingIntent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Robolectric tests for ExactAlarmScheduler.
 *
 * Tests cover:
 * - schedule: 2 PENDING + 1 SKIPPED → exactly 2 alarms registered
 * - triggerAtMillis matches reminder fireAt epoch millis
 * - requestCode matches scheme (tripId * 10 + type.ordinal)
 * - trip alert states in DB flipped PENDING→SCHEDULED (SKIPPED stays SKIPPED)
 * - cancel(tripId) → 0 alarms for that trip
 * - permission denied (shadow setCanScheduleExactAlarms(false)) → 0 alarms + isDegraded == true
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SchedulerTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: AppDao
    private lateinit var shadowAlarmManager: ShadowAlarmManager
    private val ist = ZoneId.of("Asia/Kolkata")

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication().applicationContext
        // Initialize WorkManager for testing
        androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(context)
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.appDao()

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        shadowAlarmManager = Shadows.shadowOf(alarmManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    

    private suspend fun insertTestTrip(): Long {
        // Insert a route first
        val route = com.ticketreminder.data.Route(
            id = 0,
            name = "Test Express",
            trainNumber = "12009",
            fromStationCode = "AAA",
            toStationCode = "BBB",
            departureTime = LocalTime.of(6, 10),
            arrivalTime = LocalTime.of(14, 30),
            travelClass = com.ticketreminder.core.TravelClass.CHAIR_CAR,
            tatkalEnabled = false,
            createdAt = Instant.ofEpochMilli(1_700_000_000_000),
        )
        dao.upsertRoute(route)
        val routeId = dao.observeRoutes().first()[0].id

        // Insert a trip with journey date in the future
        val trip = Trip(
            routeId = routeId,
            journeyDate = LocalDate.parse("2026-03-21"),
            createdAt = Instant.ofEpochMilli(1_700_000_000_000),
        )
        return dao.insertTrip(trip)
    }

    /** Test PermissionGate that always allows exact alarms. */
    private val testPermissionGate = object : PermissionGate {
        override fun canScheduleExact(context: Context): Boolean = true
    }

    @Test
    fun `schedule_pendingReminders_registersExactAlarms_updatesStateToScheduled`() = runBlocking {
        val tripId = insertTestTrip()

        // Clock set to 2026-01-01, journey is 2026-03-21
        // ARP (D-61 = 2026-01-19 09:00) -> PENDING
        // BOOKING (D-60 = 2026-01-20 07:55) -> PENDING
        // CHART -> PENDING
        // All 3 should be PENDING (TATKAL omitted since tatkalEnabled=false)
        val clock = fixedClock("2026-01-01", "10:00", IST)

        val scheduler = ExactAlarmScheduler(
            context = RuntimeEnvironment.getApplication().applicationContext,
            appDao = dao,
            appDatabase = db,
            permissionGate = testPermissionGate,
            clock = clock,
        )

        // Compute reminders via ReminderEngine (same as production)
        val routeDraft = com.ticketreminder.core.RouteDraft(
            trainNumber = "12009",
            name = "Test Express",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(6, 10),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = com.ticketreminder.core.TravelClass.CHAIR_CAR,
            tatkalEnabled = false,
            routeId = dao.observeTrip(tripId).first()!!.routeId,
        )
        val reminders = com.ticketreminder.core.ReminderEngine.compute(
            route = routeDraft,
            journeyDate = LocalDate.parse("2026-03-21"),
            clock = clock,
        )

        // Should have 3 reminders (ARP, BOOKING, CHART), all PENDING
        assertThat(reminders.size, equalTo(3))
        assertThat(reminders.count { it.state == AlertState.PENDING }, equalTo(3))

        // Schedule
        scheduler.schedule(tripId, reminders)

        // Verify exactly 3 alarms registered (one per PENDING reminder)
        val scheduledAlarms = shadowAlarmManager.getScheduledAlarms()
        assertThat(scheduledAlarms.size, equalTo(3))

        // Verify each alarm's triggerAtMillis matches reminder fireAt
        for (reminder in reminders) {
            val expectedMillis = reminder.fireAt.toInstant().toEpochMilli()
            val expectedRequestCode = (tripId * 10 + reminder.type.ordinal).toInt()

            val matched = scheduledAlarms.any { alarm ->
                val intent = Shadows.shadowOf(alarm.operation).savedIntent
                intent?.getLongExtra(AlarmReceiver.EXTRA_FIRE_AT_MILLIS, -1L) == expectedMillis &&
                intent?.getIntExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, -1) == expectedRequestCode &&
                intent?.getLongExtra(Notifications.EXTRA_TRIP_ID, -1L) == tripId &&
                intent?.getIntExtra(Notifications.EXTRA_REMINDER_TYPE, -1) == reminder.type.ordinal
            }
            assertThat("Alarm for ${reminder.type} not found with correct params", matched, equalTo(true))
        }

        // Verify DB states flipped to SCHEDULED
        val trip = dao.observeTrip(tripId).first()!!
        assertThat(trip.arpState, equalTo(AlertState.SCHEDULED))
        assertThat(trip.bookingState, equalTo(AlertState.SCHEDULED))
        assertThat(trip.chartState, equalTo(AlertState.SCHEDULED))
    }

    @Test
    fun `schedule_skippedReminders_neverAlarmed_stateStaysSkipped`() = runBlocking {
        val tripId = insertTestTrip()

        // Clock set to 2026-01-21, journey is 2026-01-20 (past)
        // All reminders should be SKIPPED
        val clock = fixedClock("2026-01-21", "10:00", IST)

        val scheduler = ExactAlarmScheduler(
            context = RuntimeEnvironment.getApplication().applicationContext,
            appDao = dao,
            appDatabase = db,
            permissionGate = testPermissionGate,
            clock = clock,
        )

        val routeDraft = com.ticketreminder.core.RouteDraft(
            trainNumber = "12009",
            name = "Test Express",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(6, 10),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = com.ticketreminder.core.TravelClass.CHAIR_CAR,
            tatkalEnabled = false,
            routeId = dao.observeTrip(tripId).first()!!.routeId,
        )
        val reminders = com.ticketreminder.core.ReminderEngine.compute(
            route = routeDraft,
            journeyDate = LocalDate.parse("2026-01-20"),
            clock = clock,
        )

        // All 3 reminders should be SKIPPED
        assertThat(reminders.size, equalTo(3))
        assertThat(reminders.count { it.state == AlertState.SKIPPED }, equalTo(3))

        // Schedule
        scheduler.schedule(tripId, reminders)

        // Verify 0 alarms registered
        val scheduledAlarms = shadowAlarmManager.getScheduledAlarms()
        assertThat(scheduledAlarms.size, equalTo(0))

        // Verify DB states updated to SKIPPED for SKIPPED reminders
        val trip = dao.observeTrip(tripId).first()!!
        assertThat(trip.arpState, equalTo(AlertState.SKIPPED))
        assertThat(trip.bookingState, equalTo(AlertState.SKIPPED))
        assertThat(trip.chartState, equalTo(AlertState.SKIPPED))

        // isDegraded should be false (permission was available, just no reminders to schedule)
        assertThat(scheduler.isDegraded, equalTo(false))
    }

    @Test
    fun `schedule_mixedPendingAndSkipped_onlyPendingAlarmed`() = runBlocking {
        val tripId = insertTestTrip()

        // Clock set to 2026-01-19 10:00 - ARP (09:00 on 2025-11-20) is past -> SKIPPED
        // BOOKING (07:55 on 2025-11-21) is past -> SKIPPED
        // CHART (2026-01-19 20:00) is future -> PENDING
        val clock = fixedClock("2026-01-19", "10:00", IST)

        val scheduler = ExactAlarmScheduler(
            context = RuntimeEnvironment.getApplication().applicationContext,
            appDao = dao,
            appDatabase = db,
            permissionGate = testPermissionGate,
            clock = clock,
        )

        val routeDraft = com.ticketreminder.core.RouteDraft(
            trainNumber = "12009",
            name = "Test Express",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(6, 10),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = com.ticketreminder.core.TravelClass.CHAIR_CAR,
            tatkalEnabled = false,
            routeId = dao.observeTrip(tripId).first()!!.routeId,
        )
        val reminders = com.ticketreminder.core.ReminderEngine.compute(
            route = routeDraft,
            journeyDate = LocalDate.parse("2026-01-20"),
            clock = clock,
        )

        // DEBUG: Print actual states
        reminders.forEach { r -> println("DEBUG_MIXED: ${r.type} fireAt=${r.fireAt} state=${r.state} clock.now=${clock.now}") }

        // ARP and BOOKING should be SKIPPED, CHART should be PENDING
        val arp = reminders.first { it.type == ReminderType.ARP }
        val booking = reminders.first { it.type == ReminderType.BOOKING }
        val chart = reminders.first { it.type == ReminderType.CHART }

        if (arp.state != AlertState.SKIPPED) {
            throw AssertionError("Expected ARP=SKIPPED, got ${arp.state}")
        }
        if (booking.state != AlertState.SKIPPED) {
            throw AssertionError("Expected BOOKING=SKIPPED, got ${booking.state}")
        }
        if (chart.state != AlertState.PENDING) {
            throw AssertionError("Expected CHART=PENDING, got ${chart.state}")
        }

        // Schedule
        scheduler.schedule(tripId, reminders)

        // Verify exactly 1 alarm registered (only CHART)
        val scheduledAlarms = shadowAlarmManager.getScheduledAlarms()
        assertThat(scheduledAlarms.size, equalTo(1))

        val expectedMillis = chart.fireAt.toInstant().toEpochMilli()
        val expectedRequestCode = (tripId * 10 + ReminderType.CHART.ordinal).toInt()

        val matched = scheduledAlarms.any { alarm ->
            val intent = Shadows.shadowOf(alarm.operation).savedIntent
            intent?.getLongExtra(AlarmReceiver.EXTRA_FIRE_AT_MILLIS, -1L) == expectedMillis &&
            intent?.getIntExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, -1) == expectedRequestCode
        }
        assertThat("CHART alarm not found with correct params", matched, equalTo(true))

        // Verify DB states - SKIPPED reminders update Trip state to SKIPPED, CHART becomes SCHEDULED
        val trip = dao.observeTrip(tripId).first()!!
        if (trip.arpState != AlertState.SKIPPED) {
            throw AssertionError("Expected arpState=SKIPPED, got ${trip.arpState}")
        }
        if (trip.bookingState != AlertState.SKIPPED) {
            throw AssertionError("Expected bookingState=SKIPPED, got ${trip.bookingState}")
        }
        if (trip.chartState != AlertState.SCHEDULED) {
            throw AssertionError("Expected chartState=SCHEDULED, got ${trip.chartState}")
        }
    }

    @Test
    fun `cancel_removesAllAlarmsForTrip`() = runBlocking {
        val tripId = insertTestTrip()

        val clock = fixedClock("2026-01-01", "10:00", IST)
        val scheduler = ExactAlarmScheduler(
            context = RuntimeEnvironment.getApplication().applicationContext,
            appDao = dao,
            appDatabase = db,
            permissionGate = testPermissionGate,
            clock = clock,
        )

        val routeDraft = com.ticketreminder.core.RouteDraft(
            trainNumber = "12009",
            name = "Test Express",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(6, 10),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = com.ticketreminder.core.TravelClass.CHAIR_CAR,
            tatkalEnabled = false,
            routeId = dao.observeTrip(tripId).first()!!.routeId,
        )
        val reminders = com.ticketreminder.core.ReminderEngine.compute(
            route = routeDraft,
            journeyDate = LocalDate.parse("2026-03-21"),
            clock = clock,
        )

        // Schedule first
        scheduler.schedule(tripId, reminders)
        var scheduledAlarms = shadowAlarmManager.getScheduledAlarms()
        assertThat(scheduledAlarms.size, equalTo(3))

        // Cancel
        scheduler.cancel(tripId)

        // Verify 0 alarms for this trip
        scheduledAlarms = shadowAlarmManager.getScheduledAlarms()
        val tripAlarms = scheduledAlarms.filter { alarm ->
            val intent = Shadows.shadowOf(alarm.operation).savedIntent
            intent?.getLongExtra(Notifications.EXTRA_TRIP_ID, -1L) == tripId
        }
        assertThat(tripAlarms.size, equalTo(0))
    }

    @Test
    fun `requestCodeScheme_matchesTripIdTimes10PlusOrdinal`() = runBlocking {
        val tripId = insertTestTrip()

        val clock = fixedClock("2026-01-01", "10:00", IST)
        val scheduler = ExactAlarmScheduler(
            context = RuntimeEnvironment.getApplication().applicationContext,
            appDao = dao,
            appDatabase = db,
            permissionGate = testPermissionGate,
            clock = clock,
        )

        val routeDraft = com.ticketreminder.core.RouteDraft(
            trainNumber = "12009",
            name = "Test Express",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(6, 10),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = com.ticketreminder.core.TravelClass.CHAIR_CAR,
            tatkalEnabled = false,
            routeId = dao.observeTrip(tripId).first()!!.routeId,
        )
        val reminders = com.ticketreminder.core.ReminderEngine.compute(
            route = routeDraft,
            journeyDate = LocalDate.parse("2026-03-21"),
            clock = clock,
        )

        scheduler.schedule(tripId, reminders)

        val scheduledAlarms = shadowAlarmManager.getScheduledAlarms()

        for (reminder in reminders) {
            val expectedRequestCode = (tripId * 10 + reminder.type.ordinal).toInt()
            val matched = scheduledAlarms.any { alarm ->
                val intent = Shadows.shadowOf(alarm.operation).savedIntent
                intent?.getIntExtra(Notifications.EXTRA_ORIGINAL_REQUEST_CODE, -1) == expectedRequestCode
            }
            assertThat("Request code for ${reminder.type} should be ${expectedRequestCode}", matched, equalTo(true))
        }
    }

    @Test
    fun `rescheduleAllPending_recomputesAndReschedules`() = runBlocking {
        val tripId = insertTestTrip()

        // Initial clock: 2026-01-01, all reminders PENDING
        val clock1 = fixedClock("2026-01-01", "10:00", IST)
        val scheduler1 = ExactAlarmScheduler(
            context = RuntimeEnvironment.getApplication().applicationContext,
            appDao = dao,
            appDatabase = db,
            permissionGate = testPermissionGate,
            clock = clock1,
        )

        val routeDraft = com.ticketreminder.core.RouteDraft(
            trainNumber = "12009",
            name = "Test Express",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(6, 10),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = com.ticketreminder.core.TravelClass.CHAIR_CAR,
            tatkalEnabled = false,
            routeId = dao.observeTrip(tripId).first()!!.routeId,
        )
        val reminders1 = com.ticketreminder.core.ReminderEngine.compute(
            route = routeDraft,
            journeyDate = LocalDate.parse("2026-03-21"),
            clock = clock1,
        )
        scheduler1.schedule(tripId, reminders1)

        // Verify 3 alarms scheduled
        var scheduledAlarms = shadowAlarmManager.getScheduledAlarms()
        assertThat(scheduledAlarms.size, equalTo(3))

        // Now simulate boot with a later clock where ARP and BOOKING are past
        // New clock: 2026-03-20 10:00 (ARP and BOOKING are past, CHART still future)
        val clock2 = fixedClock("2026-03-20", "10:00", IST)
        val scheduler2 = ExactAlarmScheduler(
            context = RuntimeEnvironment.getApplication().applicationContext,
            appDao = dao,
            appDatabase = db,
            permissionGate = testPermissionGate,
            clock = clock2,
        )

        // rescheduleAllPending should fetch pending trips and recompute
        scheduler2.rescheduleAllPending()

        // Should have only 1 alarm now (CHART)
        scheduledAlarms = shadowAlarmManager.getScheduledAlarms()
        assertThat(scheduledAlarms.size, equalTo(1))

        val matched = scheduledAlarms.any { alarm ->
            val shadowPendingIntent = Shadows.shadowOf(alarm.operation)
            val intent = shadowPendingIntent.savedIntent
            intent?.getIntExtra(Notifications.EXTRA_REMINDER_TYPE, -1) == ReminderType.CHART.ordinal
        }
        assertThat("Only CHART alarm should remain", matched, equalTo(true))
    }

    @Test
    fun `schedule_permissionDenied_noExactAlarms_workManagerEnqueued_isDegradedTrue`() = runBlocking {
        val tripId = insertTestTrip()

        val clock = fixedClock("2026-01-01", "10:00", IST)

        // Custom PermissionGate that denies exact alarms
        val denyPermissionGate = object : PermissionGate {
            override fun canScheduleExact(context: Context): Boolean = false
        }

        val scheduler = ExactAlarmScheduler(
            context = RuntimeEnvironment.getApplication().applicationContext,
            appDao = dao,
            appDatabase = db,
            permissionGate = denyPermissionGate,
            clock = clock,
        )

        val routeDraft = com.ticketreminder.core.RouteDraft(
            trainNumber = "12009",
            name = "Test Express",
            fromStationCode = "NDLS",
            toStationCode = "BCT",
            departureTime = LocalTime.of(6, 10),
            arrivalTime = LocalTime.of(8, 35),
            travelClass = com.ticketreminder.core.TravelClass.CHAIR_CAR,
            tatkalEnabled = false,
            routeId = dao.observeTrip(tripId).first()!!.routeId,
        )
        val reminders = com.ticketreminder.core.ReminderEngine.compute(
            route = routeDraft,
            journeyDate = LocalDate.parse("2026-03-21"),
            clock = clock,
        )

        // Should have 3 reminders (ARP, BOOKING, CHART), all PENDING
        assertThat(reminders.size, equalTo(3))
        assertThat(reminders.count { it.state == AlertState.PENDING }, equalTo(3))

        // Schedule with permission denied
        scheduler.schedule(tripId, reminders)

        // Verify 0 exact alarms registered
        val scheduledAlarms = shadowAlarmManager.getScheduledAlarms()
        assertThat(scheduledAlarms.size, equalTo(0))

        // Verify WorkManager work enqueued for all 3 reminders
        val workManager = WorkManager.getInstance(RuntimeEnvironment.getApplication().applicationContext)
        for (reminder in reminders) {
            val workName = ReminderWorker.uniqueWorkName(tripId, reminder.type)
            val workInfo = workManager.getWorkInfosForUniqueWork(workName).get()
            assertThat("WorkManager work for ${reminder.type} should be enqueued", workInfo.isNotEmpty(), `is`(true))
            assertThat("Work should be ENQUEUED or RUNNING", workInfo[0].state.isFinished, `is`(false))
        }

        // Verify DB states flipped to SCHEDULED (even in degraded mode)
        val trip = dao.observeTrip(tripId).first()!!
        assertThat(trip.arpState, equalTo(AlertState.SCHEDULED))
        assertThat(trip.bookingState, equalTo(AlertState.SCHEDULED))
        assertThat(trip.chartState, equalTo(AlertState.SCHEDULED))

        // isDegraded should be true
        assertThat(scheduler.isDegraded, equalTo(true))
    }
}