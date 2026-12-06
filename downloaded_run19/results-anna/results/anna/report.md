# Anna's test report — Ticket Reminder (Android)

**Persona:** Anna, retired teacher, 68, low patience with jargon, uses large text.
**Device:** Small phone, Android 11 (Nexus 5), 1080x1920, font scale x1.3, theme light, language en-GB.
**Goal:** Set up her first train reminder end to end without help.

## 5-line summary

Anna opened the Ticket Reminder app, worked through the onboarding (exact alarms permission, widget prompt), and reached the main screen with no routes yet. She created a new route — Gatimaan Express, Delhi to Agra, departing 8:18 AM, arriving 10:19 AM, Sleeper class, with Tatkal booking reminder — and saved it successfully. The saved route then appeared on the main screen. No crashes occurred. Layout at 1.3x font scale was clean throughout with no cut-off text.

## Issues (most severe first)

### 1. Time picker defaults to PM when AM/PM is not explicitly tapped
- **Screenshots:** 12, 19 (wrong result); 14–16, 20–21 (fix applied)
- **Steps to reproduce:** Open New Route, open the Departure time picker, leave AM/PM untouched, tap OK. Same for Arrival.
- **Actual result:** The time is saved as PM (8:18 PM, 10:19 PM) even though Anna wanted a morning train.
- **Expected result:** The picker should remember a sensible default (or require an explicit AM/PM choice) so a morning train isn't saved for the evening.
- **Severity:** minor — Anna noticed and corrected it by reopening the picker and tapping AM, but it cost two extra attempts per field and could easily lead to a wrong reminder time.

### 2. Save button touch target is smaller than the 48 dp minimum
- **Screenshots:** 13, 22 (accessibility check measured 113x32 dp at top-right)
- **Steps to reproduce:** On the New Route screen, look at the Save button in the top bar.
- **Actual result:** The Save button is 32 dp tall, below the 48 dp accessible touch-target minimum.
- **Expected result:** Touch targets should be at least 48 dp so they are easy to tap.
- **Severity:** minor — it is still tappable, but harder for a low-vision / large-text user.

## Device-specific layout problems

None found at this device's settings. On the small phone with font scale x1.3 and en-GB, all screen text fits, no labels are cut off, and no buttons are pushed off-screen. The onboarding, permission screen, widget screen, empty-state main screen, and the New Route form all laid out correctly. (The on-screen keyboard covers the lower part of the New Route form while typing, which is standard Android behaviour and not a defect.)

## The persona's opinion, in her own words

"I managed to set up my first train reminder all by myself, which is what I wanted. The screens were clear and the big text was easy to read. I did find it annoying that the time kept saving for the evening when I wanted the morning — I had to do it twice. I'd keep the app, but I'd hope that gets fixed."

**Score: 8/10** — would keep using the app.
