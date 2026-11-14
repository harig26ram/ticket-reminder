package com.ticketreminder.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * App database, schema v1. Exported schema JSON lives in app/schemas
 * (committed) for later migration tests.
 */
@Database(
    entities = [
        Route::class,
        Trip::class,
        TrainSummary::class,
        StationSummary::class,
        TrainSchedule::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class, StopListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
    abstract fun catalogDao(): CatalogDao
    abstract fun scheduleDao(): ScheduleDao

    companion object {
        const val NAME: String = "booking.db"
    }
}
