# Design Document — IRCTC Booking Reminder App

## 1. Research Findings: Popular Similar Apps

### 1.1 Train Tracking & Booking Reminder Apps

| App | Key Features | UI/UX Strengths |
|-----|-------------|-----------------|
| **Where is my train** (Google) | Live train tracking, PNR status, station timeline, offline support | Clean Material Design, card-based layout, real-time position on map, delay indicators |
| **NTES (Official)** | Live position, train schedule, PNR status | Functional but dated UI, data-dense |
| **RailYatri** | Live tracking, PNR, seat availability, food ordering | Rich feature set, tab-based navigation, color-coded status |
| **Trainman** | PNR status, live tracking, seat availability | Clean card layout, status badges, bottom nav |
| **ixigo Trains** | Booking, tracking, PNR, offers | Modern Material 3, smooth animations, glassmorphism cards |
| **Citymapper** | Transit routing, live arrivals, maps | Premium minimal design, purposeful color, excellent typography |
| **Transit App** | Live arrivals, maps, trip planning | Clean, fast, information-dense without clutter |
| **Citymapper** | Real-time arrivals, maps, routing | Minimal chrome, strong typography, purposeful color |

### 1.2 Key UI/UX Patterns from Top Apps

1. **Bottom Navigation** — 3-4 tabs max (Routes, Trips, Track, Settings)
2. **Card-based layouts** — Each route/trip is a card with key info at a glance
3. **Status badges** — Color-coded: green (on time), red (delayed), blue (current)
4. **Progress indicators** — Visual journey progress bars
5. **Frosted glass nav bars** — Translucent bottom navigation (BitChord style)
6. **Content-first** — Let data breathe, minimal chrome
7. **Thumb-reach zones** — Primary actions at bottom, navigation at bottom
8. **Real icons** — Not emoji, use proper iconography
9. **Tabular numbers** — For times, train numbers, delays
10. **Consistent spacing** — 8px grid system

### 1.3 BitChord Design Language (Liquid Glass)

BitChord is an open-source YouTube Music client with:
- **Frosted-glass UI** — Telegram-style translucent bars via Haze library
- **Dynamic theming** — Material palette extracted from album art
- **Apple Music-inspired** clean aesthetics
- **Smooth animations** with proper easing
- **Full-bleed content** — artwork fills the screen
- **Translucent navigation bars** — blur(40px) saturate(180%)
- **Light/dark/system modes**
- **No excessive gradients or glows** — purposeful color only

---

## 2. Open Source Map APIs (for Live Tracking)

### 2.1 Available Options

| Provider | Type | Free Tier | API Key | Android SDK | Style | Notes |
|----------|------|-----------|---------|-------------|-------|-------|
| **OpenFreeMap** | Raster/Vector tiles | Unlimited, no key | None required | MapLibre GL / Leaflet | Multiple styles | Best for zero-cost; no registration; OSM data |
| **VersaTiles** | Vector tiles (PMTiles) | Free, self-hostable | None | MapLibre GL | Custom styles | FLOSS stack; self-host option |
| **OpenMapTiles** | Vector tiles | Free (self-host) | MapTiler key for hosted | MapLibre GL / Mapbox | Custom styles | Open-source schema; works with MapLibre |
| **Mapsforge** | Offline vector maps | Free, offline | None | Native Android lib | Basic | Best for offline; Java-based API |
| **OSM US Tileservice** | Raster tiles | Free | None | Any tile loader | OSM standard | US-focused; Americana style |
| **MapLibre GL** | Rendering engine | N/A (engine) | N/A | Native Android SDK | N/A | Open-source fork of Mapbox GL; renders vector tiles |
| **OSMDroid** | Android map library | Free (tiles from OSM) | None | Native Android | OSM standard | Simple Android integration, offline support |
| **Leaflet** | Web map library | Free (tiles from OSM) | None | WebView-based | Customizable | Web-based, works in WebView |
| **Mapbox** | Vector tiles | 50K loads/mo free | Required | Native SDK | Custom styles | Commercial but generous free tier |
| **Google Maps** | Raster/Vector | $200/mo credit | Required | Native SDK | Google style | Best quality, costs money at scale |

### 2.2 Recommended for This App

**Primary: OpenFreeMap + MapLibre GL (Android)**
- Zero cost, no API key, no registration
- Vector tiles = crisp at any zoom level
- MapLibre GL Android SDK is well-maintained
- Supports custom styles (can match app theme)
- OSM data covers all of India

**Fallback: OSMDroid**
- Simpler integration (no native SDK complexity)
- Offline tile caching built-in
- Good for "Where is my train" style tracking

**For offline-first:** Mapsforge
- Pre-download map regions for frequent routes
- Works without internet

### 2.3 Selected Provider: OpenFreeMap + MapLibre GL

**Decision:** OpenFreeMap (primary) + MapLibre GL (rendering engine) + Mapsforge (offline fallback)

**Rationale:**
- OpenFreeMap: 100% free, no API key, no registration, unlimited requests, vector tiles, custom styles
- MapLibre GL: Open-source fork of Mapbox GL, native Android SDK, GPU-accelerated vector rendering
- Mapsforge: Offline vector maps for when network is unavailable (frequent routes pre-downloaded)
- OSM data covers all of India with station coordinates already in our bundled catalog

**Implementation Stack:**
- `org.maplibre.gl:android-sdk` — MapLibre GL Android SDK
- OpenFreeMap style URL: `https://tiles.openfreemap.org/styles/liberty`
- Station coordinates from bundled `stations.json` (9,109 stations with lat/lng)
- Train position interpolated between stations using schedule data (departure/arrival times + current time)
- For real live position: NTES scraping or paid indianrailapi.com key (user-configurable)

### 2.4 Implementation Notes

- Railly (reference app) uses **MapLibre GL** with OSM track geometry from `rail-segments.json`
- For live tracking, we need station coordinates (lat/lng) — already in our bundled `stations.json` (9,109 stations with lat/lng)
- Train position can be interpolated between stations using schedule data (departure/arrival times + current time)
- For real live position, need a paid API (indianrailapi.com) or NTES scraping

---

## 3. UI/UX Design Findings

### 3.1 Problems with Previous Designs

1. **Too much content density** — screens feel "full" from top to bottom
2. **Poor thumb reach** — important actions not at bottom
3. **Text alignment issues** — inconsistent spacing and hierarchy
4. **Generic "AI slop"** — gradients, glows, glassmorphism everywhere
5. **Widget looks mediocre** — needs premium polish
6. **No clear visual hierarchy** — everything competes for attention

### 3.2 Design Principles for Premium Look

Based on research of top apps (BitChord, Citymapper, Transit, Apple Music):

1. **Content-first** — Let data breathe; don't wrap everything in cards
2. **Thumb-reachable** — Primary actions at bottom, nav at bottom
3. **Strong typography** — 2-3 font sizes max, clear hierarchy
4. **Purposeful color** — One accent color, used only for actions/status
5. **Consistent spacing** — 8px grid, no random padding
6. **Real icons** — Not emoji, use proper iconography
7. **Subtle depth** — One shadow level, no colored glows
8. **Smooth animations** — 200-300ms, cubic-bezier easing
9. **Frosted glass** — Only on navigation bars, not everywhere
10. **Full-bleed content** — Let content extend to edges

### 3.3 Recommended Design Direction: "Clean Transit"

**Inspired by Citymapper + BitChord + Apple Music**

- **Background:** Pure black (#000000) with subtle radial glow at top
- **Surface:** rgba(255,255,255,0.04) with 1px border at rgba(255,255,255,0.06)
- **Accent:** Indigo (#6366f1) — used only for interactive elements and status
- **Typography:** SF Pro Display / Inter — 28px titles, 15px items, 12px secondary, 11px labels
- **Spacing:** 8px grid (8, 16, 24, 32, 48)
- **Cards:** No cards for list items — use list rows with subtle dividers
- **Navigation:** Frosted glass bottom nav (blur 40px, saturate 180%)
- **Animations:** 200ms cubic-bezier(0.4, 0, 0.2, 1) for all transitions
- **Icons:** Material Symbols (outlined) — consistent, clean
- **Numbers:** Tabular figures for times, train numbers, delays

### 3.4 Design Principles (Anti-AI-Slop)

1. **No decorative gradients** — gradients only on primary CTAs
2. **No glassmorphism everywhere** — frosted glass only on nav bars
3. **No glow effects** — single subtle shadow per element
4. **No emoji icons** — use proper iconography
5. **Purposeful color** — one accent, used only for actions/status
6. **Content-first** — let data breathe, minimal chrome
7. **Strong typography** — clear hierarchy, 2-3 sizes max
8. **Consistent spacing** — 8px grid, no random padding
9. **Real depth** — one shadow level, subtle borders
10. **Smooth animations** — 200-300ms, cubic-bezier easing

### 3.5 Screen Layout Principles

1. **Top bar:** Title + action button (sticky, frosted glass)
2. **Content:** Scrollable, with section headers
3. **Bottom nav:** 3 tabs (Routes, Trips, Settings) — sticky, frosted glass
4. **FAB:** Bottom-right, only on Routes screen
5. **Empty states:** Centered icon (muted) + text + CTA button
6. **Loading:** Skeleton shimmer (not spinners)
7. **Error:** Inline banners (not dialogs)

### 3.4 Screen Layout Principles

1. **Top bar:** Title + action button (sticky, frosted glass)
2. **Content:** Scrollable, with section headers
3. **Bottom nav:** 3 tabs (Routes, Trips, Settings) — sticky, frosted glass
4. **FAB:** Bottom-right, only on Routes screen
5. **Empty states:** Centered icon (muted) + text + CTA button
6. **Loading:** Skeleton shimmer (not spinners)
7. **Error:** Inline banners (not dialogs)

### 3.5 Widget Design (Premium)

- **Size:** 2×2 minimum, resizable
- **Background:** Frosted glass with subtle gradient
- **Content:** Train number + name, route, countdown, Open IRCTC button
- **States:** Has Reminder, No Trips, No Pending, Skipped
- **Update:** Every 15 min + on alarm fire + on app open
- **Live Update:** Lock screen / Always-On Display support

---

## 4. Final Decisions

### 4.1 Map Provider: OpenFreeMap + MapLibre GL (Primary) + Mapsforge (Offline)

- **OpenFreeMap**: 100% free, no API key, no registration, unlimited requests, vector tiles
- **MapLibre GL**: Open-source fork of Mapbox GL, native Android SDK, GPU-accelerated
- **Mapsforge**: Offline vector maps for frequent routes (pre-downloaded)
- **OSM data**: Covers all of India, station coordinates in bundled catalog

### 4.2 UI Design: "Clean Transit" (BitChord + Citymapper inspired)

- Frosted glass navigation bars (blur 40px, saturate 180%)
- Content-first layout with list-style rows
- Indigo accent (#6366f1) used only for interactive elements
- SF Pro Display / Inter typography with strong hierarchy
- 8px spacing grid, consistent throughout
- Tabular numbers for times, train numbers, delays
- Smooth 200ms cubic-bezier animations
- No decorative gradients, no glassmorphism on cards, no glow effects

### 4.3 Implementation Priority

1. **Live tracking screen** — MapLibre GL + OpenFreeMap tiles + station timeline
2. **Update UI** — Apply "Clean Transit" design principles to all screens
3. **Premium widget** — Frosted glass styling with proper sizing
4. **Test on real devices** — OEM battery optimizations, exact alarms, widget updates

### 4.4 Next Process

The design document is complete. Ready for implementation planning.

---

## 5. References

- BitChord (Liquid Glass): https://github.com/kushagrasinghx/BitChord
- Citymapper (transit UX): https://citymapper.com/
- Transit App: https://transitapp.com/
- OpenFreeMap: https://openfreemap.org/
- MapLibre GL: https://maplibre.org/
- Haze (frosted glass for Compose): https://github.com/chrisbanes/haze
- Material 3 Design: https://m3.material.io/
- Mobbin (UI inspiration): https://mobbin.com/
- Liquid Glass Design: https://liquidglassdesign.com/
