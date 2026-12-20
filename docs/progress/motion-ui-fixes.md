# Motion & UI Fixes — Progress

_Last updated: 2026-12-20 · branch `feature/app-v1`_

This note tracks the UI/data fixes requested from the 5 mobile screenshots and
how the "14 repos that teach your AI agent motion" list was applied to Ticket
Reminder (an Android app).

## TL;DR

- All requested UI/data fixes are implemented and verified by a debug compile,
  unit tests (103 tests, 0 failures), and `assembleDebug`.
- Motion is implemented with **native Jetpack Compose animation APIs** using the
  existing `ui/theme/Motion.kt` tokens and MapLibre camera animations.
- Of the 14 repos, **`airbnb/lottie-android` is the only one that runs natively
  on Android**. It is optional (no Lottie JSON assets exist yet); everything
  else is web/video/tooling and was used as reference only.
- Runtime live tracking still needs a valid RailRadar API key; the free plan is
  limited to 500 requests/month. The key is never committed.

## UI / data fixes (from screenshots)

| Requested fix | Status | Where / evidence |
|---|---|---|
| Live tracking map had no live UI | Done | `ui/tracking/LiveTrackingMap.kt` draws real MapLibre layers: route line + glow, status-coloured station dots, current/next labels, pulsing train marker, camera auto-fit. `EnhancedLiveTrackingScreen.kt` adds pulsing LIVE indicator, auto-refresh every 60s, manual refresh, speed/progress/timeline. |
| Stations "not available in bundled catalog" dead end | Done | Removed the message entirely. `StationExplorerScreen.kt` shows available stations (with coordinates) first, then the rest separately, with refresh. Catalog enriched from `prasenjit-27/Indian-Railway-Data`: 9,109 rows, 7,964 with coordinates, 4,207 with zone, 4,152 with state (`tools/enrich_stations.mjs`). |
| All stations on a map | Done | `ui/stations/StationMap.kt` plots every coordinate-bearing station, tap opens the nearest station preview. List/Map toggle in the explorer. |
| 3D preview when unavailable | Done | `ui/stations/Station3DView.kt` opens a tilted MapLibre camera at the station's coordinates; shows a graceful "3D preview unavailable" state (no crash) when coordinates or tiles are missing. |
| Manual departure/arrival time in Add Route | Removed | `RouteEditorScreen.kt` fetches the selected train's timetable through `scheduleSource`; stations and times are read-only and station selection follows the train. Loading skeleton, error + retry, and preserved saved times while an edit fetch fails. Overnight (`+1d`/`+Nd`) arrivals are accepted. Derivation is unit-tested in `TimetableRouteInfo.kt` / `TimetableRouteInfoTest`. |
| Travel class UI is cramped | Redesigned | Full-width selectable cards grouped into AC / Non-AC, each with class code badge, display name and AC/Non-AC hint, plus a radio indicator. |
| Tatkal checkbox clipped off-screen | Fixed | Full-width `TatkalCard` with weighted text column and trailing checkbox; no horizontal overflow. |
| Weird symbols in routes (mojibake) | Fixed | Cleaned `ðŸš‰`, `â€”`, `â€¢`, `â†’`, `Â·`, `â€¦` etc. across Kotlin/XML (`tools/fix_mojibake.mjs`); remaining Unicode is intentional typography (`— – → • · … −`). The train emoji in `TrackingListScreen` was replaced with `Icons.Default.Train`. Scan over `app/src`, `tools`, `docs` is clean. |
| Map is too plain | Improved | Keyless OpenFreeMap dark vector style (`https://tiles.openfreemap.org/styles/dark`), per-route coloured lines with glow, endpoint dots and labels, pulsing origin halo, status pill, working zoom/3D/recenter controls, collapsible routes sheet. |

Station catalog schema: `AppDatabase` bumped to v2 with `MIGRATION_1_2` adding
`state`, `lat`, `lng` (defaults keep existing rows valid); schema exported at
`app/schemas/com.ticketreminder.data.AppDatabase/2.json`. Existing installs
refresh the catalog when no station rows have coordinates.

## Motion repo list — mapping & what is required

Each row: what the repo teaches, how it was used here, and whether anything must
be installed/injected to adopt it. Only one row applies natively to Android.

| # | Repo | What it teaches | Used in Ticket Reminder | Required to adopt? |
|---|---|---|---|---|
| 1 | `flohoeller/affectui` | React/shadcn UI components for what AI agents do (trees, tool calls, traces, approvals) with motion. | Reference only for status/pulse patterns; the Android app is Compose, not React. | Not required. Adopting would mean building a web dashboard (Node + React). |
| 2 | `airbnb/lottie-android` | JSON (Bodymovin) vector animations rendered natively on Android. | **Only directly Android-applicable repo.** Not added yet: current pulses, fades, list inserts and camera moves are native Compose/MapLibre animations and there are no Lottie JSON assets in the repo. | Optional future polish: add the Lottie dependency + Compose interop and ship licensed `.json` animations (e.g. richer empty states / train illustration). **Nothing required for the requested fixes.** |
| 3 | `motion-canvas/motion-canvas` | TypeScript/graphics editor for programmatic animation and explainer videos. | Not used in the app; only useful for producing demo/launch videos. | Not required (Node/TS tooling, browser preview; no Android output). |
| 4 | `juliangarnier/anime` | Lightweight JS animation engine (timelines, easing, SVG/DOM). | Timing/easing ideas reflected in shared `MotionEasing` / `MotionMedium` tokens; no JS runtime on Android. | Not required (web JS library). |
| 5 | `mattdesl/gifenc` | Fast JavaScript GIF encoder. | Not used in the app; could only help generate docs/preview GIFs. | Not required (Node tooling; no runtime dependency). |
| 6 | `remotion-dev/skills` | Agent skills describing Remotion conventions for AI coding agents. | Not installed. Relevant only if we later produce programmatic videos for docs/marketing. | Not required for the Android app; would need Remotion + Node and skill installation in the agent config. |
| 7 | `remotion-dev/remotion` | React framework for rendering videos programmatically. | Not used; video-only, not Android runtime. | Not required. |
| 8 | `konvajs/konva` | HTML5 Canvas 2D JS library for shapes/interactions. | Not used; the app's map overlays are native MapLibre GeoJSON layers (route, station dots, labels, train marker). | Not required (web library). |
| 9 | `franciscop/ola` | Smooth JS animation/tween library. | Not used; tween-style easing handled by Compose `tween()` with `Motion.kt` tokens. | Not required (web library). |
| 10 | `motiondivision/motion` (Motion One / Framer Motion) | Web/React animation primitives and springs. | Not used; native Compose `animate*AsState` + `rememberInfiniteTransition` cover the UI motion. | Not required (web/React library). |
| 11 | `jonobr1/two.js` | JS 2D drawing/animation API (SVG/Canvas/WebGL). | Not used; maps and 3D preview stay native (MapLibre). | Not required (web library). |
| 12 | `lume/lume` | Web 3D / HTML custom-element scene library. | Not used; station 3D preview is a tilted MapLibre camera with a graceful fallback instead of a WebView scene. | Not required (web library; adding a WebView stack would be overkill). |
| 13 | `ManimCommunity/manim` | Python engine for mathematical/explainer animations. | Not used in the app; only for making explainer videos (e.g. a how-to-track video). | Not required (Python tooling). |
| 14 | `CreateJS/TweenJS` | JS tweening library (the "Tween.js" entry in the list). | Not used at runtime; its tweening model informed the token-based Compose transitions. | Not required (web JS library). |

Repo names were resolved via the GitHub API because the original list the user
shared had truncated URLs (web search was unavailable at the time).

## Motion implemented in the app

Shared tokens (`app/src/main/java/com/ticketreminder/ui/theme/Motion.kt`):
`MotionEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)`, `MotionMedium = 300`,
`StaggerDelay = 50`.

| File | Motion |
|---|---|
| `ui/routes/HomeMapScreen.kt` | Infinite reverse `ValueAnimator` pulses the origin halo (radius/opacity) on the MapLibre circle layer; `animateCamera` for zoom, 3D tilt/recenter and fit-to-routes; `animateDpAsState` moves the FAB above the sheet; `animateItem()` on route rows. |
| `ui/tracking/LiveTrackingMap.kt` | Infinite reverse `ValueAnimator` pulses the train marker halo; animated camera fit to route. |
| `ui/tracking/EnhancedLiveTrackingScreen.kt` | `rememberInfiniteTransition` pulsing LIVE dot, `animateColorAsState` status tint, `animateFloatAsState` progress bar. |
| `ui/editor/RouteEditorScreen.kt` | `AnimatedContent` fade + vertical slide for search results using `MotionMedium`/`MotionEasing`; loading progress and haptic save feedback. |
| `ui/stations/StationExplorerScreen.kt` | `animateItem()` on list rows (insertion/reorder animations). |
| `ui/stations/Station3DView.kt` | `animateCamera` tilts to the station (3D preview), graceful fallback without coordinates. |
| `ui/routes/RouteCard.kt` | Existing staggered card entrance retained; mojibake fixed. |

## Verification

- `.\gradlew.bat :app:compileDebugKotlin --offline` — success.
- `.\gradlew.bat :app:testDebugUnitTest --offline` — **103 tests, 0 failures**
  (16 suites), including `TimetableRouteInfoTest` (6), `DaoTest` (7, includes
  coordinate queries + `hasCoordinates`), `BundledCatalogSourceTest`.
- `.\gradlew.bat :app:assembleDebug --offline` — success
  (`app/build/outputs/apk/debug/app-debug.apk`).
- Mojibake scan over `app/src`, `tools`, `docs` — clean.
- No "not available in bundled catalog", `TimePickerDialog`, or `FlowRow` remain
  in `app/src/main`.

## Open items / flags

- **RailRadar API key**: live tracking requires a valid Bearer key at runtime
  (kept only in gitignored `local.properties` for local builds). Release CI does
  not inject it, so a test APK with live tracking must be built locally with
  the key. Free plan allows 500 requests/month. Rotate the key if a test build
  is shared publicly.
- **Optional Lottie adoption** (repo #2) needs a dependency + curated JSON
  animations; not needed for the fixes delivered here.
- **Other 13 repos** are web/video/Python tooling; none should be added to the
  Android dependency graph.
