package com.ticketreminder.data

import android.content.Context
import android.content.SharedPreferences
import android.preference.PreferenceManager
import androidx.room.Room
import androidx.room.withTransaction
import com.ticketreminder.core.Clock
import com.ticketreminder.core.IST
import com.ticketreminder.datasource.BundledCatalogSource
import com.ticketreminder.datasource.ErailScheduleSource
import com.ticketreminder.datasource.RailRadarFallbackSource
import com.ticketreminder.datasource.TrainDataSource
import com.ticketreminder.scheduling.ExactAlarmScheduler
import com.ticketreminder.scheduling.PermissionGate
import com.ticketreminder.update.UpdateChecker
import com.ticketreminder.update.UpdateCoordinator
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient

/**
 * Manual DI container. Constructed once per application process (wired by
 * later tasks); owns the [AppDatabase], the injected [Clock] pinned to IST,
 * the [ExactAlarmScheduler], the [PermissionGate], [SharedPreferences],
 * and the network schedule source (erail-first, railradar-fallback).
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    val database: AppDatabase = Room.databaseBuilder(
        appContext,
        AppDatabase::class.java,
        AppDatabase.NAME,
    )
        .addMigrations(AppDatabase.MIGRATION_1_2)
        .build()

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

    /** SharedPreferences for lightweight persistence (onboarding flag, chart rule, etc.). */
    val prefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(appContext)

    val themeMode: MutableStateFlow<String> = MutableStateFlow(
        prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM",
    )

    fun setThemeMode(mode: String) {
        prefs.edit().putString("theme_mode", mode).apply()
        themeMode.value = mode
    }

    /** OkHttpClient singleton: HTTPS only, 10s connect/read timeouts. */
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10_000, TimeUnit.MILLISECONDS)
        .readTimeout(10_000, TimeUnit.MILLISECONDS)
        .build()

    /** Json for kotlinx.serialization (ignore unknown keys for forward compat). */
    val json: Json = Json { ignoreUnknownKeys = true }

    /** Update checker: fetches latest GitHub Release for auto-update. */
    val updateChecker: UpdateChecker = UpdateChecker(
        client = httpClient,
        json = json,
        repo = com.ticketreminder.BuildConfig.GITHUB_REPO,
    )

    /** Update coordinator: manages check → dialog → download → install flow. */
    val updateCoordinator: UpdateCoordinator = UpdateCoordinator(
        context = appContext,
        checker = updateChecker,
        prefs = prefs,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
    )

    /** Primary schedule source: erail.in (HTML/JSON-ish two-step flow). */
    private val erailSource: TrainDataSource = ErailScheduleSource(httpClient, json)

    private val railRadarApiKey: String = com.ticketreminder.BuildConfig.RAILRADAR_API_KEY

    /** Fallback schedule source: RailRadar REST API (requires API key). */
    private val railRadarSource: TrainDataSource = RailRadarFallbackSource(
        client = httpClient,
        json = json,
        apiKey = railRadarApiKey,
    )

    /** Live tracking source: RailRadar first, on failure fall back to NTES. */
    val trackingSource: com.ticketreminder.tracking.LiveTrackingSource =
        com.ticketreminder.tracking.CompositeTrackingSource(
            listOf(
                com.ticketreminder.tracking.RailRadarTrackingSource(
                    client = httpClient,
                    json = json,
                    apiKey = railRadarApiKey,
                    stationLookup = { code ->
                        database.catalogDao().stationByCode(code)
                            ?.takeIf { it.hasCoordinates }
                            ?.let { it.lat to it.lng }
                    },
                ),
                com.ticketreminder.tracking.NtesTrackingSource(httpClient),
            )
        )

    /** Composite: erail first, on failure fall back to RailRadar. */
    val scheduleSource: TrainDataSource = object : TrainDataSource {
        override suspend fun searchTrains(query: String): Result<List<com.ticketreminder.data.TrainSummary>> =
            erailSource.searchTrains(query).recoverCatching { railRadarSource.searchTrains(query).getOrThrow() }

        override suspend fun getSchedule(trainNumber: String): Result<com.ticketreminder.data.TrainSchedule> =
            erailSource.getSchedule(trainNumber).recoverCatching { railRadarSource.getSchedule(trainNumber).getOrThrow() }

        override suspend fun getStation(code: String): Result<com.ticketreminder.data.StationSummary> =
            erailSource.getStation(code).recoverCatching { railRadarSource.getStation(code).getOrThrow() }
    }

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
     * retry re-triggers the next launch). Upgraded installs whose station rows
     * still lack coordinates are refreshed once from the enriched asset.
     */
    suspend fun ensureCatalogPopulated(context: Context) {
        database.withTransaction {
            val dao = database.catalogDao()
            if (dao.count() == 0) {
                dao.insertTrains(readAsset(context, ASSET_TRAINS))
            }
            if (dao.countStations() == 0 || dao.countStationsWithCoordinates() == 0) {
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
        internal val CatalogJson: Json = Json { ignoreUnknownKeys = true }
    }
}