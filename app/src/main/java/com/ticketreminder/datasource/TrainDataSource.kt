package com.ticketreminder.datasource

import com.ticketreminder.data.StationSummary
import com.ticketreminder.data.TrainSchedule
import com.ticketreminder.data.TrainSummary

/**
 * Source of catalog data behind search/lookup screens. Implementations use
 * Kotlin's stdlib [Result] (never a custom error type): success carries the
 * row(s), failure carries the cause (cache miss, network error, ...).
 */
interface TrainDataSource {

    /** Number-prefix OR name-contains matches, top 8, ordered by number. */
    suspend fun searchTrains(query: String): Result<List<TrainSummary>>

    /** Full timetable for one train. */
    suspend fun getSchedule(trainNumber: String): Result<TrainSchedule>

    /** Station lookup by code (case-insensitive). */
    suspend fun getStation(code: String): Result<StationSummary>
}
