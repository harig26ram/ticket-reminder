# Test report — persona anna

**Device:** Small phone, Android 11 (Nexus 5), API 30, font scale 1.3, light theme, en-GB. App: com.ticketreminder (Booking Reminder), already installed and open.

**5-line summary:** Anna (retired teacher, 68, large text, no patience for jargon) opened the app and worked through onboarding (permissions, widget promo) to the main screen. She created her first route: train "12345", route name "London to Manchester", departure 8:00 AM, arrival 10:00 AM, and saved it. A "Route saved" confirmation appeared and the route is listed on the main screen — her goal (set up a first train reminder end to end, without help) was achieved. However, several screens show cut-off text and unexplained jargon ("Tatkal", "Anubhog", "SL"), which clashes with her profile. Score: 7/10 — she would keep the app but only because the core flow works; the rough edges would annoy her.

## Issues (most severe first)

### 1. Train number/name not reliably shown back (major)
- Screens: 15 (main screen card), 16 (Edit Route)
- Steps: On New Route, enter "12345" in "Train number or name", fill route name/times, Save. Re-open the route from the main screen.
- Actual: The main card shows "12345", but the Edit Route screen's train field is blank — it is unclear whether the entered train number was really saved, and the user cannot verify or correct it.
- Expected: The saved train number should appear in the field when editing.
- Severity: major (data she entered may be lost or wrong without her knowing).

### 2. Route card summary is unreadable (major for trust, minor for task)
- Screen: 15
- Steps: Look at the saved route card on the main screen.
- Actual: Where the departure/arrival times should appear, only the word "to" is visible (centre 180,396), alongside unclear labels "SL" (194,508) and "Tatkal" (357,508). Anna cannot see at a glance when her reminder is for.
- Expected: The card should show the full time range (e.g. "8:00 AM to 10:00 AM") and plain class info, not cut-off fragments.
- Severity: minor (task already done), but it defeats the purpose of a reminder card at a glance.

### 3. Delete button sits right next to the route name (minor)
- Screen: 15
- Steps: View the saved route card.
- Actual: The "Delete route" button (centre 900,235) is placed immediately beside the route name "London to Manchester" (centre 621,235) on the same line. On a small phone at 1.3x text, a mis-tap could delete the route she just set up, with no undo apparent.
- Expected: Separate the delete action from the route name (e.g. an overflow menu or clearly separated button).
- Severity: minor (accidental deletion risk).

### 4. Onboarding description text cut off at the right edge (cosmetic, repeated)
- Screens: 02, 03
- Steps: Proceed through onboarding.
- Actual: "To deliver reminders at the exact minute (e.g. Tatkal at 10:00 AM), th…" cuts off at "th", and "Add the Booking Reminder widget to your home screen to see upcoming bo…" cuts off at "bo". Long lines don't wrap at font scale 1.3.
- Expected: Text should wrap so the full sentence is visible.
- Severity: cosmetic (happens twice, blocks nothing).

### 5. Unexplained jargon (cosmetic/minor)
- Screens: 02, 09
- Steps: Onboarding and New Route form.
- Actual: "Tatkal" is used as an example on the permission screen; the travel class list offers "Anubhog", "First AC", "Second AC", "Third AC", "Sleeper" with no explanation. A retired teacher in en-GB has no reason to know these Indian rail terms.
- Expected: Plain-language examples and labels, or tooltips/explanations.
- Severity: minor (confusing, does not block the task).

## Device-specific layout problems (Small phone, Android 11, font scale 1.3)

- Screen 02 / 03: descriptive paragraphs are horizontally cut off (reported above as issue 4).
- Screen 15: route card line shows only "to" between the times, plus cramped "SL" / "Tatkal" labels (issue 2).
- Screen 15: "Delete route" button almost touching the route name (issue 3).
- No crashes occurred; keyboard dismissed cleanly; the "Route saved" toast gave clear feedback. Permissions were already granted, which helped Anna get through without help.

## Persona's opinion (in her own words)

"I managed it on my own, which I like — the 'Route saved' message told me it worked. But I don't know what 'Tatkal' or 'Anubhog' mean, my train number disappeared when I came back to check it, and the card just says 'to' instead of the time. It does the job, but it feels careless. I'd keep it for now and hope it gets tidied up."

**Score: 7/10 — would keep the app.**
