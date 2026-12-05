## Summary

Tested as persona anna (retired teacher, 68, low patience with jargon, large text) on a small Android 11 phone (Nexus 5), font scale x1.3, light theme, en-GB. Goal: set up her first train reminder end to end without help. The onboarding (welcome → permission → widget → main screen) completed cleanly with no cut text, and Anna successfully created and saved her first route ("Morning Express", London to Manchester, SL class, Departure 4:38 PM, Arrival 10:40 PM). The saved route appears on the main screen. However, several issues — unexplained travel-class jargon, cut-off explanatory fine-print, an erratic time picker, and a truncated route-name card — made the setup harder than it should be for a large-text user who dislikes jargon.

## Issues (most severe first)

### 1. Travel-class codes shown as unexplained jargon
- **Screens:** New Route — 18, 19, 20
- **Steps to reproduce:** Open New Route screen; look at the "Travel class" row of chips: EA, 1A, 2A, 3A, SL, 2S, CC, EC.
- **Actual result:** Codes are displayed with no labels. Only a bottom fine-print line attempts to explain them.
- **Expected result:** Each chip should show a short plain-language label (e.g. "Sleeper", "Second sitting") so a first-time user isn't forced to decode codes.
- **Severity:** major — directly conflicts with anna's stated low patience with jargon.

### 2. Explanatory fine-print cut off at the bottom of the screen
- **Screens:** New Route — 18, 19, 20
- **Steps to reproduce:** Open New Route screen; scroll to the bottom fine-print line below the travel-class chips.
- **Actual result:** The line reads "AC: 1A first class, 2A second class, 3A third class, EC executive. Non" and is cut off mid-word at the screen edge (then continues with "AC chair car" only after scrolling in 19).
- **Expected result:** The full explanation should fit on screen without being cut off, especially at font scale 1.3.
- **Severity:** major — anna (large-text user) cannot read the full explanation that defines the jargon in issue #1.

### 3. Time-picker hour buttons behave erratically
- **Screens:** New Route — 09, 10, 12, 13, 16, 17
- **Steps to reproduce:** Open a time picker; tap "Increase hour" repeatedly (or "Decrease hour") and watch the value.
- **Actual result:** Values jump unpredictably — e.g. 04→03 on "increase", then 03→10→12 on further increases, then 12→04 on decreases. It took many taps to land on a usable hour.
- **Expected result:** Increase/decrease buttons should change the hour by one in a predictable direction.
- **Severity:** major — confusing and slow; risks setting the wrong reminder time for a user with low patience.

### 4. Saved route name truncated on the main-screen card
- **Screen:** Main — 22
- **Steps to reproduce:** Save a route with a long name ("London to Manchester"); return to the main screen.
- **Actual result:** The card shows "Lond on t..." — the route name is truncated and hard to recognize.
- **Expected result:** The route name should be fully visible or the card should show enough to identify the route.
- **Severity:** minor/cosmetic — Anna can still see her route, but can't read the full name at a glance.

## Device-specific layout problems (small phone, font scale x1.3)

- The bottom fine-print on New Route is cut off at screen edge (issue #2 above) — only visible after scrolling, and still clipped at "Non" in 18/20.
- All other screens (welcome 01, permission 02, widget 03, main 04/22) fit the small screen with no cut text or off-screen buttons.
- Touch-target accessibility: "Save" button flagged as under 48 dp (113×32 dp) on the New Route screen (18/19/20) — minor.

## Persona's opinion (anna, in her own words)

"I managed to set up my first train reminder, but it wasn't as simple as it should be. I don't like all these codes — EA, SL, 2A — without any plain words beside them, and the little note at the bottom that's supposed to explain them gets cut off so I can't even read it. The time buttons jumped around and I lost count of how many times I had to tap. I'd keep the app because it does what it promises, but I'd want a friend to help me the first time. Score: 5/10."
