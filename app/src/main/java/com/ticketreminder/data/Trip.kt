package com.ticketreminder.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ticketreminder.core.AlertState
import com.ticketreminder.core.BookingStatus
import java.time.Instant
import java.time.LocalDate

/**
 * One concrete journey (route + date). The four alert lifecycle columns
 * default to PENDING; deleting the parent route cascades.
 */
@Entity(
    tableName = "trips",
    foreignKeys = [
        ForeignKey(
            entity = Route::class,
            parentColumns = ["id"],
            childColumns = ["routeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["routeId", "journeyDate"], name = "index_trips_routeId_journeyDate"),
    ],
)
data class Trip(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "routeId")
    val routeId: Long,
    @ColumnInfo(name = "journeyDate")
    val journeyDate: LocalDate,
    @ColumnInfo(name = "arpState", defaultValue = "PENDING")
    val arpState: AlertState = AlertState.PENDING,
    @ColumnInfo(name = "bookingState", defaultValue = "PENDING")
    val bookingState: AlertState = AlertState.PENDING,
    @ColumnInfo(name = "tatkalState", defaultValue = "PENDING")
    val tatkalState: AlertState = AlertState.PENDING,
    @ColumnInfo(name = "chartState", defaultValue = "PENDING")
    val chartState: AlertState = AlertState.PENDING,
    @ColumnInfo(name = "createdAt")
    val createdAt: Instant,
    /** User-reported ticket status, independent of the booking reminder's [bookingState]. */
    @ColumnInfo(defaultValue = "PLANNED")
    val bookingStatus: BookingStatus = BookingStatus.PLANNED,
)
