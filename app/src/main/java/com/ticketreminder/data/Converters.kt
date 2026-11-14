package com.ticketreminder.data

import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Room column converters. Stable, readable encodings chosen deliberately:
 * LocalTime -> seconds-of-day (Long), LocalDate -> ISO-8601 String,
 * Instant -> epochMilli (Long). Nullable sources round-trip to NULL columns.
 */
class Converters {

    // ---- LocalTime <-> seconds of day ----
    @TypeConverter
    fun localTimeToSeconds(value: LocalTime?): Long? = value?.toSecondOfDay()?.toLong()

    @TypeConverter
    fun secondsToLocalTime(seconds: Long?): LocalTime? =
        seconds?.let { LocalTime.ofSecondOfDay(it) }

    // ---- LocalDate <-> ISO-8601 string ----
    @TypeConverter
    fun localDateToIso(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun isoToLocalDate(iso: String?): LocalDate? = iso?.let { LocalDate.parse(it) }

    // ---- Instant <-> epochMilli ----
    @TypeConverter
    fun instantToEpochMilli(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun epochMilliToInstant(millis: Long?): Instant? = millis?.let { Instant.ofEpochMilli(it) }

    // ---- List<String> (TrainSummary.runDays) <-> CSV ----
    @TypeConverter
    fun dayListToCsv(days: List<String>?): String? = days?.joinToString(",")

    @TypeConverter
    fun csvToDayList(csv: String?): List<String> =
        csv?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
}
