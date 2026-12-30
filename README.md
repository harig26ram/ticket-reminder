# IRCTC Booking Reminder

An Android app that reminds you when IRCTC booking windows open — ARP (60 days before), regular booking (5 min before ARP), Tatkal (1 day before), and chart preparation.

## Build Steps

### Prerequisites
- JDK 21 (Eclipse Temurin or Android Studio JBR)
- Android SDK (API 36, build-tools 36.0.0)
- Gradle 8.14.4 (wrapper included)

### Debug Build
```powershell
.\gradlew.bat assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

### Release Build
1. Generate a signing keystore (one-time):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\tools\make-keystore.ps1
   ```
   This creates `keystore/release.keystore` and `keystore.properties` (both gitignored).

2. Build the signed release APK:
   ```powershell
   .\gradlew.bat assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`

3. Without `keystore.properties`, the release build falls back to debug signing so CI and fresh clones still produce an installable APK.

### Run Tests
```powershell
.\gradlew.bat test
```
The suite runs logic and Room tests in both build variants. Compose UI tests run in debug because the release test sandbox cannot launch `androidx.activity.ComponentActivity`. Per-variant reports are in `app/build/reports/tests/`.

### Lint
```powershell
.\gradlew.bat lint
```
Check `app/build/reports/lint-results-debug.html` for errors, warnings, and hints.

## Install Steps

1. Enable "Install unknown apps" for your browser/file manager (Android Settings → Apps → Special access).
2. Transfer `app-release.apk` to the device.
3. Tap the APK to install.
4. On first launch, grant **Notifications** and **Exact alarms** permissions when prompted.

### App updates

For an installation from the test branch through 1.2.7, install the signed 1.2.8 test APK once over the existing app. Keep the app installed so your routes and reminders remain on the phone. Earlier builds checked only GitHub’s stable release endpoint.

Open **Settings → App Updates → Include test releases** to choose whether to see previews. The signed test APK uses `.\gradlew.bat assembleRelease -PtestUpdates=true`. Standard builds default to stable updates. The updater checks published GitHub releases on launch and on demand, comparing numeric versions such as `v1.3.0` and `test-1.2.9`. **Later** skips launch prompts for that version. **Check for updates** can still open it. The app checks the GitHub digest when provided, application ID, version code and signer before requesting installation. Android asks for confirmation.

**Check for updates** refreshes the release list on demand. If Android asks you to allow installs from Ticket Reminder, enable the permission and return to tap **Update**. You can reopen the installer for the same update while its verified APK is still cached in the current app session.

On 1.2.8, leave **Include test releases** on and tap **Check for updates** to try the upgrade. From 1.2.9, **Updates** at the top of Settings jumps to these controls.

### Appearance

Choose **System**, **Light** or **Dark** under **Settings → Appearance**. Cards, navigation, and dialogs use solid surfaces. Maps follow the same appearance setting.

## Set booking reminders

Saved routes show the next upcoming journey and its booking status when one is available. Tap **View trip** for details. To set another reminder, choose the date the train leaves its first station, check the booking opening time and alert times, then tap **Set reminders**. When creating a route, choose the date and tap **Save & set reminders**. Saving a route without a date creates no alarms.

Open **Reminders** to see upcoming alerts grouped by journey date. Green circles mark journey dates, and dots mark when alerts fire in IST. Tap a day to show journeys departing or with alerts firing that day. Expand a card to see its alerts and tap an alert to open the trip. **Show all** restores the full list, and **+** starts a new reminder.

Tap the bell in **Reminders**, or open **Settings → Notification Settings**, to choose a booking or Tatkal alert tone in Android’s sound settings. If Android hides the Sound option, enable that notification category and choose **Alerting**.

Under **Track → Your trips**, choose **View reminders** to see alert status. **Book now** opens the booking destination selected under **Settings → Booking destination**. Choose **Ask each time**, **RailOne**, or **Browser**. If RailOne is unavailable, you can open its Google Play listing or the IRCTC website. You complete the booking in the chosen app or browser. If both timetable providers are unavailable, the editor can show a previously saved timetable for the same train. Check for schedule changes before relying on it.

## Track and import bookings

1. Go to **Track → Your trips**. Tap **Booking status** on a trip, choose Planned, Booked, Confirmed, RAC, Waitlisted, Cancelled, or Completed, and tap **Save status**. Choose **Past trips** for earlier journeys.
2. To record a ticket without setting alarms, use **Add booking**. Choose a saved route or add a new one. Each route and departure date has its own status.
3. Choose **Import PDF or screenshot** or use **Share → Ticket Reminder** from a document viewer, gallery or message. Share one English ticket as plain text, an unlocked PDF of up to six pages, or a clear PNG, JPEG or WebP image. The file limit is 16 MiB.
4. Verify the train, class, date at the originating station and current status. A boarding date can be a day later on overnight trains. Correct mistakes before saving. If passengers have different statuses, select the one you want to follow for the journey.

For a test, share `Trn:20602, DOJ:21-03-27, Class:SL, P1-RAC/3`. The review should suggest train 20602, 21 March 2027, Sleeper and RAC.

The app uses [bundled text recognition](https://developers.google.com/ml-kit/vision/text-recognition/v2/android) on the device. It keeps no ticket copy, message, passenger names or PNR. It requests no inbox or photo library access. Adding a new route uses the normal timetable lookup by train number. Updating a record leaves existing alarms unchanged. New booking records start without alarms. A status change does not book or cancel a ticket.

### Updating PNR status

Use **Check PNR** under **Track → Your trips** or inside a trip. Enter your ten-digit PNR and choose **Look up PNR with Loko** to view the ticket and passenger statuses in the app. Loko says a lookup adds the PNR to its background tracking. You can instead open the [Indian Railways enquiry page](https://www.indianrail.gov.in/enquiry/PNR/PnrEnquiry.jsp?locale=en) in your browser. [Loko PNR documentation](https://loko.devh.in/docs/pnr-status)

Choose **Add to Track** to review the route, origin departure date and booking status before saving. A ticket’s boarding date can differ from the origin departure date. The saved booking contains trip information and the selected status. Ticket Reminder does not save the PNR or passenger details.

IRCTC lists PNR enquiry in [TIES policy section 2.6](https://contents.irctc.co.in/en/TIES_Policy.pdf#page=2). [Sections 15.1 and 15.2](https://contents.irctc.co.in/en/TIES_Policy.pdf#page=6) require approval and a signed agreement before integration. [Section 15.7](https://contents.irctc.co.in/en/TIES_Policy.pdf#page=7) restricts API sharing. Confirm that background checks, storage and notifications are authorized and obtain the permitted frequency and retention period before enabling automatic tracking.

With approved access, offer an opt-in per journey. Keep provider credentials on the approved backend and store a revocable trip token on the phone. Encrypt the minimum required data, keep PNRs out of logs and notifications, and delete them on opt-out or expiry. Use provider events if available or rate-limited checks for RAC and waitlisted tickets. Retry temporary failures with backoff. Match the train and date, ignore stale results, prompt on mixed passenger statuses, and notify only on changes. Stop checks after confirmation, cancellation or departure. Keep reminder times independent.

### Train maps

Open **Track → Train radar** and zoom in to see train numbers. Tap a marker to select the train. Express and Rajdhani markers show a 3D locomotive and coach inspired by Indian Railways rolling stock. Reported markers move between recent updates as new positions arrive. In a trip's live map, **Zoom to train** centers the map on the latest available position. Both maps follow the app's appearance setting. The radar distinguishes reported positions from estimates, and the feed update time shows how recent the radar data is. Individual tracking can use [Loko's train status feed](https://loko.devh.in/docs/live-train-status).

For **Quick track**, enter the train number and choose a scheduled departure date through today in IST. Use the date the train left its first station, even if you boarded after midnight. If the timetable is unavailable, you can enter a known departure date manually in **DD/MM/YYYY** or **YYYY-MM-DD** format. A failed live refresh keeps the last report visible with its position time.

## Permissions Rationale

| Permission | Why |
|------------|-----|
| `INTERNET` | Fetch live schedule from Erail/RailRadar (fallback to bundled catalog). |
| `ACCESS_NETWORK_STATE` | Check connectivity before network calls. |
| `SCHEDULE_EXACT_ALARM` | Schedule alerts at the times listed below. Android may delay the WorkManager fallback when exact alarms are disabled. |
| `RECEIVE_BOOT_COMPLETED` | Re-schedule all pending alarms after device reboot. |
| `POST_NOTIFICATIONS` | Show booking-window reminders (Android 13+ runtime request). |
| `VIBRATE` | Optional vibration with notification (user-controllable). |

## Unofficial Data Source Disclaimer

This app is **not affiliated with IRCTC, Indian Railways, or the Government of India**.

- Schedule data is sourced from **Erail.in** and **RailRadar.in** (public timetable websites).
- A bundled offline catalog (`trains.json` + `stations.json`, ~880 KB) is used as fallback.
- Data may be outdated or incorrect. Always verify critical timings on the official IRCTC app/website before booking.
- No warranty is provided for accuracy, completeness, or timeliness of schedule data.

## Train Booking Rules Disclaimer (Version Dec-2025)

The app implements the following IRCTC booking-window rules as of **Railway Board circular dated December 2025**. Rules may change; the app includes a `ChartRuleVersion` setting for future updates.

| Reminder | Timing (IST) | Notes |
|----------|--------------|-------|
| **ARP (Advance Reservation Period)** | **D-61 @ 09:00** — "Booking opens tomorrow" | Actual booking opens **D-60 @ 08:00** (60 days before journey, excluding journey date). |
| **Booking Opens** | **D-60 @ 07:55** — 5 min before ARP window | Final reminder to be ready at 08:00. |
| **Tatkal** | **D-1 @ 09:00 (AC)** / **D-1 @ 10:00 (non-AC)** | Only for trains with Tatkal quota enabled. Reminder fires 1 hour before Tatkal opens (10:00 AC / 11:00 non-AC). |
| **Chart Preparation** | **Per Dec-2025 rule** | Final chart prepared 4 hours before departure (or per zone-specific rule). Reminder fires at chart time — last chance for waitlist. |

**D** = the date the train departs its originating station. All times are **IST (Asia/Kolkata)**. Some trains have shorter booking windows. Verify exceptions in the [IRCTC terms](https://contents.irctc.co.in/en/Terms%20and%20conditions.pdf#page=8).

## Timezone Note

All reminder times are calculated in **IST (Asia/Kolkata)** regardless of the device's current timezone. If you travel across timezones, the reminders still fire at the correct IST moment.

## Security Audit (Release Hardening)

### 1. Cleartext Traffic Check
```powershell
Select-String -Pattern "http://" -Path "app\src" -Recurse
```
**Result:** 8 matches — all are `xmlns:android="http://schemas.android.com/apk/res/android"` namespace declarations in XML files. **No real cleartext URLs found.**

### 2. Manifest Component Audit
| Component | Exported | Justification |
|-----------|----------|---------------|
| `MainActivity` | `true` | Launcher and single ticket share entry point. |
| `TicketPageService` | `false` | Isolated decoder for user-selected images and PDF pages. |
| `FileProvider` | `false` | Grants the installer temporary access to the downloaded update. |
| `BookingWidgetReceiver` | `true` | AppWidgetProvider — receives `APPWIDGET_UPDATE` broadcasts. |
| `AlarmReceiver` | `false` | Receives explicit PendingIntents only; no external callers. |
| `BootReceiver` | `false` | Receives `BOOT_COMPLETED` but `exported=false` is safe (system delivers to all). |

### 3. Network Security & Backup
- `networkSecurityConfig` → `@xml/network_security_config` with `<base-config cleartextTrafficPermitted="false" />` (HTTPS only).
- `dataExtractionRules` → `@xml/data_extraction_rules` (cloud backup + device transfer enabled).
- `fullBackupContent` → `@xml/backup_rules` (default full backup).
- **No WebView** used anywhere in the codebase.

### 4. Runtime Permissions
- `POST_NOTIFICATIONS` requested at runtime in `OnboardingScreen.kt` (launcher) and `NotificationDispatcher.kt` (before posting).

### 5. Debug Logging Stripped in Release
`app/proguard-rules.pro` includes:
```proguard
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
```
`Log.v()` and `Log.d()` calls are removed by R8 in release builds. `Log.i/w/e` are kept for crash diagnostics.

### 6. R8 Full Mode
`gradle.properties` contains `android.enableR8.fullMode=true`. ProGuard rules cover:
- `kotlinx.serialization` (official keeps)
- App serializers (`com.ticketreminder.**$$serializer`, Companions, `KSerializer`)
- OkHttp dontwarns for internal platforms

## Release Artifacts

| Artifact | Size | Notes |
|----------|------|-------|
| `app-release.apk` | Varies with bundled OCR and map libraries | Signed, minified, shrinkResources=true. |
| `app-release.aab` | Not generated | Bundle can be built with `bundleRelease` if needed. |

## Follow-ups

- [x] Fix TripDetailScreenTest (3 tests) — no longer reproduces: all `TripDetailScreenTest` tests pass on the debug variant as of this run.
- [ ] Run emulator smoke test when Android Emulator is available (API 34/36 AVD).
- [ ] Add `lint-baseline.xml` to suppress known warnings if desired.

## License

MIT — see `LICENSE` file (if present) or treat as open-source for personal use.
