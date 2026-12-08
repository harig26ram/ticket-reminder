# GitHub-Driven Auto-Update Design

## Overview
App checks GitHub Releases for newer versions on launch and via Settings button. User taps Update → APK downloads in-app → system installer prompt.

## Architecture
```
GitHub Releases API → UpdateChecker → UpdateCoordinator (StateFlow)
 ├→ App launch (non-blocking check)
    ├→ Settings "Check for updates" button
    └→ UpdateDialog → ApkDownloader → FileProvider → Android Installer
```

## Components
| File | Purpose |
|------|---------|
| `update/UpdateChecker.kt` | Fetches `/releases/latest`, semver compare, handles 404/403 as "no update" |
| `update/UpdateCoordinator.kt` | StateFlow<UpdateState>, orchestrates check→dialog→download→install |
| `update/UpdateDialog.kt` | Compose dialog: version, release notes, Update/Later/Dismiss |
| `update/ApkDownloader.kt` | OkHttp streaming download with progress, saves to `cacheDir/updates/` |
| `res/xml/file_paths.xml` | FileProvider config for `cache-path path="updates/"` |
| `.github/workflows/release.yml` | On tag `v*`: build release APK, create GitHub Release with APK |

## Modified Files
- `AndroidManifest.xml` — `REQUEST_INSTALL_PACKAGES` permission + FileProvider
- `app/build.gradle.kts` — `buildConfig = true`, `buildConfigField("String", "GITHUB_REPO", ...)`
- `MainActivity.kt` — `container.updateCoordinator.checkOnLaunch()` in onCreate
- `AppContainer.kt` — Wire UpdateChecker + UpdateCoordinator into DI
- `AppNavHost.kt` — UpdateDialog overlay (observes coordinator StateFlow)
- `SettingsScreen.kt` — "Check for updates" card with current version display

## Robustness
- 404 (no releases) / 403 (rate-limited) → null, silent no-op
- Dismissal persisted in SharedPreferences (`dismissed_update_version`)
- Download failure → error message in dialog, retryable
- Partial file cleanup on failure
- 5s timeout for check, 60s for download
- APK asset selected by `.apk` suffix; none found → no update
- Semver comparison: numeric per-component, malformed tags → null

## Versioning
Git tag `v1.2.0` → GitHub Actions builds APK → creates Release → app reads `tag_name`, compares against `BuildConfig.VERSION_NAME`.
