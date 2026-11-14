# IRCTC Booking Reminder — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship v1 of the IRCTC Booking Reminder Android app — 4 precise reminders (ARP / booking-morning / Tatkal / chart), saved routes, bundled train catalog, Glance widget — lightweight and security-hardened for Android 16/17 devices across all OEM brands.

**Architecture:** Single `:app` module. Pure-Kotlin `core/` (ReminderEngine, clock-injectable) ← tested with JVM JUnit. Room data layer with asset pre-populated catalog. AlarmManager exact alarms + WorkManager fallback. Compose M3 UI with dynamic color. Manual DI via `AppContainer` (no DI framework).

**Tech Stack:** Kotlin 2.x (K2), Jetpack Compose (Material 3), Room, Glance, WorkManager, Navigation-Compose, kotlinx-serialization, OkHttp (HTTPS only), R8 full mode. JDK 21.

**Spec:** `docs/superpowers/specs/2026-11-14-irctc-booking-reminder-design.md`

## Global Constraints (every task implicitly includes these)

- **Verified env:** JDK 21 at `C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot`. Android SDK: `%LOCALAPPDATA%\Android\Sdk` (platforms android-34..36.1, build-tools 33.0.1..37.0.0). Node 24, Git 2.55. **No gradle CLI** — bootstrap wrapper in Task 1. Shell is PowerShell on Windows.
- compileSdk **36**, targetSdk **36**, minSdk **26** (bump-to-37 is a later optional task; app runs on Android 17 devices).
- Dependency budget (AndroidX only): compose-bom, activity-compose, navigation-compose, lifecycle(-compose), room, glance-appwidget, work-runtime-ktx, kotlinx-coroutines, kotlinx-serialization-json, okhttp. **No** Hilt/Koin, no Firebase, no image loaders, no analytics, no accompanist.
- All date/time math in `ZoneId.of("Asia/Kolkata")`. Never use device default zone.
- Every component with an intent filter gets explicit `android:exported`. Exported set: MainActivity (launcher) + GlanceWidgetReceiver only. AlarmReceiver/BootReceiver: `exported=false`.
- Network: HTTPS only (`networkSecurityConfig` denies cleartext globally).
- Every task: TDD where a unit of logic exists, `./gradlew` verification, then a focused `git commit`.
- Use latest stable library versions at execution time (resolve via Gradle version-catalog + google() maven); floors: AGP ≥ 8.13, Kotlin ≥ 2.2, Compose BOM ≥ 2025.10, Room ≥ 2.8, Glance ≥ 1.1, WorkManager ≥ 2.10. Record resolved versions in `gradle/libs.versions.toml` and commit them.

---

### Task 1: Project scaffold — buildable empty app

**Files:**
- Create: `.gitignore`, `settings.gradle.kts`, `build.gradle.kts` (root), `gradle.properties`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/xml/network_security_config.xml`, `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/res/xml/locales_config.xml`, `app/src/main/java/com/ticketreminder/MainActivity.kt`, minimal launcher icon (adaptive icon XML + vector), `app/src/main/res/values/themes.xml`, `app/src/main/res/values/strings.xml`
- Test: build only (no unit tests yet)

**Interfaces:**
- Produces: package namespace `com.ticketreminder`; `MainActivity` host for future Compose nav; gradle tasks `assembleDebug`, `testDebugUnitTest`, `lint`.

- [ ] **Step 1: Bootstrap Gradle wrapper.** Gradle CLI is absent. Download gradle binary distribution (latest 8.x stable) to `%TEMP%`, unzip to `D:\tools\gradle`, run `gradle wrapper --gradle-version <latest-8.x>` (or 9.x if wrapper-compatible) inside the project root, delete the downloaded distribution afterwards. Verify `.\gradlew.bat --version` prints the distribution and "JVM: 21.0.11".
- [ ] **Step 2: Write version catalog** `gradle/libs.versions.toml` with the dependency budget above (resolve latest stable versions live from google()/mavenCentral during this task; floors in Global Constraints).
- [ ] **Step 3: Write gradle files** — root `build.gradle.kts` (plugins alias declaration), `settings.gradle.kts` (single `:app`, google()+mavenCentral repos), `app/build.gradle.kts` with:
  ```kotlin
  android {
      namespace = "com.ticketreminder"
      compileSdk = 36
      defaultConfig { applicationId = "com.ticketreminder"; minSdk = 26; targetSdk = 36
                      versionCode = 1; versionName = "1.0.0" }
      buildTypes {
          release { isMinifyEnabled = true; isShrinkResources = true
                    proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }
      }
      buildFeatures { compose = true }
      // K2: apply kotlin("plugin.compose"), kotlin("plugin.serialization") in plugins block
  }
  ```
- [ ] **Step 4: Manifest + security XML.** Manifest: `MainActivity` exported=true (launcher intent), `theme`, `networkSecurityConfig="@xml/network_security_config"`, `allowBackup="true"` + `fullBackupContent="@xml/backup_rules"` + `dataExtractionRules="@xml/data_extraction_rules"`, `android:localeConfig="@xml/locales_config"`, `label="@string/app_name"`. Permissions declared (SCHEDULE_EXACT_ALARM, RECEIVE_BOOT_COMPLETED, INTERNET, ACCESS_NETWORK_STATE, VIBRATE, POST_NOTIFICATIONS). `network_security_config.xml`: `<base-config cleartextTrafficPermitted="false"/>`. `backup_rules.xml`/`data_extraction_rules.xml`: exclude nothing yet (add comment marker). `locales_config.xml`: en-IN + en. Minimal adaptive icon (any monochrome vector, e.g. clock glyph).
- [ ] **Step 5: MainActivity** with `setContent { MaterialTheme { Text("Booking Reminder") } }` + `enableEdgeToEdge()`.
- [ ] **Step 6: Verify build.** Run `.\gradlew.bat assembleDebug lint` — expect BUILD SUCCESSFUL (lint may warn on missing tests; acceptable here, must not error).
- [ ] **Step 7: Commit** `chore: project scaffold — empty Compose app, security manifests, wrapper`.

---

### Task 2: ReminderEngine — pure TDD core

**Files:**
- Create: `app/src/main/java/com/ticketreminder/core/Types.kt` (TravelClass, AlertState, ReminderType, Reminder, Clock interface + `fixedClock` helper, ChartRuleVersion), `app/src/main/java/com/ticketreminder/core/ReminderEngine.kt`, `app/src/main/java/com/ticketreminder/core/ChartRule.kt`
- Test: `app/src/test/java/com/ticketreminder/core/ReminderEngineTest.kt`

**Interfaces:**
- Consumes: nothing (pure).
- Produces: `TravelClass` enum with `val isAc: Boolean`; `data class Reminder(type, fireAt: ZonedDateTime, title, body, deepLink, routeId: Long, journeyDate: LocalDate)`; `object ReminderEngine.compute(route: RouteDraft, journeyDate: LocalDate, clock: Clock, chartRule: ChartRuleVersion = DEC_2025): List<Reminder>`; `fun chartTime(journeyDate: LocalDate, depTime: LocalTime): ZonedDateTime`. `RouteDraft` = engine-facing struct (trainNumber, name, departureTime, travelClass, tatkalEnabled) decoupled from Room.

- [ ] **Step 1: Write failing tests** (complete test file, IST zone explicit in every assertion):
  ```kotlin
  class ReminderEngineTest {
      private val ist = ZoneId.of("Asia/Kolkata")
      private fun clockAt(date: String, time: String) = fixedClock(date, time, ist)

      @Test fun `arp alert fires at 09_00 on D-61`() {
          val route = draft(trainNumber = "12009", dep = "06:10", cls = TravelClass.CHAIR_CAR, tatkal = false)
          val rems = ReminderEngine.compute(route, LocalDate.of(2026, 1, 20), clockAt("2026-01-01", "10:00"))
          val arp = rems.first { it.type == ReminderType.ARP }
          assertEquals(ZonedDateTime.of(2026, 1, 19, 9, 0, 0, 0, ist), arp.fireAt)
      }
      @Test fun `booking alert fires at 07_55 on D-60`() { /* same pattern, expect 2026-01-20T07:55 */ }
      @Test fun `tatkal AC alert 09_00 on D-1`() { /* cls = THREE_TIER; expect 2026-01-19T09:00 */ }
      @Test fun `tatkal non-AC alert 10_00 on D-1`() { /* cls = SLEEPER; expect 2026-01-19T10:00 */ }
      @Test fun `tatkal omitted when disabled`() { /* tatkal=false → no TATKAL reminder */ }
      @Test fun `chart 10h before for 15_00 departure`() { /* dep 15:00 → chart at D 05:00 same day */ }
      @Test fun `chart 10h before for 04_30 departure`() { /* dep 04:30 → chart D-1 18:30 */ }
      @Test fun `chart 20_00 previous night for 09_00 departure`() { /* dep 09:00 → D-1 20:00 */ }
      @Test fun `leap year D-61`() { /* journey 2028-03-01 → ARP 2027-12-30T09:00 */ }
      @Test fun `past reminders returned with isSkipped true`() {
          // clock after fireAt → engine emits Reminder with `state = AlertState.SKIPPED` (Reminder has `state` field)
      }
      @Test fun `all times pinned to IST regardless of device zone`() {
          // clock built with ZoneId.of("Europe/Paris") must still produce IST fireAt
      }
  }
  ```
- [ ] **Step 2: Run** `.\gradlew.bat testDebugUnitTest --tests "com.ticketreminder.core.ReminderEngineTest"` → expect **compile failure** (types don't exist).
- [ ] **Step 3: Implement** `Types.kt`, `ChartRule.kt` (exact chart function from spec §6), `ReminderEngine.kt`. Engine: build each fireAt with `ZonedDateTime.of(date, time, IST)`, compare `fireAt < clock.now` → `state = SKIPPED`, else `PENDING`. Titles/bodies per spec table with train number + date placeholders filled.
- [ ] **Step 4: Run tests** → all green.
- [ ] **Step 5: Commit** `feat(core): reminder engine with chart rule, TDD (12 tests)`.

---

### Task 3: Room data layer + bundled catalog

**Files:**
- Create: `app/src/main/java/com/ticketreminder/data/Converters.kt` (LocalTime/LocalDate/Instant ↔ Long), `Route.kt`, `Trip.kt`, `TrainSummary.kt`, `StationSummary.kt`, `TrainSchedule.kt`, `AppDao.kt` (routes+trips CRUD/queries), `CatalogDao.kt`, `ScheduleDao.kt`, `AppDatabase.kt` (with `createFromAssets` callback), `db/AppContainer.kt` (manual DI holding DB, data sources, clock)
- Create (script, repo root): `tools/extract-catalog.mjs` — clones Railly `src/data/` (sparse GitHub fetch) and emits `app/src/main/assets/trains.json` + `stations.json`
- Test: `app/src/test/java/com/ticketreminder/data/DaoTest.kt` (Robolectric, in-memory DB)

**Interfaces:**
- Produces: `AppDatabase` (version 1), `AppDao`: `upsertRoute`, `deleteRoute`, `observeRoutes: Flow<List<Route>>`, `insertTrip`, `observeTrips`, `observeTrip(id)`, `pendingTrips(): List<Trip>`; `CatalogDao`: `searchTrains(q): List<TrainSummary>`, `stationByCode(code)`. `AppContainer.database`, `AppContainer.clock`.

- [ ] **Step 1: Add room deps + `room { schemaDirectory("$projectDir/schemas") }`** to `app/build.gradle.kts`; enable Robolectric in test deps.
- [ ] **Step 2: Write failing DAO test** — upsert route, insert trip, assert `pendingTrips()` returns it; search catalog by "shatabdi" returns ≥1 row after pre-population from a 3-row test JSON (use Robolectric asset path override or `createFromAsset` in test builder).
- [ ] **Step 3: Run** → compile failure.
- [ ] **Step 4: Implement entities/DAOs/DB/converters.** Catalog pre-population: `Room.databaseBuilder` + `.createFromAsset` not viable for two files → use `Callback.onCreate` reading `assets/trains.json` + `stations.json` (kotlinx-serialization) inside a transaction into CatalogDao. Entities per spec §5. Index: TrainSummary(name, fromCode, toCode), StationSummary(name), Trip(routeId, journeyDate).
- [ ] **Step 5: Run catalog extraction script** (`node tools/extract-catalog.mjs`) → verify assets exist, print row counts (expect ~4022 / ~9109, dupe-coding tolerated), sizes < 2 MB combined (if larger: minify JSON — drop lat/lng for stations where unused).
- [ ] **Step 6: Run tests** → green. **Step 7: Commit** `feat(data): room layer + bundled 4k-train catalog`.

---

### Task 4: BundledCatalogSource + search UX logic

**Files:**
- Create: `app/src/main/java/com/ticketreminder/datasource/TrainDataSource.kt`, `BundledCatalogSource.kt`
- Test: `app/src/test/java/com/ticketreminder/datasource/BundledCatalogSourceTest.kt` (Robolectric + in-memory DB)

**Interfaces:**
- Consumes: `CatalogDao`.
- Produces: `interface TrainDataSource { searchTrains(query): Result<List<TrainSummary>>; getSchedule(num): Result<TrainSchedule>; getStation(code): Result<StationSummary> }`; `BundledCatalogSource(catalogDao)` implementing search (matches number prefix OR name contains, top 8, case-insensitive) and `getStation`.

- [ ] **Step 1: Failing test** — insert 3 catalog rows, search "12" prefix and "SHATA" name → ordered results; search gibberish → empty success.
- [ ] **Step 2: Run → fail. Step 3: Implement** (search query in DAO: `WHERE num LIKE ? || '%' OR name LIKE '%' || ? || '%' ORDER BY num LIMIT 8`). **Step 4: Run → pass. Step 5: Commit** `feat(datasource): bundled catalog search`.

---

### Task 5: Scheduling — exact alarms, receivers, notifications, permission gate

**Files:**
- Create: `app/src/main/java/com/ticketreminder/scheduling/ExactAlarmScheduler.kt`, `AlarmReceiver.kt`, `BootReceiver.kt`, `Notifications.kt` (channels + builder), `PermissionGate.kt`, `AppActions.kt` (PendingIntent request-code scheme: `tripId*10 + type.ordinal`)
- Modify: `AndroidManifest.xml` (register AlarmReceiver/BootReceiver, exported=false, explicit), `AppContainer.kt`
- Test: `app/src/test/java/com/ticketreminder/scheduling/SchedulerTest.kt` (Robolectric)

**Interfaces:**
- Consumes: `Reminder`, `AlertState`, `AppDao`, `AppContainer.database`, Notification deep-link action string `com.ticketreminder.OPEN_IRCTC` (extra: url).
- Produces: `ExactAlarmScheduler.schedule(trip, reminders): Unit`, `.cancel(tripId)`, `.rescheduleAllPending()`; `PermissionGate.canScheduleExact(context): Boolean`; channel ids `booking_critical`/`tatkal_critical`/`chart_info`/`arp_info`.

- [ ] **Step 1: Failing Robolectric test** — schedule trip with 2 pending reminders → `shadowOf(alarmManager).nextScheduledAlarm` count == 2 and trigger times match reminder fireAt millis; trip states flipped to SCHEDULED in DB. Cancel → 0 alarms.
- [ ] **Step 2: Run → fail. Step 3: Implement.** Scheduler: guard `canScheduleExactAlarms()`; true → `setExactAndAllowWhileIdle(RTC_WAKEUP, fireAt.toInstant().toEpochMilli(), pi)`; false → `WorkManager.enqueueUniqueWork("trip{tripId}type{t}", REPLACE, OneTimeWorkRequest delay fireAt-now)` and expose `isDegraded` for the UI banner. AlarmReceiver: parse requestCode → trip/type; build notification per channel table (spec §7), tap = deep-link PendingIntent (`MainActivity` + ACTION_VIEW + https url), actions Snooze (re-schedule +5 min) and Dismiss; mark FIRED in DB; update widget (no-op hook until Task 8). BootReceiver: `rescheduleAllPending()` (recompute reminders via engine with current clock — SKIPPED any in past). Notifications: channels created idempotently; `POST_NOTIFICATIONS` runtime check before notify.
- [ ] **Step 4: Run → pass. Step 5: Commit** `feat(scheduling): exact alarms + receivers + notification channels`.

---

### Task 6: Theme + navigation + Routes screen

**Files:**
- Create: `app/src/main/java/com/ticketreminder/ui/theme/Theme.kt` (dynamic color 12+, brand seed #006D77 fallback, dark scheme), `Motion.kt` (tokens: easing `CubicBezierEasing(0.2f,0f,0f,1f)`, `MotionDefaults`), `AppNavHost.kt` (routes list / editor / newTrip / tripDetail / settings / onboarding), `ui/routes/RoutesScreen.kt` + `RouteCard.kt` (staggered `AnimatedVisibility`, swipe-to-delete with `DismissState`, FAB)
- Modify: `MainActivity.kt` (install NavHost, edge-to-edge, predictive back)
- Test: `app/src/androidTest/java/com/ticketreminder/ui/RoutesScreenTest.kt` (compose test: card render + delete swipe)

**Interfaces:**
- Produces: nav route names `routes`, `routeEditor?routeId={id}`, `newTrip?routeId={id}`, `tripDetail/{id}`, `settings`, `onboarding`; `AppTheme { }` composable.

- [ ] **Step 1: Theme + nav scaffold** (implement; screen test next).
- [ ] **Step 2: Compose UI test** — RoutesScreen with 2 fake routes from a test ViewModel state → cards visible, names shown, swipe delete removes item (assert via callback capture).
- [ ] **Step 3: Run → pass. Step 4: Commit** `feat(ui): theme, motion tokens, nav host, routes screen`.

---

### Task 7: RouteEditor (catalog autocomplete) + NewTrip (timeline preview)

**Files:**
- Create: `app/src/main/java/com/ticketreminder/ui/editor/RouteEditorScreen.kt` (search box 300 ms debounce → `BundledCatalogSource.searchTrains`, selection fills train no./stations; manual dep/arr time pickers; class chips; tatkal toggle; save → AppDao), `ui/newtrip/NewTripScreen.kt` (route carousel, M3 `DatePickerDialog`, `ReminderTimelinePreview` = 4 cards computed via `ReminderEngine.compute` with live clock, staggered reveal)
- Test: `app/src/test/java/com/ticketreminder/ui/NewTripPreviewTest.kt` (Robolectric compose: pick route+date → 4 timeline cards with computed times rendered)

**Interfaces:**
- Consumes: engine, DAOs, data source, theme.
- Produces: saved Route + Trip rows; nav to TripDetail after save.

- [ ] **Step 1: Implement both screens.** Editor validates: dep < arr (same-day assumption; overnight handled later via +1 day offset in future tasks — log TODO note in code comment, NOT silently wrong), at least one class selected. NewTrip computes preview with `ReminderEngine.compute` and disables save if all reminders SKIPPED (date in past) with helper text.
- [ ] **Step 2: Tests** for preview rendering + save-writes-rows (DAO assert). **Step 3: Run → pass. Step 4: Commit** `feat(ui): route editor with catalog search + new trip timeline preview`.

---

### Task 8: TripDetail + Glance widget + Live Update

**Files:**
- Create: `app/src/main/java/com/ticketreminder/ui/detail/TripDetailScreen.kt` (vertical timeline: countdown `LaunchedEffect(1s)` tick, fired alerts dimmed + checkmark, IRCTC button), `app/src/main/java/com/ticketreminder/widget/BookingWidget.kt` (Glance: train badge, next reminder countdown, Open-IRCTC action button, 2×2 resizable), `widget/WidgetUpdater.kt` (central `update(context)` computing next pending reminder across trips)
- Modify: `AlarmReceiver.kt` (call WidgetUpdater), `MainActivity` (widget provider), `AndroidManifest.xml` (`GlanceAppWidgetReceiver`, exported=true, APPWIDGET_UPDATE filter + `android.appwidget.provider` meta-data XML)
- Test: `app/src/test/java/com/ticketreminder/widget/WidgetTest.kt` (Robolectric: GlanceTesting render with sample state shows countdown string), compose detail test

**Interfaces:**
- Produces: `BookingWidget`, `WidgetUpdater.update(context)`; widget receives `ACTION_OPEN_IRCTC` broadcast → launches url.

- [ ] **Step 1: Implement detail screen + widget + updater.** Widget renders next reminder (across all trips, PENDING/SCHEDULED only, min fireAt); if none → "No trips — add one".
- [ ] **Step 2: Tests green. Step 3: Commit** `feat(widget): glance widget + trip detail timeline`.

---

### Task 9: Onboarding + Settings + permission banner

**Files:**
- Create: `app/src/main/java/com/ticketreminder/ui/onboarding/OnboardingScreen.kt` (3-page pager: welcome / exact-alarm request via `ACTION_REQUEST_SCHEDULE_EXACT_ALARM` + `POST_NOTIFICATIONS` runtime / widget add hint), `ui/settings/SettingsScreen.kt` (chart rule version selector, exact-alarm status + system settings button, notifications channel settings intent, about)
- Modify: `AppNavHost.kt` (first-launch → onboarding via `DataStore`? — NO, use a `SharedPreferences` boolean in AppContainer, lighter than DataStore for one flag), `RoutesScreen.kt` (degraded-mode banner when `!canScheduleExactAlarms()`)
- Test: compose smoke tests for banner visibility logic

- [ ] **Step 1: Implement. Step 2: Tests. Step 3: Run → pass. Step 4: Commit** `feat(ui): onboarding, settings, degraded-mode banner`.

---

### Task 10: erail schedule fetch + RailRadar fallback

**Files:**
- Create: `app/src/main/java/com/ticketreminder/datasource/ErailScheduleSource.kt` (OkHttp GET `https://erail.in/train-enquiry?train_no=<num>`, parse → TrainSchedule; port semantics from Railly's `erail.ts`: fields for per-halt arrival/depart/day/platform/km), `RailRadarFallbackSource.kt` (GET railradar.in schedule endpoint, kotlinx-serialization)
- Modify: `RouteEditorScreen` (after train select: fetch schedule → prefill dep/arr times + station names; failure → keep manual fields + inline "couldn't fetch — enter manually" text), `AppContainer` (OkHttp singleton, 10 s timeouts)
- Test: `app/src/test/java/com/ticketreminder/datasource/ErailSourceTest.kt` (MockWebServer fixtures from Railly repo sample responses: happy, malformed, 500→fallback)

**Interfaces:**
- Produces: `TrainSchedule(trainNumber, stops: List<Stop>)`, `Stop(code, name, arr, dep, dayOffset, haltMin, platform)`.

- [ ] **Step 1: Failing MockWebServer tests** (fixtures built from Railly's repo `src/lib/rail/erail.ts` field map — fetch that file during the task for exact field indices; if erail endpoint shape changed, adapt parser to observed fixture and document in test comment).
- [ ] **Step 2: Implement + wire fallback chain** `getSchedule = erail.onFailure { railradar }`.
- [ ] **Step 3: Tests green. Step 4: Commit** `feat(datasource): erail schedule fetch with railradar fallback`.

---

### Task 11: Release hardening + final verification

**Files:**
- Modify: `app/proguard-rules.pro` (keep rules for Room entities via `-keep class * extends androidx.room.Entity` not needed — Room/R8 handles; add `-dontwarn okhttp3.internal.platform.**`, kotlinx-serialization keeps), `app/build.gradle.kts` (release signing via `keystore.properties` gitignored + fallback to debug sign), `.gitignore` (+`keystore.properties`, `*.jks`, `schemas/` keep actually — commit schemas)
- Create: `tools/make-keystore.ps1` (one-time keytool command, v2+v3 by default), `README.md` (build, install, permissions rationale, rule-version disclaimer)
- Test: full `.\gradlew.bat test lint assembleRelease`

**Interfaces:** Produces: signed `app-release.aab`/`.apk` ≤ ~6 MB.

- [ ] **Step 1: Generate local keystore** (keytool, 2048 RSA, 10y), write `keystore.properties` (gitignored), wire signingConfig reading it (fallback: debug key so CI still builds).
- [ ] **Step 2: R8 full mode on** (`android.enableR8.fullMode=true` in gradle.properties — default on modern AGP; verify), strip debug logs: add `assumenosideeffects` for `Log.v/d` in proguard-rules.
- [ ] **Step 3: Run `.\gradlew.bat clean test lint assembleRelease`** → all green; record APK/AAB size; if > 6 MB: enable `android.enableR8.fullMode` + resource shrinking + check assets size, re-run.
- [ ] **Step 4: Security self-audit checklist** (grep-based, record output in PR/commit msg): no cleartext URLs (`grep -ri "http://" app/src` → only xmlns/comments), exported audit (`aapt dump xmltree` or manual manifest read), backup rules present, no WebView, no `file://` usage, `POST_NOTIFICATIONS` runtime requested.
- [ ] **Step 5: Smoke on emulator if available** (task: `avdmanager`/`emulator` present? then install APK, create trip for tomorrow, verify notification + widget via adb logcat; skip gracefully if no emulator — record as follow-up).
- [ ] **Step 6: Commit** `chore: release hardening, signing, README`.

---

## Self-Review

- Spec coverage: §2 rules → Task 2; §3 constraints → Tasks 1/11 + global; §4–5 architecture/data → Task 3; §6 engine → Task 2; §7 scheduling → Task 5; §8 sources → Tasks 4/10; §9 UI → Tasks 6–9; §10 widget → Task 8; §11 testing → all tasks; §13 catalog → Task 3. **Gap found:** per-app locale XML — covered in Task 1 files list. **Gap:** "predictive back" — handled by Compose nav default on targetSdk 36 + `MainActivity` (no opt-out). OK.
- Placeholder scan: Task 10 parser depends on live fixture from Railly's repo — instruction includes exact fetch step, not a placeholder. All test steps include test code or exact assertions to write. Tasks 6–9 UI steps specify composables, APIs, and validation rules explicitly.
- Type consistency: `RouteDraft` (engine) vs `Route` (Room) — Task 2 defines RouteDraft; Task 3 Route maps to it in repository call sites (AppContainer helper `toDraft()`); `Reminder.state` field used by Task 5 (SKIPPED) and Task 7 (preview) — defined in Task 2 types. `AlertState` values consistent.
