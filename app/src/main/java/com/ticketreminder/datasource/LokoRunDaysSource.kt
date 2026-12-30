package com.ticketreminder.datasource

import com.ticketreminder.BuildConfig
import java.io.IOException
import java.time.DayOfWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** The train facts endpoint reports the origin departure weekdays in Sunday-first order. */
internal class LokoRunDaysSource(private val client: OkHttpClient) {
    suspend fun weekdays(trainNumber: String): Set<DayOfWeek>? = withContext(Dispatchers.IO) {
        if (!trainNumberPattern.matches(trainNumber)) return@withContext null
        val request = Request.Builder()
            .url("https://lokox.devh.in/api/v1/train/$trainNumber/facts")
            .header("Origin", "https://harig26ram.github.io")
            .header("User-Agent", "TicketReminder/${BuildConfig.VERSION_NAME} (Android)")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val payload = response.body?.string() ?: return@withContext null
                val facts = Json.parseToJsonElement(payload) as? JsonObject ?: return@withContext null
                if ((facts["train_no"] as? JsonPrimitive)?.contentOrNull != trainNumber) return@withContext null
                val mask = (facts["runs_on"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
                if (mask == null || !weekMaskPattern.matches(mask)) return@withContext null
                DayOfWeek.entries.filterTo(mutableSetOf()) { mask[it.value % 7] == '1' }
                    .takeIf { it.isNotEmpty() }
            }
        } catch (_: IOException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    private companion object {
        val trainNumberPattern = Regex("[0-9]{4,6}")
        val weekMaskPattern = Regex("[01]{7}")
    }
}
