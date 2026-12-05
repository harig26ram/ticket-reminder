# Test report — anna (retired teacher, 68, large text)

**Device:** Small phone, Android 11 (Nexus 5), font scale x1.3, theme light, language en-GB  
**Persona goal:** Set up her first train reminder end to end without help  
**Result:** Goal achieved — route "London to Edinburgh" saved successfully

---

## 5-line summary

Anna, a retired teacher using large text on a small Android 11 phone, opened the Booking Reminder app and tapped through onboarding (permissions already granted, widget step skipped). She added a new route named "London to Edinburgh" with departure 4:20 AM and arrival 4:20 PM, travel class SL (sleeper), and tapped Save. The route was saved and the home screen now shows one route. The app is usable for her main task, but she hit a clear AM/PM bug when first setting times.

---

## Issues, most severe first

### 1. Departure time saved as PM instead of AM (major)
**Screens:** 12, 17, 18  
**Steps to reproduce:** Open the time picker for departure, set hour 10, minute 48, period AM, tap OK.  
**Actual result:** The screen shows "10:48 PM" instead of "10:48 AM" — the AM/PM choice did not stick.  
**Expected result:** The chosen period (AM) is saved and displayed.  
**Severity:** major — a user like Anna could set a reminder for the wrong time of day without noticing.

### 2. "Overnight trains not supported yet" error blocks saving (blocker until times fixed)
**Screens:** 15, 16  
**Steps to reproduce:** Set departure to a PM time and arrival to a later PM time on the same day, tap Save.  
**Actual result:** An error "Overnight trains not supported yet" appears and Save does nothing.  
**Expected result:** Either same-day PM-to-PM journeys are allowed, or the error explains clearly what is wrong and how to fix it.  
**Severity:** blocker — Anna was stuck until she changed the departure to AM.

### 3. Tatkal booking button sits at the very right edge of the screen (minor)
**Screens:** 15, 18  
**Steps to reproduce:** Look at the bottom right of the New Route screen.  
**Actual result:** The "Tatkal booking" button is drawn at the extreme right edge (centre x=980 of 1080 px screen), close to the screen edge and hard to tap accurately on a small phone.  
**Expected result:** The button is fully inside the screen with comfortable tap padding.  
**Severity:** minor — it is still tappable, but awkward for Anna's large-text, small-phone setup.

---

## Device-specific layout problems

No text is cut off and no buttons are hidden by the keyboard on this device at font scale 1.3. All elements fit within the 1080×1920 screen. The Tatkal button at the right edge is noted above.

---

## Accessibility

Screen 09 flagged controls with no accessible name (travel class chip row). Each chip (EA, 1A, 2A, 3A, SL, 2S, CC, EC) should have a content description so screen readers can announce the class name. Minor — does not stop the task, but worth fixing.

---

## Persona's opinion in her own words

"I managed to set up my reminder without asking anyone for help, which is what I wanted. The app is plain and easy to read with my large text, and I like that it tells me plainly what each travel class means. But I was cross when I set the morning time and it saved as evening — I could have been woken up at the wrong hour. Once I spotted it and fixed it, everything worked. I would keep the app, but I'd want that time bug fixed first."

**Score: 7 / 10**
