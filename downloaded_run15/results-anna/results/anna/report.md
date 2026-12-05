# QA Report — Anna

**Device:** Small phone, Android 11 (Nexus 5), 1080x1920, font scale x1.3, theme light, language en-GB  
**Persona:** Anna, retired teacher, 68, low patience with jargon, uses large text  
**Goal:** Set up her first train reminder end to end without help

## 5-line summary

Anna opened the Booking Reminder app, dismissed the Exact Alarms permission and widget onboarding screens, and reached the main screen with no routes. She created her first route: train 12345, "Morning Express", departing 10:00 AM and arriving 12:00 PM, travel class SL. She tapped Save, saw a "Route saved" toast, and after relaunching the app the route card was visible on the main screen. Anna completed her goal — setting up her first train reminder end to end without help.

## Issues (most severe first)

### 1. Route name cut off on main screen card
- **Screens:** 25
- **Steps to reproduce:** Create a route with a longer name such as "Morning Express", save it, return to the main screen.
- **Actual result:** The route card shows "Morning Expr..." — the name is truncated with an ellipsis.
- **Expected result:** The full route name fits on the card, or the card wraps to a second line.
- **Severity:** minor
- **Why it matters for Anna:** At font scale x1.3 on a small screen, longer route names get cut off, so she can't read the full name she chose.

### 2. AM/PM buttons too small (accessibility touch target)
- **Screens:** 09–16, 18–21
- **Steps to reproduce:** Open the time picker for departure or arrival and look at the AM/PM toggles.
- **Actual result:** The screen.py accessibility check flagged AM (25x35 dp) and PM (24x35 dp) as under the 48 dp minimum touch target.
- **Expected result:** AM/PM buttons are at least 48 dp so they are easy to tap.
- **Severity:** minor
- **Why it matters for Anna:** Small, closely spaced toggles are harder to tap accurately with large text enabled; this did not block the task but is fiddly.

### 3. Keyboard hides the departure/arrival time pickers
- **Screens:** 05
- **Steps to reproduce:** On the New Route form, tap a text field so the keyboard opens, then try to set the departure or arrival time.
- **Actual result:** The on-screen keyboard covers the time pickers; the user must dismiss the keyboard first (BACK) before the time selectors are reachable.
- **Expected result:** The form scrolls or the pickers stay visible above the keyboard.
- **Severity:** minor
- **Why it matters for Anna:** An extra, unexpected step ("why did the time picker disappear?") that slows setup and could confuse a first-time user.

## Device-specific layout problems

- **Route card truncation (screen 25):** "Morning Expr..." is cut off at the right edge of the card. This is the main cut-text problem on this small phone at x1.3 font.
- No off-screen buttons were found; the floating "Add route" button at bottom right stays reachable, and the header Back/Save buttons fit.
- No contrast or theme problems on the light theme.
- The permission and widget onboarding screens laid out cleanly with no cut text.

## The persona's opinion, in her own words

"I did it myself — no help needed. The form was easy to fill in and I liked the big 'Route saved' message. I wish the route name showed in full on the home screen instead of being cut off, and the morning/afternoon buttons are fiddly, but I'd keep the app."

**Score: 8/10**

## Evidence

Screenshots `results/anna/01.png` through `results/anna/25.png` document each step: welcome screen (01), permission (02), widget (03), main screen (04), new-route form (05–22), save toast (23), and route card on main screen after relaunch (25).