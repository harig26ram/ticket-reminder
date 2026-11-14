package com.ticketreminder.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/** Cached per-train timetables. */
@Dao
interface ScheduleDao {

    @Query("SELECT * FROM train_schedule WHERE trainNumber = :num")
    suspend fun scheduleByTrain(num: String): TrainSchedule?

    @Upsert
    suspend fun upsertSchedule(schedule: TrainSchedule)
}
