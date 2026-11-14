package com.ticketreminder.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.datasource.BundledCatalogSource
import com.ticketreminder.datasource.TrainDataSource
import com.ticketreminder.scheduling.ExactAlarmScheduler
import com.ticketreminder.scheduling.PermissionGate
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Manual DI container. Constructed once per application process (wired by
 * later tasks); owns the [AppDatabase], the injected [Clock] pinned to IST,
 * the [ExactAlarmScheduler], and the [PermissionGate].
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: AppDatabase = Room.databaseBuilder(
        appContext,
        AppDatabase::class.java,
        AppDatabase.NAME,
    ).build()

    val clock: Clock = object : Clock {
        override val now: ZonedDateTime get() = ZonedDateTime.now(IST)
    }

    /** Scheduler for exact alarms with WorkManager fallback. */
    val exactAlarmScheduler: ExactAlarmScheduler = ExactAlarmScheduler(
        context = appContext,
        appDao = database.appDao(),
        appDatabase = database,
        permissionGate = PermissionGate.DEFAULT,
        clock = clock,
    )

    /** Permission gate for SCHEDULE_EXACT_ALARM. */
    val permissionGate: PermissionGate = PermissionGate.DEFAULT

    /** Train data source backed by bundled catalog. */
    val catalogSource: TrainDataSource = BundledCatalogSource(
        catalogDao = database.catalogDao(),
        scheduleDao = database.scheduleDao(),
    )

    init {
        // Catalog pre-population happens once, post-open, in the background:
        // no RoomDatabase.Callback raw-SQL — we insert through the DAO inside
        // a single transaction after checking the table is empty.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            ensureCatalogPopulated(appContext)
        }
    }

    /**
     * Bulk-inserts the bundled catalog on first launch only (count == 0 guard
     * inside the same transaction, so a failed run leaves the DB empty and a
     * retry re-triggers the next launch).
     */
    suspend fun ensureCatalogPopulated(context: Context) {
        database.withTransaction {
            val dao = database.catalogDao()
            if (dao.count() == 0) {
                dao.insertTrains(readAsset(context, ASSET_TRAINS))
                dao.insertStations(readAsset(context, ASSET_STATIONS))
            }
        }
    }

    private inline fun <reified T> readAsset(context: Context, name: String): T {
        val text = context.assets.open(name).use { stream ->
            stream.readBytes().decodeToString()
        }
        return CatalogJson.decodeFromString(text)
    }

    companion object {
        const val ASSET_TRAINS = "trains.json"
        const val ASSET_STATIONS = "stations.json"

        /** Tolerates future asset-shape additions without crashing cold start. */
        internal val CatalogJson: kotlinx.serialization.json.Json =
            kotlinx.serialization.json.Json {
                ignoreUnknownKeys = true
            }
    }
}
