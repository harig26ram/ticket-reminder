package com.ticketreminder.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** Read-mostly access to the bundled train/station catalog. */
@Dao
interface CatalogDao {

    /**
     * Number-prefix match (e.g. "12" -> 12009) OR name substring,
     * case-insensitive (SQLite LIKE is ASCII-folded), escaped wildcards,
     * ordered by number, capped at 8.
     */
    @Query(
        """
        SELECT * FROM train_summary
        WHERE num LIKE :q || '%' ESCAPE '\'
           OR name LIKE '%' || :q || '%' ESCAPE '\'
        ORDER BY num
        LIMIT 8
        """,
    )
    suspend fun searchTrains(q: String): List<TrainSummary>

    @Query("SELECT * FROM station_summary WHERE UPPER(code) = UPPER(:code) LIMIT 1")
    suspend fun stationByCode(code: String): StationSummary?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrains(trains: List<TrainSummary>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStations(stations: List<StationSummary>)

    @Query("SELECT COUNT(*) FROM train_summary")
    suspend fun count(): Int
}
