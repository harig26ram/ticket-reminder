package com.ticketreminder.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

/**
 * Compact bundled-catalog train row (search index). Serializes straight from
 * assets/trains.json during pre-population, so the JSON shape must match:
 * {"num","name","fromCode","fromName","toCode","toName","runDays"}.
 */
@Serializable
@Entity(
    tableName = "train_summary",
    indices = [
        Index(value = ["name"]),
        Index(value = ["fromCode"]),
        Index(value = ["toCode"]),
    ],
)
data class TrainSummary(
    @PrimaryKey
    val num: String,
    val name: String,
    @ColumnInfo(name = "fromCode")
    val fromCode: String,
    @ColumnInfo(name = "fromName")
    val fromName: String,
    @ColumnInfo(name = "toCode")
    val toCode: String,
    @ColumnInfo(name = "toName")
    val toName: String,
    val runDays: List<String>,
)
