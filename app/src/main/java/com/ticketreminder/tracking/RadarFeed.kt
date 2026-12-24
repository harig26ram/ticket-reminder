package com.ticketreminder.tracking

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

internal fun RadarSnapshot.usableAt(now: Instant): Boolean =
    !timestamp.isBefore(now.minusSeconds(1800)) && !timestamp.isAfter(now.plusSeconds(120))

internal class RadarFeed(private val client: OkHttpClient, directory: File) {
    private val file = File(directory, "train-radar.json")
    private var latest: RadarSnapshot? = null

    suspend fun cached(now: Instant = Instant.now()): RadarSnapshot? = withContext(Dispatchers.IO) {
        val saved = latest ?: try {
            parseRadarSnapshot(file.readText())
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        saved?.takeIf { it.usableAt(now) }?.also { latest = it }
    }

    suspend fun refresh(now: Instant = Instant.now()): RadarSnapshot =
        loadRadarSnapshot(client) { snapshot, body ->
            val previous = latest?.takeIf { it.usableAt(now) }
            if (!snapshot.usableAt(now) || (previous != null && snapshot.timestamp < previous.timestamp)) {
                throw RadarException(RadarException.Reason.OUTDATED)
            }
            latest = snapshot
            // Keep one public position report, with no searches or device coordinates.
            try {
                val temp = File.createTempFile("radar-", ".tmp", file.parentFile)
                try {
                    temp.writeText(body)
                    Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } finally {
                    temp.delete()
                }
            } catch (_: IOException) {
                // A full cache must not prevent a successful live update.
            }
        }
}

internal fun radarDelayMs(error: IOException?, failures: Int): Long {
    if (error == null || (error is RadarException && error.reason != RadarException.Reason.UNAVAILABLE)) {
        return 300_000L
    }
    return (15_000L shl (failures - 1).coerceIn(0, 5)).coerceAtMost(300_000L)
}
