package com.ticketreminder.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.TravelClass
import java.time.Instant
import java.time.LocalTime

/**
 * A saved journey pattern (spec §5). Times are train-station times in IST;
 * storage encoding is handled by [Converters].
 */
@Entity(tableName = "routes")
data class Route(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "trainNumber")
    val trainNumber: String,
    @ColumnInfo(name = "fromStationCode")
    val fromStationCode: String,
    @ColumnInfo(name = "toStationCode")
    val toStationCode: String,
    @ColumnInfo(name = "departureTime")
    val departureTime: LocalTime,
    @ColumnInfo(name = "arrivalTime")
    val arrivalTime: LocalTime,
    val travelClass: TravelClass,
    @ColumnInfo(name = "tatkalEnabled", defaultValue = "1")
    val tatkalEnabled: Boolean = true,
    @ColumnInfo(name = "scheduleCached", defaultValue = "0")
    val scheduleCached: Boolean = false,
    @ColumnInfo(name = "createdAt")
    val createdAt: Instant,
)
