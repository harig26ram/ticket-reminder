package com.ticketreminder.datasource

import com.ticketreminder.data.CatalogDao
import com.ticketreminder.data.ScheduleDao
import com.ticketreminder.data.StationSummary
import com.ticketreminder.data.TrainSchedule
import com.ticketreminder.data.TrainSummary

/**
 * [TrainDataSource] backed by the bundled Room catalog. Search hits the
 * pre-populated train_summary table only; [getSchedule] reads the
 * ScheduleDao cache only. The remote sources refresh it after successful lookups.
 */
class BundledCatalogSource(
    private val catalogDao: CatalogDao,
    private val scheduleDao: ScheduleDao,
) : TrainDataSource {

    override suspend fun searchTrains(query: String): Result<List<TrainSummary>> = runCatching {
        if (query.isBlank()) {
            emptyList()
        } else {
            // Escape LIKE wildcards so user input like "100%" is literal.
            val escaped = query
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
            catalogDao.searchTrains(escaped)
        }
    }

    override suspend fun getSchedule(trainNumber: String): Result<TrainSchedule> = runCatching {
        scheduleDao.scheduleByTrain(trainNumber)?.apply { fromCache = true }
            ?: error("No cached schedule for train $trainNumber")
    }

    internal suspend fun cache(schedule: TrainSchedule) = scheduleDao.upsertSchedule(schedule)

    override suspend fun getStation(code: String): Result<StationSummary> = runCatching {
        catalogDao.stationByCode(code)
            ?: error("No station with code $code")
    }
}
