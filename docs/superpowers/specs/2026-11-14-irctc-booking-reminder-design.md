# IRCTC Booking Reminder — Design Spec

**Date:** 2026-11-14 (rev 2 — adds lightweight/dynamic/security/Android-17 requirements)
**Status:** Approved → implementation
**Project:** New Android app (native Kotlin, Jetpack Compose, Material 3)
**Goal:** Never miss a train booking window — ARP (60-day), Tatkal (1-day), Chart alerts — for frequent routes between fixed stations.

---

## 1. Problem & Scope

**Problem:** IRCTC booking opens exactly 60 days before journey at 8:00 AM IST. Tatkal opens 1 day before at 10:00 AM (AC) / 11:00 AM (non-AC). Chart preparation follows the Dec-2025 Railway Board rule (10 h before departure, or 8 PM previous night for 5 AM–2 PM trains). User travels frequently on a few fixed routes and needs timely, reliable reminders without manual calendar math.

**v1 Scope (reminders only):**
- Save frequent routes once (train number, stations, class, departure time, Tatkal toggle)
- Pick route + journey date → app computes and schedules 4 precise alerts
- Zero-server, offline-first, no accounts
- Deep-link to IRCTC app/website at booking moment
- Bundled train catalog (4k trains, 9k stations) for instant route search; erail.in fetch for full schedule; Glance widget + Live Update for lock-screen visibility

**Explicitly NOT in v1:** Live running status, seat-availability tracking, PNR status, background polling, iOS, cloud sync.

---

## 2. Verified Railway Rules (Sources)

| Rule | Detail | Sources |
|---|---|---|
| **ARP** | 60 days excluding journey date. Booking opens **8:00 AM IST** on opening day. | traintravelindia.com, hindustancalculator.com, whenismytrain.in, railwise.in |
| **Tatkal** | **1 day before journey**: **10:00 AM AC**, **11:00 AM non-AC** (SL/2S). Same for Premium Tatkal. | easemytrip, checkmypnr, yaatrigan, quickonlinetips |
| **Chart prep** (Railway Board, Dec 2025) | First chart **10 h before departure** for trains departing **after 2 PM or before 5 AM**; for **5 AM–2 PM** departures, chart at **8:00 PM previous night**. Final chart ~30 min before. | Business Standard, Economic Times, railwise.in, confirmroute.com |

> ⚠️ Chart rule changed 3× in 2 years → stored as a configurable rule version in Settings, Dec-2025 default.

---

## 3. Global Constraints (project-wide)

**Lightweight**
- APK ≤ ~6 MB release, debug symbols stripped, R8 full mode
- Dependency budget: AndroidX only (Compose, Room, Glance, WorkManager, Lifecycle, Navigation, kotlinx-coroutines, kotlinx-serialization, OkHttp). **No DI framework** (manual `AppContainer`), no image-loading lib, no analytics, no Firebase.
- Single module `:app` (no dynamic features for a tool this size)

**Dynamic (Material You)**
- M3 dynamic color on Android 12+ (`dynamicDarkColorScheme`/`dynamicLightColorScheme`), branded fallback seed elsewhere
- Full dark mode, edge-to-edge, predictive back, per-app language support (`android:localeConfig`), widget follows dynamic colors
- Adaptive layout: canonical `WindowWidthSizeClass` breakpoints (list-detail on expanders)

**Security (Android 16/17-grade, all OEM brands)**
- `targetSdk`/`compileSdk` = **36** stable baseline (runs on Android 17 devices); bump task to 37 when platform ships stable in SDK manager
- minSdk **26**
- Explicit `android:exported` on every component with an intent filter; minimal exported surface: `MainActivity` (launcher) + widget receiver; alarm/boot receivers `exported=false`
- `POST_NOTIFICATIONS` runtime permission flow (13+); exact-alarm permission flow (12+) with inexact fallback
- `networkSecurityConfig`: `cleartextTrafficPermitted="false"` globally — erail/RailRadar over HTTPS only
- `dataExtractionRules` + `fullBackupContent`: back up Room DB only; exclude any future secrets
- R8/ProGuard full mode with `-dontwarn` minimized; no debug logs in release (`R8 strip`); `debuggable=false`
- No `android:allowBackup="false"` needed — DB is non-sensitive timetable data (backup allowed, audited)
- No WebView (deep links only) → no `file://`/JS-bridge attack surface
- Signed with v2+v3 scheme; keystore local, never committed (`.gitignore`)

**Compatibility (multiple brands)**
- No OEM-specific APIs; stock AndroidX scheduling (AlarmManager + WorkManager safety net) so Samsung/Xiaomi/OnePlus/Vivo/Motorola/Pixel battery managers behave identically
- Boot-receiver re-schedules alarms; `ACTION_TIME_CHANGED`/`ACTION_TIMEZONE_CHANGED` receivers recompute

**Build & tooling (verified on this machine)**
- JDK 21 (Temurin), Android SDK at `%LOCALAPPDATA%\Android\Sdk` (platforms 34–36.1, build-tools 33–37)
- Gradle wrapper (bootstrap in Task 1), version catalog `libs.versions.toml`
- Versions: use latest stable at execution; floors — AGP ≥ 8.13, Kotlin ≥ 2.2 (K2, Compose compiler plugin), Compose BOM ≥ 2025.10, Room ≥ 2.8, Glance ≥ 1.1, WorkManager ≥ 2.10

---

## 4. Architecture

```
app/src/main/java/com/ticketreminder/
├── core/           # pure Kotlin: types, ReminderEngine, ChartRule, Clock port
├── data/           # Room: Route, Trip, TrainCatalog, TrainSchedule, DAOs, AppDatabase
├── datasource/     # TrainDataSource impls: BundledCatalog, ErailSchedule, RailRadarFallback
├── scheduling/     # ExactAlarmScheduler, AlarmReceiver, BootReceiver, PermissionGate, Notifications
├── ui/             # theme, nav, screens (Routes, RouteEditor, NewTrip, TripDetail, Settings, Onboarding)
├── widget/         # Glance widget + Live Update
└── AppContainer    # manual DI
```

Principles: engine is pure & clock-injectable; offline-first; exact alarms with graceful degradation; all date math in `Asia/Kolkata`.

---

## 5. Data Model

```kotlin
enum class TravelClass { ANUBHOG, FIRST, TWO_TIER, THREE_TIER, SLEEPER, SECOND_SITTING, CHAIR_CAR, EXEC_CHAIR }
val TravelClass.isAc: Boolean  // Tatkal timing depends on this

@Entity data class Route(id, name, trainNumber, fromStationCode, toStationCode,
                        departureTime: LocalTime, arrivalTime: LocalTime,
                        travelClass, tatkalEnabled=true, scheduleCached=false, createdAt)

enum class AlertState { PENDING, SCHEDULED, FIRED, SKIPPED }

@Entity data class Trip(id, routeId, journeyDate: LocalDate,
                        arpState, bookingState, tatkalState, chartState: AlertState, createdAt)

@Entity data class TrainSummary(num, name, fromCode, fromName, toCode, toName, runDays) // catalog
@Entity data class StationSummary(code, name, zone)                                     // catalog
@Entity data class TrainSchedule(trainNumber, stops: List<Stop>) // cached erail per-halt data
```

---

## 6. Reminder Engine (pure, fully unit-tested)

```kotlin
enum class ReminderType { ARP, BOOKING, TATKAL, CHART }
data class Reminder(type, fireAt: ZonedDateTime, title, body, deepLink, routeId, journeyDate)

interface Clock { val now: ZonedDateTime }  // injectable, IST default

object ReminderEngine {
    fun compute(route: Route, journeyDate: LocalDate, clock: Clock,
                chartRule: ChartRuleVersion = ChartRuleVersion.DEC_2025): List<Reminder>
    // ARP:    journeyDate-61 @09:00  "Booking opens tomorrow"
    // BOOKING:journeyDate-60 @07:55  "Booking opens in 5 min"
    // TATKAL: journeyDate-1  @(09:00 AC / 10:00 non-AC) — only if route.tatkalEnabled
    // CHART:  ChartRule.chartTime(journeyDate, departureTime)
    // Any reminder with fireAt < clock.now → emitted with SKIPPED state by caller (never fired late)
}

enum class ChartRuleVersion { DEC_2025 }
fun chartTime(journeyDate, depTime): ZonedDateTime =
    if (depTime >= 14:00 || depTime < 05:00) departure.minusHours(10)
    else journeyDate-1 @20:00                // all in Asia/Kolkata
```

---

## 7. Scheduling & Notifications

- `ExactAlarmScheduler.schedule(trip, reminders)` → `setExactAndAllowWhileIdle` per reminder (unique requestCode = tripId*10+typeOrdinal)
- `AlarmReceiver` (exported=false) → notification + widget update; actions: Open IRCTC (deep link), Snooze 5 min, Dismiss
- `BootReceiver` (exported=false) → re-schedule all pending
- Permission gate: `canScheduleExactAlarms()`; if false → WorkManager inexact fallback + persistent banner
- Channels: `booking_critical`, `tatkal_critical` (HIGH, sound+vibrate), `chart_info`, `arp_info` (DEFAULT, silent)

---

## 8. Data Sources

```kotlin
interface TrainDataSource {
    suspend fun searchTrains(query: String): Result<List<TrainSummary>>
    suspend fun getSchedule(trainNumber: String): Result<TrainSchedule>
    suspend fun getStation(code: String): Result<StationSummary>
}
```
1. **BundledCatalogSource** (primary, offline): Room pre-populated from `assets/trains.json` + `stations.json` (4,022 trains / 9,109 stations, extracted from Railly repo)
2. **ErailScheduleSource**: port of Railly's `erail.ts` (HTTPS), one-time fetch at route save, cached
3. **RailRadarFallbackSource**: railradar.in REST, fallback/cross-check
> Network only on route save; reminders never need network.

---

## 9. UI (Compose M3, motion tokens)

Screens: **Routes** (staggered cards, swipe-delete, FAB) · **RouteEditor** (catalog autocomplete 300 ms debounce, erail fetch skeleton, Tatkal toggle) · **NewTrip** (route picker, date picker, reminder timeline preview) · **TripDetail** (live countdown timeline, fired alerts dimmed, IRCTC deep-link) · **Settings** (chart rule version, exact-alarm status, locale) · **Onboarding** (3-page pager: welcome → exact-alarm permission → widget setup).

Design: brand seed `#006D77` + dynamic color; motion: `cubicBezier(0.2,0,0,1)`, 300 ms, 50 ms stagger; haptics on save/dismiss; predictive back; list-detail on wide screens.

---

## 10. Widget (Glance) + Live Update

2×2 resizable: train badge, next reminder countdown, "Open IRCTC" action. Updates on: trip save, reminder fire, app open, `ACTION_TIMEZONE_CHANGED`, daily 04:00. Lock-screen/Live-Update push via `GlanceAppWidgetReceiver`.

---

## 11. Testing

| Layer | Tool |
|---|---|
| ReminderEngine (100% branches: D-61/60, AC/non-AC, 5AM–2PM vs 10h, leap year, past-date skip, TZ) | JUnit + fixed Clock |
| Room DAOs + migration | room-testing, in-memory |
| Data sources | MockWebServer, MockK |
| Scheduling | Robolectric + AlarmManager shadow |
| UI | Compose UI tests, light/dark screenshot goldens |
| CI | GitHub Actions: `./gradlew test lint` on JDK 21 |

---

## 12. Open Questions / v1.1+
PNR card · live running status · seat-availability model · OSM map · export/import · Wear tile.

---

## 13. Appendix: Catalog Extraction

Railly `src/data/`: `trains.json` (4,022), `stations.json` (9,109 — 42 aliased dupes), `seed-trains.json` (12 full schedules). One-time Node script transforms → `app/src/main/assets/`. Room pre-population via `RoomDatabase.Callback`.
