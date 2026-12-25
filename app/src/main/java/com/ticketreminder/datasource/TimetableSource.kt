package com.ticketreminder.datasource

import com.ticketreminder.data.TrainSchedule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Try both remote sources first. A cache miss must preserve the remote failure. */
internal class TimetableSource(
    private val primary: TrainDataSource,
    private val secondary: TrainDataSource,
    private val local: BundledCatalogSource,
) : TrainDataSource {
    override suspend fun searchTrains(query: String) = primary.searchTrains(query)
        .recoverCatching { secondary.searchTrains(query).getOrThrow() }
        .recoverCatching { local.searchTrains(query).getOrThrow() }

    override suspend fun getStation(code: String) = primary.getStation(code)
        .recoverCatching { secondary.getStation(code).getOrThrow() }
        .recoverCatching { local.getStation(code).getOrThrow() }

    override suspend fun getSchedule(trainNumber: String): Result<TrainSchedule> {
        var failure: Throwable? = null
        for (source in listOf(primary, secondary)) {
            currentCoroutineContext().ensureActive()
            val result = source.getSchedule(trainNumber)
            val schedule = result.getOrNull()
            if (schedule == null) {
                val error = result.exceptionOrNull()
                if (error is CancellationException) throw error
                if (failure == null) failure = error
                continue
            }
            val first = schedule.stops.firstOrNull()
            val last = schedule.stops.lastOrNull()
            if (schedule.trainNumber != trainNumber || schedule.stops.size < 2 ||
                first == null || last == null || first.code.isBlank() || last.code.isBlank() ||
                (first.dep ?: first.arr) == null || (last.arr ?: last.dep) == null
            ) continue
            try {
                local.cache(schedule)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A storage failure must not hide a usable timetable.
            }
            return result
        }
        currentCoroutineContext().ensureActive()
        return local.getSchedule(trainNumber).recoverCatching { throw failure ?: it }
    }
}
