package com.ticketreminder.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Every date/time computation in the app is pinned to Indian Railways time. */
val IST: ZoneId = ZoneId.of("Asia/Kolkata")

/**
 * Travel classes with the AC/non-AC split that drives the Tatkal opening time:
 * AC classes open at 10:00 AM, non-AC at 11:00 AM on D-1.
 */
enum class TravelClass(val isAc: Boolean, val code: String, val displayName: String) {
    ANUBHOG(true, "EA", "Anubhog"),
    FIRST(true, "1A", "First AC"),
    TWO_TIER(true, "2A", "Second AC"),
    THREE_TIER(true, "3A", "Third AC"),
    SLEEPER(false, "SL", "Sleeper"),
    SECOND_SITTING(false, "2S", "Second Sitting"),
    CHAIR_CAR(true, "CC", "AC Chair Car"),
    EXEC_CHAIR(true, "EC", "Executive Chair"),
}

/** Lifecycle of a single alert. [SKIPPED] reminders are never fired late. */
enum class AlertState { PENDING, SCHEDULED, FIRED, SKIPPED }

/**
 * Reminder kinds in scheduler priority order; the ordinal is load-bearing for
 * the later scheduler (requestCode derivation) — do not reorder.
 */
enum class ReminderType { ARP, BOOKING, TATKAL, CHART }

/** Chart-preparation rule set. DEC_2025 = Railway Board Dec-2025 revision. */
enum class ChartRuleVersion { DEC_2025 }

data class Reminder(
    val type: ReminderType,
    val fireAt: ZonedDateTime,
    val title: String,
    val body: String,
    val deepLink: String,
    val routeId: Long,
    val journeyDate: LocalDate,
    val state: AlertState,
)

/**
 * Engine-facing route struct, decoupled from the Room entity. [routeId]
 * defaults to 0 for in-memory drafts; persisted routes pass their real id so
 * emitted [Reminder]s can be traced back to the route that produced them.
 */
data class RouteDraft(
    val trainNumber: String,
    val name: String,
    val fromStationCode: String = "",
    val toStationCode: String = "",
    val departureTime: LocalTime,
    val arrivalTime: LocalTime,
    val travelClass: TravelClass,
    val tatkalEnabled: Boolean,
    val routeId: Long = 0L,
)

/**
 * Injectable clock so the engine is fully deterministic under test.
 * Plain interface (not `fun interface`): Kotlin forbids abstract properties in
 * functional interfaces, and the `val now` shape is what downstream code reads.
 */
interface Clock {
    val now: ZonedDateTime
}

/** Fixed clock helper for tests: wall-clock date/time interpreted in [zone]. */
fun fixedClock(date: String, time: String, zone: ZoneId): Clock = object : Clock {
    override val now: ZonedDateTime = ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), zone)
}
