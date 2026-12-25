package com.ticketreminder.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Exported schema JSON lives in app/schemas for migration tests.
 */
@Database(
    entities = [
        Route::class,
        Trip::class,
        TrainSummary::class,
        StationSummary::class,
        TrainSchedule::class,
    ],
    version = 3,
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

        /** Existing journeys have no reported booking status yet. */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN bookingStatus TEXT NOT NULL DEFAULT 'PLANNED'")
            }
        }
    }
}
