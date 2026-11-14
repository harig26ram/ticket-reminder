# Task 5 Implementation Checklist

## Step 1: Extend AlertState enum
- [ ] Modify `Types.kt` to extend AlertState from {PENDING, SKIPPED} to {PENDING, SCHEDULED, FIRED, SKIPPED}

## Step 2: Create scheduling package files
- [ ] Create `PermissionGate.kt`
- [ ] Create `Notifications.kt` (channels + builder)
- [ ] Create `NotificationDispatcher.kt` (shared logic for AlarmReceiver/ReminderWorker)
- [ ] Create `ReminderWorker.kt` (CoroutineWorker)
- [ ] Create `AlarmReceiver.kt`
- [ ] Create `BootReceiver.kt`
- [ ] Create `ExactAlarmScheduler.kt`
- [ ] Create `WidgetUpdater.kt` (no-op placeholder)

## Step 3: Modify AndroidManifest.xml
- [ ] Register AlarmReceiver with android:exported="false" and explicit intent-filter
- [ ] Register BootReceiver with android:exported="false" and explicit intent-filter

## Step 4: Modify AppContainer.kt
- [ ] Expose ExactAlarmScheduler instance
- [ ] Expose PermissionGate

## Step 5: Write Robolectric test
- [ ] Create `SchedulerTest.kt` with test cases for:
  - schedule trip with 2 PENDING + 1 SKIPPED reminder → exactly 2 alarms registered
  - triggerAtMillis matches reminder fireAt epoch millis
  - requestCode matches scheme (tripId * 10 + type.ordinal)
  - trip alert states in DB flipped PENDING→SCHEDULED (SKIPPED stays SKIPPED)
  - cancel(tripId) → 0 alarms for that trip
  - permission denied (Robolectric shadow setCanScheduleExactAlarms(false)) → 0 alarms + isDegraded == true

## Step 6: Run test and verify
- [ ] Run `.\gradlew.bat testDebugUnitTest --tests "com.ticketreminder.scheduling.SchedulerTest"` → pass

## Step 7: Commit
- [ ] Commit with message `feat(scheduling): exact alarms + receivers + notification channels`

## Step 8: Generate report
- [ ] Write report to `.superpowers/sdd/2026-11-14-irctc-booking-reminder-md/task-5-report.md`