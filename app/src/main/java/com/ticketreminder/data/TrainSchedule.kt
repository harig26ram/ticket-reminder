package com.ticketreminder.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import java.time.LocalTime

/**
 * A timetable halt. Times are LocalTime in IST, serialized as "HH:mm:ss"
 * (ISO-8601); null arr/dep means the train passes without a scheduled stop.
 * [dayOffset] counts arrival days after origin departure (0 = same day).
 */
@Serializable
data class Stop(
    val code: String,
    val name: String,
    @Serializable(with = LocalTimeSerializer::class)
    val arr: LocalTime?,
    @Serializable(with = LocalTimeSerializer::class)
    val dep: LocalTime?,
    val dayOffset: Int,
    val haltMin: Int,
    val platform: String? = null,
)

/** ISO-8601 string codec for kotlinx-serialization of [LocalTime]. */
object LocalTimeSerializer : KSerializer<LocalTime> {
    override val descriptor =
        PrimitiveSerialDescriptor("LocalTime", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: LocalTime) =
        encoder.encodeString(value.toString())

    override fun deserialize(decoder: Decoder): LocalTime =
        LocalTime.parse(decoder.decodeString())
}

/**
 * Cached per-train timetable (fetched on demand, stored as one JSON column).
 * Re-fetching replaces the row via [ScheduleDao.upsertSchedule].
 */
@Entity(tableName = "train_schedule")
data class TrainSchedule(
    @PrimaryKey
    val trainNumber: String,
    val stops: List<Stop>,
) {
    /** Origin of this read, never a property of the stored timetable. */
    @androidx.room.Ignore
    var fromCache: Boolean = false
        internal set
}

/** JSON column codec for [TrainSchedule.stops]. */
class StopListConverter {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter
    fun stopsToJson(stops: List<Stop>?): String? =
        stops?.let { json.encodeToString(ListSerializer(Stop.serializer()), it) }

    @TypeConverter
    fun jsonToStops(payload: String?): List<Stop> =
        if (payload.isNullOrBlank()) {
            emptyList()
        } else {
            json.decodeFromString(ListSerializer(Stop.serializer()), payload)
        }
}
