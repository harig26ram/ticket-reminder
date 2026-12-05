# Anna's Smoke Test Report — Booking Reminder (Android)

**Device:** Small phone, Android 11 (Nexus 5), font scale x1.3, theme light, language en-GB  
**Persona:** Anna, retired teacher, 68, low patience with jargon, large text user. Goal: set up her first train reminder end to end without help.

## 5-line summary

Anna opened the Booking Reminder app on a small Android 11 phone with x1.3 font scale. The welcome, permission, and widget onboarding screens all loaded cleanly with no cut text, and she reached the "New Route" screen. She entered train number "GWR403" and route name "London to Bristol" successfully, but could not set departure/arrival times because the "Select time" button in the time picker modal closes the modal instead of opening a picker. Tapping Save produced validation errors ("Set both departure and arrival times to continue", "Choose a train from the list to continue") but no train list ever appeared. Anna could not complete her goal of setting up a first train reminder without help.

## Issues

### 1. Time picker "Select time" button closes the modal instead of opening a picker
- **Screenshots:** 09, 10, 11, 12, 13, 14, 15, 16
- **Steps to reproduce:** Open New Route screen, tap "Open time picker" under Departure, tap the "Select time" button inside the modal.
- **Actual result:** The time picker modal dismisses; no time selector appears; departure/arrival times remain unset.
- **Expected result:** Tapping "Select time" opens a time picker so a departure time can be chosen.
- **Severity:** blocker

### 2. No train list appears; "Choose a train from the list to continue" with no list to choose from
- **Screenshots:** 18, 19, 20
- **Steps to reproduce:** Fill train number ("GWR403") and route name, tap Save.
- **Actual result:** Red validation message "Choose a train from the list to continue" appears, but no train list is shown anywhere on screen; tapping the train field does not reveal a list.
- **Expected result:** A list of matching trains appears for selection, or the typed train number is accepted.
- **Severity:** major

### 3. Cannot complete route setup because times cannot be set
- **Screenshots:** 18, 19
- **Steps to reproduce:** Attempt to save a route without departure/arrival times.
- **Actual result:** Save is blocked by "Set both departure and arrival times to continue".
- **Expected result:** Route can be saved, or times are optional with a sensible default.
- **Severity:** major (caused by issue 1)

## Layout / device fit

No cut text, off-screen buttons, or broken layout were observed on this small phone at x1.3 font scale. All screens (welcome, permission, widget, New Route) fit the screen and text is fully readable. Travel class "SL" is pre-selected with a visible green indicator.

## Anna's opinion (in her own words)

"I can't even set my first train reminder — the time button just closes and there's no train list. I'd need help from my grandson to use this, and I don't want to ask every time. I would not keep the app."

**Score: 3/10**
