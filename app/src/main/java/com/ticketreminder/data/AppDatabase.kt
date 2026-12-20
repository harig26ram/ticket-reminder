package com.ticketreminder.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * App database, schema v2 (v2 adds station state/coordinates to
 * [StationSummary]). Exported schema JSON lives in app/schemas (committed)
 * for migration tests.
 */
@Database(
    entities = [
        Route::class,
        Trip::class,
        TrainSummary::class,
        StationSummary::class,
        TrainSchedule::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class, StopListConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
    abstract fun catalogDao(): CatalogDao
    abstract fun scheduleDao(): ScheduleDao

    companion object {
        const val NAME: String = "booking.db"

        /** v1 → v2: station catalog gains state, lat, lng (defaults keep old rows valid). */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE station_summary ADD COLUMN state TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE station_summary ADD COLUMN lat REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE station_summary ADD COLUMN lng REAL NOT NULL DEFAULT 0")
            }
        }
    }
}
