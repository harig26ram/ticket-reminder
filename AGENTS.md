# AGENTS.md — IRCTC Booking Reminder (Android)

Instructions for AI coding agents (Codex, OpenCode, etc.) working in this repository.

## What this is

An Android app (Kotlin + Jetpack Compose) that reminds users when IRCTC booking windows open — ARP, regular booking, Tatkal, and chart preparation. Read `README.md` first for domain rules (booking-window timings are IST-based and versioned per Railway Board circulars).

## Environment & prerequisites

- **JDK 21** (Eclipse Temurin or Android Studio JBR)
- **Android SDK** — compileSdk 36, build-tools 36.0.0
- **Gradle 8.14.4** via wrapper (`gradlew.bat` on Windows, `gradlew` on POSIX)
- Toolchain versions are pinned in `gradle/libs.versions.toml` — do not bump them casually (e.g. lifecycle 2.11.0 requires compileSdk 37 and will not build here).
- Windows/PowerShell is the primary dev shell; commands below are given in PowerShell form.

## Commands

| Task | Command | Expected result |
|------|---------|-----------------|
| Debug build | `.\gradlew.bat assembleDebug` | APK at `app\build\outputs\apk\debug\app-debug.apk` |
| Release build | `.\gradlew.bat assembleRelease` | APK at `app\build\outputs\apk\release\app-release.apk` (~3 MB, signed if `keystore.properties` exists) |
| Unit tests | `.\gradlew.bat test` | **191 tests pass** (103 debug + 88 release), 0 failures |
| Lint | `.\gradlew.bat lint` | 0 errors, ~48 warnings, ~3 hints (acceptable) |

### Known test state

- **All tests pass**: 191 total (103 debug + 88 release), 0 failures.
- The 4 Compose UI test classes (`OnboardingScreenTest`, `RoutesScreenBannerTest`, `SettingsScreenTest`, `ui/detail/TripDetailScreenTest`) run against the **debug variant only**. They launch `androidx.activity.ComponentActivity`, which Robolectric can resolve only in the debug sandbox: each variant's activity registry is built from its `apk-for-local-test.ap_`, packaged from the *main* merged manifest, where `ComponentActivity` is declared only in debug (via `debugImplementation` of `ui-test-manifest`). The classes are filtered out of `testReleaseUnitTest` in `app/build.gradle.kts` — pure-logic tests still run in both variants.
- Any test failure is a regression you introduced — fix it.

### Release signing

- One-time keystore generation: `powershell -ExecutionPolicy Bypass -File .\tools\make-keystore.ps1`
- Creates `keystore/release.keystore` and `keystore.properties` (both **gitignored**).
- Without `keystore.properties`, release builds fall back to debug signing (by design — keeps CI/fresh clones buildable).
- Releases bump `versionCode` / `versionName` in `app/build.gradle.kts` (currently 5 / `1.2.2`).

## Hard rules

1. **Never commit secrets or signing material**: `keystore/`, `keystore.properties`, `local.properties`, `*.key.bin`, `*.enc`, decrypted payloads (`decrypt*.py` outputs), or anything under `downloaded*/`.
2. **HTTPS only.** The app sets `cleartextTrafficPermitted=false`; do not add `http://` URLs (XML `xmlns` declarations are the only allowed matches).
3. **Do not weaken the release hardening**: ProGuard/R8 rules in `app/proguard-rules.pro`, `android.enableR8.fullMode=true` in `gradle.properties`, `network_security_config`, backup rules, and the exported-components policy in the manifest. If a change seems to require it, stop and ask.
4. **No WebView.**
5. **Reminder times are IST (`Asia/Kolkata`)** regardless of device timezone — keep all scheduling logic in `core/ReminderEngine.kt`, `core/ChartRule.kt`, `scheduling/ExactAlarmScheduler.kt` timezone-correct.
6. Don't delete or "clean up" unrelated files (scratch dirs like `downloaded_run*`, `results-anna`, `preview-*.html`, `decrypted_anna/` are legacy artifacts — mention them, don't remove them without being asked).

## Codebase map

Root package: `app/src/main/java/com/ticketreminder/`

| Package | Responsibility |
|---------|----------------|
| `core/` | Booking-window rules: `ReminderEngine`, `ChartRule`, `Types` — pure logic, unit-test heavy |
| `data/` | Room DB (`AppDatabase`, DAOs), models (`Trip`, `TrainSchedule`, …), DI `AppContainer` |
| `datasource/` | Schedule fetching: Erail → RailRadar → bundled catalog fallback (`trains.json`/`stations.json` in assets) |
| `scheduling/` | Alarms, notifications, boot re-scheduling, permission gates |
| `tracking/` | Live train position sources (GPS, cell tower, RailRadar, schedule interpolation) + compositor |
| `ui/` | Compose screens: `routes/`, `detail/`, `tracking/`, `stations/`, `settings/`, `newtrip/`, `editor/`, `nav/`, `theme/` |
| `widget/` | Glance home-screen booking widget |
| `update/` | In-app update checker/dialog/APK downloader (GitHub Releases) |

Stack: Compose BOM 2026.06.01, Navigation Compose, Room (KSP), WorkManager, Glance, MapLibre, OkHttp + kotlinx.serialization, JUnit4 + Robolectric + MockK.

## Working principles

- **Model selection.** Use GPT-6.3 Astra for orchestration and integration review when available. If it is unavailable, use the highest-capability model available for orchestration. Delegate focused implementation and verification to a lighter model such as GPT-6.2 Sol when it fits the task. If the session model is fixed, use the available model controls or put the orchestration review with an Astra subagent.
- **Think before coding.** State assumptions; if multiple interpretations exist, present them instead of picking silently.
- **Surgical changes.** Touch only what the task requires. Match existing style. Every changed line should trace to the request.
- **Simplicity first.** No speculative abstractions, no features beyond what was asked.
- **TDD for `core/` and `data/` logic**: write a failing test in `app/src/test/`, watch it fail, implement, watch it pass.
- **Verification before claiming done** — all three must be run and their output quoted:
  1. `.\gradlew.bat test` (expect 0 failures — 191 tests)
  2. `.\gradlew.bat lint` (expect 0 errors)
  3. `.\gradlew.bat assembleDebug` (expect APK path)
- **Commit discipline**: conventional commits (`feat:`, `fix:`, `chore:`), one logical change per commit. Version bumps are `chore: bump version to X.Y.Z`.

## Domain guardrails

- Booking rules (ARP D-61 09:00 / D-60 08:00, Tatkal D-1 10:00 & 11:00, chart rule) come from the Dec-2025 Railway Board circular and are documented in `README.md`. Changing them is a product decision — don't change timings as a side effect of a refactor.
- The app is **not affiliated with IRCTC**; keep the disclaimer intact if you touch `AndroidManifest` or About/Settings text.
- Schedule data may be stale; the bundled catalog is the fallback — preserve the Erail → RailRadar → bundled fallback order in `TrainDataSource`.
