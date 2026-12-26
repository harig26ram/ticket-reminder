# RAIL APP — Station Explorer implementation plan and backlog

## Instructions for the project chat

Start with **MAP-01** in the existing RAIL APP repository. Work through the checklist in order, one task at a time. Keep the 3D investigation in the backlog. The user wants a readable light map, a fix for stray white lines, and useful station search results.

This handoff summarizes two mobile screenshots. No source inspection, diagnosis, code changes or tests have taken place in the originating chat. The layout and feature details below are proposals. Adapt them to the existing app and verified data sources.

For each task, inspect the relevant code and project instructions, reproduce the issue or establish a baseline, implement the smallest appropriate change, then build and run relevant tests. Record the result before continuing. If blocked, document the dependency and proceed with the next independent item. Preserve existing saved routes, booking reminders, preferences and visual conventions.

## 1. Station map · P0

**Reproduction case.** Search for Madurai Jn (MDU) and open the station. The screenshot displays 9.9199° N, 78.1103° E. A bright, narrow diagonal streak extends from near Church Road toward the blue marker. The tilted map is nearly black despite the light header and bottom card. Labels are difficult to read. The user also reports that 3D does not work.

- [ ] MAP-01 — Identify the map SDK, style, camera settings and layers. Compare MDU with another station. Pan and zoom, then compare a level camera with the original view. Toggle app overlays individually and compare with the base map. Record whether the line follows the screen, geographic coordinates or marker. Capture evidence before choosing a fix.
- [ ] MAP-02 — Correct the confirmed cause. Check geometry and coordinate ordering if an overlay is responsible. Check style, tiles and renderer behavior if the line persists on the base map. Preserve legitimate roads and rail lines.
- [ ] MAP-03 — Add a light style with readable labels, visible tracks, blue water and clear road contrast.
- [ ] MAP-04 — Improve dark style contrast for labels, tracks and markers.
- [ ] MAP-05 — Follow the app theme by default. Support Light, Dark and System where consistent with existing settings. Preserve camera position and selected station across style changes.
- [ ] MAP-06 — Default to 2D. Hide broken 3D controls and remove “drag to orbit” while unavailable. Track restoration under BL-01.
- [ ] MAP-07 — Distinguish the station marker and code from the user's location. Verify coordinates against station data.
- [ ] MAP-08 — Add zoom, recenter and current-location controls. Request location only when needed. Keep station browsing usable if denied.
- [ ] MAP-09 — Add full-screen view and directions to the selected station.

**Verify** at MDU and a second station in both themes. Check multiple zoom levels, pan, rotation where supported, background/resume and station switching. Confirm the streak is gone, real tracks remain visible and controls work without location permission. Record any device tests still outstanding.

## 2. RailRadar and timetable reliability · P0

**Reproduction case.** In New Route, select train 20602 (BDNK MAS SF EXP). The read-only Journey timetable shows “Could not load timetable for 20602.” and “RailRadar HTTP 401” with a Retry timetable button. The screenshot shows SL – Sleeper and Tatkal enabled. The cause of the authentication failure is unknown.

- [ ] API-01 — Trace the timetable request through the app and any backend. Check endpoint, environment, provider authentication requirements, credential availability, expiry and access scope. Redact secrets.
- [ ] API-02 — Fix the confirmed configuration or authentication issue. Keep private provider credentials off the mobile client and out of version control.
- [ ] API-03 — Verify 20602 and a second train. Confirm ordered stops and times, retry behavior and preservation of the route form and reminder settings.
- [ ] API-04 — Inventory station data sources. Document coverage, freshness, usage terms and missing fields before building dependent features.
- [ ] API-05 — Cache permitted data with timestamps and expiry. Clearly mark stale results. Never present cached predictions as live.
- [ ] API-06 — Distinguish authentication failures, offline mode, timeouts, rate limits and missing data. Avoid repeated automatic retries on 401.
- [ ] API-07 — Review credential handling in logs, builds and configuration. Test success, 401, offline and malformed responses with fixtures. Record live verification separately.

## 3. Station page redesign · P1

- [ ] UI-01 — Start with the map at roughly 30–35% of screen height. Adjust for small screens and large fonts.
- [ ] UI-02 — Add an expandable bottom sheet. Check gestures against map pan and list scrolling.
- [ ] UI-03 — Show station name, code, city, state and railway zone when available.
- [ ] UI-04 — Offer Directions, Live Trains, Set Alert and Favourite as each becomes functional.
- [ ] UI-05 — Organize details under Overview, Live, Facilities and Nearby.
- [ ] UI-06 — Provide loading, empty, offline, partial-data and error states.
- [ ] UI-07 — Check both themes, accessible labels, large text, touch targets and back navigation.

## 4. Station search and overview · P1

- [ ] STN-01 — Search by code or name. Show city, district, state and address to distinguish similar stations.
- [ ] STN-02 — Add railway zone, division and category.
- [ ] STN-03 — Add platform count, track count and elevation.
- [ ] STN-04 — Show coordinates and optional distance from the user.
- [ ] STN-05 — List originating, terminating and passing trains with counts for a defined date or timetable period.
- [ ] STN-06 — Show verified entrances and exits.
- [ ] STN-07 — Include verified contacts and passenger assistance.
- [ ] STN-08 — Add licensed station photographs with attribution where required.

## 5. Live station dashboard · P1

- [ ] Separate arrivals and departures. Add 2, 4 and 8-hour windows, search and filters.
- [ ] Show train number, name, scheduled and expected times, delay, halt duration, cancellation and rescheduling status.
- [ ] Display platform and coach position only when supported. Distinguish scheduled and confirmed information.
- [ ] Show last update time, manual refresh and rate-limited automatic refresh while visible.
- [ ] Link to train details, route creation and booking reminders.
- [ ] Test midnight rollover in Indian Standard Time, stale feeds, cancellations and missing platforms.

## 6. Facilities · P2

- [ ] Include waiting rooms, toilets, drinking water, seating, Wi-Fi and charging.
- [ ] Include lifts, escalators, ramps, wheelchairs and accessible routes.
- [ ] Include food, e-catering, retiring rooms, dormitories, cloakrooms and lockers.
- [ ] Include ticket counters, ticket machines, parking, medical assistance and verified emergency contacts.

Use **Available**, **Unavailable** and **Unknown**. Missing records mean Unknown.

## 7. Nearby services and navigation · P2

- [ ] Nearby stations, bus stops, metro, auto stands and taxis.
- [ ] Hotels, restaurants, pharmacies, hospitals and points of interest.
- [ ] Distances, external navigation and local weather where supported. Label the distance origin.

## 8. Passenger features · P2

- [ ] Favourites, recent searches, sharing, multilingual names and offline station details.
- [ ] Opt-in destination alarms and proximity notifications with permission and battery checks.
- [ ] Platform-change and delay alerts backed by reliable updates. Prevent duplicates.
- [ ] Connecting trains, transfer-time estimates and existing booking reminder integration.

## Deferred backlog

| ID | Priority | Investigation |
|---|---|---|
| BL-01 / MAP-10 | P3 | Restore 3D only after the 2D experience is stable. Check SDK and version, pitch, bearing, gesture conflicts, style support, terrain and building coverage, GPU acceleration, device compatibility, memory and frame rate. Verify fallback to 2D. |
| BL-02 | P3 | 3D station buildings and data coverage |
| BL-03 | P2 | Detailed track and platform rendering |
| BL-04 | P3 | Indoor station navigation |
| BL-05 | P2 | Live train movement on the map |
| BL-06 | P3 | Offline map support and provider licensing |
| BL-07 | P2 | Alternative railway data providers |
| BL-08 | P2 | Low-end device performance |

## Progress log

Update this table and the checklist after each task. Keep unverified results explicit.

| Task | Status | Findings and files changed | Verification | Next action |
|---|---|---|---|---|
| MAP-01 | In progress | MapLibre Android 11.5.0 uses OpenFreeMap Dark with a 55° pitch, −20° bearing and zoom 14.5. The app supplies one point and three layers for its halo, dot and label. The catalog places MDU at 9.91991° N, 78.11031° E. | [Android comparison at MDU and MAS](https://github.com/harig26ram/ticket-reminder-testers/actions/runs/51983660282) | Compare the tilted and level views with the three overlays toggled, then inspect the base map for the streak. |
| MAP-02 | Awaiting baseline evidence | The app draws only circles and a station label on the detail map. No app-authored line geometry has been identified. | No confirmed cause yet | Preserve the existing road and track geometry. |
| MAP-03–06 | Implemented, device comparison pending | Both station maps choose an OpenFreeMap basemap from the app theme. Existing track and label colors have more contrast. The map opens level and keeps its camera when the style reloads. Station 3D labels and orbit instructions are removed. | Local unit tests, lint and debug build passed | Verify both styles, station switching, and camera retention on Android. |
| MAP-07–09 | Implemented, device comparison pending | Station pin is amber. The optional approximate location dot is blue. Station details have zoom, recenter, on-demand location, full-screen map and a directions link. | Local unit tests, lint and debug build passed | Verify denial leaves the map usable. Check the directions link on a handset. |
