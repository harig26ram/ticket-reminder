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

    /** Treat punctuation literally when searching by code, name or region. */
    suspend fun searchStations(q: String, limit: Int = 50): List<StationSummary> {
        val query = q.trim()
        val escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return searchStationRows(query, escaped, limit)
    }

    @Query(
        """
        SELECT * FROM station_summary
        WHERE code LIKE :escaped || '%' ESCAPE '\'
           OR name LIKE '%' || :escaped || '%' ESCAPE '\'
           OR state LIKE '%' || :escaped || '%' ESCAPE '\'
        ORDER BY
            CASE WHEN UPPER(code) = UPPER(:query) THEN 0
                 WHEN code LIKE :escaped || '%' ESCAPE '\' THEN 1
                 WHEN name LIKE :escaped || '%' ESCAPE '\' THEN 2
                 WHEN name LIKE '%' || :escaped || '%' ESCAPE '\' THEN 3
                 ELSE 4 END,
            name
        LIMIT :limit
        """
    )
    suspend fun searchStationRows(query: String, escaped: String, limit: Int): List<StationSummary>

    @Query("SELECT * FROM station_summary ORDER BY name LIMIT :limit")
    suspend fun listStations(limit: Int = 100): List<StationSummary>

    /** Stations that have usable map coordinates, ordered by name. */
    @Query("SELECT * FROM station_summary WHERE (lat != 0.0 OR lng != 0.0) ORDER BY name LIMIT :limit")
    suspend fun listStationsWithCoordinates(limit: Int = 500): List<StationSummary>

    /** Stations without usable coordinates, ordered by name. */
    @Query("SELECT * FROM station_summary WHERE lat = 0.0 AND lng = 0.0 ORDER BY name LIMIT :limit")
    suspend fun listStationsWithoutCoordinates(limit: Int = 500): List<StationSummary>

    /** Every station with map coordinates (used to plot the station map). */
    @Query("SELECT * FROM station_summary WHERE (lat != 0.0 OR lng != 0.0) ORDER BY name")
    suspend fun allStationsWithCoordinates(): List<StationSummary>

    /** Every station without coordinates (available for tracking, no 3D preview). */
    @Query("SELECT * FROM station_summary WHERE lat = 0.0 AND lng = 0.0 ORDER BY name")
    suspend fun allStationsWithoutCoordinates(): List<StationSummary>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrains(trains: List<TrainSummary>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStations(stations: List<StationSummary>)

    @Query("SELECT COUNT(*) FROM train_summary")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM station_summary")
    suspend fun countStations(): Int

    @Query("SELECT COUNT(*) FROM station_summary WHERE (lat != 0.0 OR lng != 0.0)")
    suspend fun countStationsWithCoordinates(): Int
}
