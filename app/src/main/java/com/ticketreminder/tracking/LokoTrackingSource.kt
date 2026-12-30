package com.ticketreminder.tracking

import com.ticketreminder.BuildConfig
import com.ticketreminder.core.IST
import com.ticketreminder.data.StationSummary
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** https://loko.devh.in/docs/live-train-status expects the origin departure date. */
class LokoTrackingSource(
    private val client: OkHttpClient,
    private val json: Json,
    private val stationLookup: suspend (String) -> StationSummary?,
) : LiveTrackingSource {
    override val sourceName = "Loko"

    private fun failure(message: String) = TrackingResult.Error(message, userFacing = true)

    override suspend fun track(trainNumber: String, journeyDate: String): TrackingResult =
        withContext(Dispatchers.IO) {
            try {
                val number = trainNumber.trim()
                val origin = try {
                    LocalDate.parse(journeyDate.trim())
                } catch (_: java.time.format.DateTimeParseException) {
                    return@withContext TrackingResult.NoData
                }
                if (number.isEmpty() || !number.all { it.isDigit() }) return@withContext TrackingResult.NoData
                val body = buildJsonObject {
                    put("train_number", number)
                    put("date", origin.toString())
                }
                val request = Request.Builder()
                    .url("https://lokox.devh.in/api/v1/train/live/status")
                    .header("Origin", "https://harig26ram.github.io")
                    .header("User-Agent", "TicketReminder/${BuildConfig.VERSION_NAME} (Android)")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                val payload = client.newCall(request).execute().use { response ->
                    when (response.code) {
                        404 -> return@withContext TrackingResult.NoData
                        401, 403 -> return@withContext failure("Loko declined this lookup. Try again later.")
                        429 -> return@withContext failure("Loko's request limit was reached. Wait a minute before retrying.")
                    }
                    if (!response.isSuccessful) return@withContext failure("Loko returned HTTP ${response.code}. Try again later.")
                    response.body?.string().orEmpty()
                }
                if (payload.trimStart().startsWith("Have a nice day!", ignoreCase = true)) {
                    return@withContext failure("Loko declined this lookup. Try again later.")
                }
                parse(json.parseToJsonElement(payload).jsonObject, number, origin)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                failure("Could not reach Loko. Check your connection and try again.")
            } catch (_: Exception) {
                failure("Could not read Loko's train report. Try again later.")
            }
        }

    private suspend fun parse(data: JsonObject, number: String, origin: LocalDate): TrackingResult {
        val ended = when (data.text("running_status")?.lowercase()) {
            "running" -> false
            "end" -> true
            else -> return TrackingResult.NoData
        }
        if (data.text("start_date") != origin.format(DateTimeFormatter.ofPattern("dd-MM-uuuu")) ||
            (data.text("train_number") ?: number) != number
        ) return TrackingResult.NoData
        val updated = OffsetDateTime.parse(data.text("lastUpdateIsoDate")).toInstant()
        if (updated.atZone(IST).toLocalDate() < origin) return TrackingResult.NoData
        val rows = data.getValue("days_schedule").jsonArray.map { it.jsonObject }
            .sortedBy { it["sno"]?.jsonPrimitive?.intOrNull }
        val currentCode = data.text("curStn")?.uppercase() ?: return TrackingResult.NoData
        val currentIndex = rows.indexOfLast { it.text("station_code")?.uppercase() == currentCode &&
            (ended || it["departed"]?.jsonPrimitive?.booleanOrNull == true) }
            .takeIf { it >= 0 } ?: rows.indexOfFirst { it.text("station_code")?.uppercase() == currentCode }
        if (currentIndex < 0 || (ended && currentIndex != rows.lastIndex)) return TrackingResult.NoData
        val stations = rows.mapIndexed { index, row ->
            val code = row.text("station_code")?.uppercase()?.takeIf { it.isNotBlank() } ?: return TrackingResult.NoData
            val station = try {
                stationLookup(code)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The local catalog only enriches Loko's station codes and coordinates.
                null
            }
            val coordinates = row.coordinates() ?: station?.takeIf { it.hasCoordinates }?.let { it.lat to it.lng }
            val departed = row["departed"]?.jsonPrimitive?.booleanOrNull == true ||
                (index == currentIndex && data["departedCurStn"]?.jsonPrimitive?.booleanOrNull == true)
            val status = when {
                index < currentIndex -> StationStatus.PASSED
                index == currentIndex -> StationStatus.CURRENT
                else -> StationStatus.UPCOMING
            }
            // Loko also puts predicted times in actual_* fields.
            TrackingStation(
                code = code, name = station?.name?.ifBlank { code } ?: code,
                lat = coordinates?.first ?: 0.0, lng = coordinates?.second ?: 0.0,
                scheduledArrival = row.time("sch_arrival_tm"),
                scheduledDeparture = row.time("sch_departure_tm"),
                actualArrival = row.time("actual_arrival_tm")?.takeIf {
                    index <= currentIndex && it.toInstant() <= updated
                },
                actualDeparture = row.time("actual_departure_tm")?.takeIf {
                    index <= currentIndex && departed && it.toInstant() <= updated
                },
                delayMinutes = row[if (departed) "delay_in_departure" else "delay_in_arrival"]
                    ?.jsonPrimitive?.intOrNull ?: 0,
                status = status,
                isHalt = row["stops"]?.jsonPrimitive?.booleanOrNull ?: true,
            )
        }
        val current = stations[currentIndex]
        // Loko's sequence numbers include intermediate stations omitted from some schedules.
        val hint = data["pitstop_next_to_curstn"] as? JsonObject
        val nextCode = (hint?.text("code") ?: hint?.text("station_code"))?.uppercase()
        val nextSequence = hint?.text("sno")?.toIntOrNull()
        val nextIndex = (currentIndex + 1..rows.lastIndex).firstOrNull { index ->
            stations[index].code == nextCode &&
                (nextSequence == null || rows[index].text("sno")?.toIntOrNull() == nextSequence)
        } ?: (currentIndex + 1)
        val next = stations.getOrNull(nextIndex)
        val position = data.coordinates() ?: return TrackingResult.NoData
        val distance = rows[currentIndex]["distance"]?.jsonPrimitive?.doubleOrNull
        val total = rows.last()["distance"]?.jsonPrimitive?.doubleOrNull
        val progress = when {
            ended -> 1f
            total != null && total > 0 && distance != null && distance.isFinite() ->
                (distance / total).toFloat().coerceIn(0f, 1f)
            else -> currentIndex.toFloat() / stations.lastIndex.coerceAtLeast(1)
        }
        return TrackingResult.Success(
            LiveTrainPosition(
                trainNumber = number,
                currentStationCode = current.code, currentStationName = current.name,
                currentLat = position.first, currentLng = position.second,
                speedKmh = 0, // Speed is unavailable in this feed.
                delayMinutes = data["delay"]?.jsonPrimitive?.intOrNull ?: current.delayMinutes,
                lastUpdated = updated,
                nextStationCode = next?.code.orEmpty(), nextStationName = next?.name.orEmpty(),
                estimatedArrivalNext = rows.getOrNull(nextIndex)?.time("actual_arrival_tm")
                    ?: next?.scheduledArrival?.plusMinutes(next.delayMinutes.toLong()),
                progressPercent = progress,
            ),
            stations, sourceName,
        )
    }

    private fun JsonObject.text(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull?.trim()

    private fun JsonObject.time(key: String) = get(key)?.jsonPrimitive?.longOrNull
        ?.takeIf { it > 0 }?.let { Instant.ofEpochSecond(it).atZone(IST) }

    private fun JsonObject.coordinates(): Pair<Double, Double>? {
        val lat = get("lat")?.jsonPrimitive?.doubleOrNull ?: return null
        val lng = get("lng")?.jsonPrimitive?.doubleOrNull ?: return null
        return if (lat in -90.0..90.0 && lng in -180.0..180.0 && (lat != 0.0 || lng != 0.0)) {
            lat to lng
        } else null
    }
}
