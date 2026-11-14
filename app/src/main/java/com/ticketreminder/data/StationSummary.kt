package com.ticketreminder.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Compact bundled-catalog station row. JSON shape matches assets/stations.json:
 * {"code","name","zone"}. Zone is empty when the source doesn't publish one.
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
)
