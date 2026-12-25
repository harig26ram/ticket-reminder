package com.ticketreminder.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Routes + trips persistence. */
@Dao
interface AppDao {

    @Upsert
    suspend fun upsertRoute(route: Route): Long

    @Query("DELETE FROM routes WHERE id = :id")
    suspend fun deleteRoute(id: Long)

    @Query("SELECT * FROM routes ORDER BY createdAt DESC")
    fun observeRoutes(): Flow<List<Route>>

    @Query("SELECT * FROM routes WHERE id = :id")
    suspend fun routeById(id: Long): Route?

    @Upsert
    suspend fun upsertTrip(trip: Trip)

    @Insert
    suspend fun insertTrip(trip: Trip): Long

    @Query("SELECT * FROM trips ORDER BY journeyDate DESC")
    fun observeTrips(): Flow<List<Trip>>

    @Query("SELECT * FROM trips WHERE id = :id")
    fun observeTrip(id: Long): Flow<Trip?>

    /**
     * Trips that still carry at least one non-skipped alert — the scheduler's
     * work list. Fully-skipped trips are never re-armed late.
     */
    @Query(
        """
        SELECT * FROM trips
        WHERE arpState != 'SKIPPED'
           OR bookingState != 'SKIPPED'
           OR tatkalState != 'SKIPPED'
           OR chartState != 'SKIPPED'
        """,
    )
    suspend fun pendingTrips(): List<Trip>
}
