# Test Report — persona: anna

## 5-line summary

**Device:** Small phone (Nexus 5), Android 11, font scale 1.3x, light theme, en-GB.
**Persona:** Anna, retired teacher, 68, low patience with jargon, uses large text. Goal: set up her first train reminder end to end without help.
**Result:** Goal achieved — a train reminder (12345 "Morning train to London", 10:44 AM → 12:00 PM, Sleeper) was created and saved on the main screen with no crashes.
All screens (welcome, permission, widget, new route) fit the small phone at 1.3x font scale with no cut-off text.
One minor usability issue: the time picker's AM/PM period is not clearly marked as selected and defaulted to PM instead of AM.

## Issues (most severe first)

### 1. Time picker AM/PM period not clearly indicating selection
- **Severity:** minor
- **Screen:** New Route → departure/arrival time picker
- **Screens:** ["14", "16"]
- **Steps to reproduce:** Open the New Route form, tap a time picker "Open time picker" button, observe the AM/PM period row.
- **Actual result:** Neither AM nor PM is visually highlighted as the active choice. The picker defaulted to PM for departure, so a morning train showed as 10:44 PM until manually corrected to AM.
- **Expected result:** The active period (AM or PM) should be clearly indicated (e.g. bold, tint, or selection outline) so a user cannot accidentally set a morning train for the evening.

### 2. Minute picker decreases by large increments
- **Severity:** cosmetic
- **Screen:** New Route → time picker
- **Screens:** ["11", "12"]
- **Steps to reproduce:** In the time picker, set minutes to 04, then tap "Decrease minute" four times.
- **Actual result:** Minutes jumped from 04 to 44 (large decrement per tap), rather than stepping down one minute at a time.
- **Expected result:** Tapping decrease should change the minute by a small, predictable amount (e.g. 1 minute) so fine adjustments are easy.
- **Note:** Did not block setting up the reminder; acceptable times were still reachable.

## Device-specific layout problems

None. On the Nexus 5 (1080x1920) at font scale 1.3x:
- Welcome screen: title, subtitle, and "Get Started" button all fit with room to spare.
- Permission screen: "Exact Alarms Permission" title, explanatory text, and granted badge all visible.
- Widget screen: title, description, preview placeholder, and button all fit.
- New Route form: all fields (train number, route name, departure, arrival, travel class) plus Save button fit within the screen; keyboard did not hide required controls once dismissed.
- Main screen with saved route: train number, route name, class (SL), type (Tatkal), and Delete button all visible and readable.

No cut-off text, no off-screen buttons, no broken layout on this device.

## Persona's opinion (in her own words)

"I'm not one for complicated apps, but this one was straightforward. The writing is plain, the buttons are big enough for my eyes, and I got my train reminder set up without asking anyone for help. I'd keep it."

**Score: 8/10**

Would keep the app: yes. The setup flow is clear, text is readable at her font size, and the core task (first train reminder) completes end to end. The AM/PM period ambiguity is the only blemish — it caused a moment of doubt ("did I just set this for tonight?") but was easy to fix once noticed.