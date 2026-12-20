package com.ticketreminder.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Compact bundled-catalog station row. JSON shape matches assets/stations.json:
 * {"code","name","zone","state","lat","lng"}. Zone/state/coordinates can be
 * blank or 0.0 when the source doesn't publish them.
 */
@Serializable
@Entity(
    tableName = "station_summary",
    indices = [
        Index(value = ["name"]),
    ],
)
data class StationSummary(
    @PrimaryKey
    val code: String,
    val name: String,
    @ColumnInfo(name = "zone", defaultValue = "")
    val zone: String,
    @ColumnInfo(name = "state", defaultValue = "")
    val state: String = "",
    @ColumnInfo(name = "lat", defaultValue = "0")
    val lat: Double = 0.0,
    @ColumnInfo(name = "lng", defaultValue = "0")
    val lng: Double = 0.0,
) {
    /** True when the station has usable map coordinates (not 0,0). */
    val hasCoordinates: Boolean
        get() = lat.isFinite() && lng.isFinite() &&
            (kotlin.math.abs(lat) > 0.0001 || kotlin.math.abs(lng) > 0.0001) &&
            lat in -90.0..90.0 && lng in -180.0..180.0
}
