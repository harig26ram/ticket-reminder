# Anna's test report — Booking Reminder (Android)

## 5-line summary
- Device: Small phone, Android 11 (Nexus 5), font scale 1.3, light theme, en-GB
- Persona: Anna, retired teacher, 68, low patience with jargon, large text
- Goal: set up her first train reminder end to end without help
- Outcome: welcome → permissions → widget → main screen → added route "Tatkal Express / Morning Delhi to Agra / 8:00 AM → 11:00 AM / Second Sitting / saved" with no help needed
- Layout problem: the saved route name is cut off on its card ("Mornin g Delhi…")

## Issues, most severe first

### Route name cut off on route card — minor
- Screenshot: 17
- Steps to reproduce: add a route with a long name ("Morning Delhi to Agra"), save it, look at the route card on the main screen
- Actual result: the route name is truncated mid-word and wrapped as "Mornin g Delhi…"
- Expected result: the full route name fits on the card, or wraps at word boundaries without splitting words
- Severity: minor — the name is entered and saved correctly (visible in full on the New Route screen), but the card looks broken and could confuse a new user

## Device-specific layout problems
- On the small phone at font scale 1.3, longer route names do not fit on the saved route card and get cut off mid-word (screen 17).
- All onboarding screens (welcome, permission, widget) fit the screen with no cut text; buttons are reachable; nothing is hidden by the keyboard once dismissed.

## Persona's opinion
Anna says: "I managed it all by myself, which is more than I expected. The screens are plain and friendly, and the buttons are easy to tap. I'd keep it — but that first saved card looks a bit untidy with the name cut in half, and I'd want to trust that my reminder is really saved." Score: 8/10.
