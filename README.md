# Daily Routine

An offline-only personal Android app, designed for one user on a Pixel 7 Pro. Kotlin, Jetpack Compose, Material 3 and Room. No Internet permission, cloud service, accounts or analytics.

## Milestone 0.4 — Interactive progress, calendar conflicts and prayers

- Progress tab: contribution-style heatmap with 13-week and one-year views, horizontally scrollable 48dp date cells, selected-day details, task status, reasons, and activity timestamps. All previous completion history remains accessible.
- Separate Tasks (punctuality) and Prayers (logged completion) heatmaps and streaks; prayer logging does not alter scheduled-task punctuality.
- Daily prayers on Today and Log: Fajr, Dhuhr, Asr, Maghrib, Isha; on Fridays Jumu’ah automatically replaces Dhuhr using the device's local date. Tap once to save the current time; tap a checked prayer to correct it. One entry per prayer per date, including when editing or restoring entries. This is manual logging, not a calculated prayer timetable.
- The prayer heatmap starts at the first recorded prayer; empty dates before that are not treated as missed. Incomplete current days retain the previous full-day streak until the day ends.
- Settings → Device calendar: optional Android Calendar Provider read access only. Google Calendar events must already be synced to the phone. No account login, network connection or calendar write permissions.
- Timed busy events overlapping a task's planned time or 30-minute grace window offer a conflict prompt in Today and at reminder time. All-day, free, canceled and declined events do not count as conflicts.
- Postpone for today only, to a suggested or custom free time later on the same date, or skip and provide a reason. Original planned time is retained; punctuality uses the revised time. The recurring time remains the same tomorrow.
- Calendar titles appear inside the app only; notifications say that a busy event overlaps, without revealing the event title. If calendar permission is unavailable, normal reminders continue.
- Room 3→4 migration preserves existing records, adds occurrence-level postponements and the original planned time. Prayer entries reuse the existing activity table.

See the [phase 4 device-test checklist](docs/usability-review.md#device-test-acceptance-checks-for-phase-4).

## Milestone 0.3 — One-tap activity logger

- From Today, tap Wake, Brush, or Meal once to save the current local timestamp, with immediate confirmation and Undo.
- The Log tab contains specific Breakfast, Lunch, Dinner and Snack buttons, a date-selectable timeline, and recent entry times.
- Meals do not require calorie information. Add a whole-number kcal value or optional note later, or leave it blank.
- Edit a log's category, actual date/time, calories or note. The exact original capture timestamp is retained even if the occurrence time is corrected.
- Confirm before deleting; a short-lived Undo action restores the entry.
- Repeated events are allowed, but rapid duplicate taps are debounced.
- Logged meal calorie totals include only values explicitly entered by the user; no target or advice is implied.
- Existing scheduled-task streaks and logs are unchanged and remain separate from activity entries.
- Room migration 2→3 adds the activity table and date/time index without altering task history.
- The GitHub artifact upload action is upgraded to v7.0.2 (Node.js 24 runtime). Older workflow-run annotations remain in GitHub history.
- Review each new interface against [the usability rubric](docs/usability-review.md), based on Shneiderman's eight golden rules and Nielsen's ten usability heuristics.

### Test build workflow

Push the current feature branch, then run:
```bash
git push -u origin "$(git branch --show-current)"
./scripts/download-build.sh
```
The script selects the push workflow for the exact local commit, waits for CI, then downloads the APK into a versioned Downloads directory. The signing secrets configured for v0.2 must be retained. Do not regenerate signing keys between builds.

See the [phase 3 device-test checklist](docs/usability-review.md#device-test-acceptance-checks-for-phase-3).

## Milestone 0.2 — Routine dashboard, accountability and settings

- Three-tab Today / History / Settings navigation.
- Explicit persistent System / Light / AMOLED-dark theme selection.
- Two separate streaks: all tasks completed (including late) and all tasks completed on time. Best records and a seven-day snapshot.
- Grace-period countdown with an optional reminder 5 minutes before the 30-minute window ends.
- Late and skipped task prompts with preset reasons and an optional note. Notification actions record the actual time immediately; when a reason is needed, the reason prompt notification opens the app directly. Unanswered reasons remain in the dashboard.
- Chronological completion history, including planned time, logging time, status and saved reasoning.
- Subtle progress and completion animations, haptic feedback for on-time in-app completion.
- Room 1→2 migration preserves existing task and completion records.
- First durable signing configuration: stable APK signing for trusted branch builds.

The streak is strict about punctuality but does not penalize a partially completed day until on-time completion becomes impossible. A late completion still counts toward the completion streak. Skipping breaks both. Removing an already-due task won't erase its current-day obligation. Adding a task doesn't retroactively affect previous dates. Dates with no eligible tasks do not count as streak days. A migration from 0.1 starts reliable streak tracking on the upgrade date because earlier task creation dates were not recorded.

### First upgrade and signing

The 0.1 preview used an ephemeral GitHub runner debug key. A new signing certificate normally cannot install as an update to that APK; **do not uninstall 0.1 if it has any records that you want to keep**. For a test-only install, you may uninstall 0.1 once, then install the first persistently signed build. Going forward, the private key must remain unchanged to preserve install-in-place updates.

Run this once from the local project folder:
```sh
./scripts/setup-ci-signing.sh
```
This generates a private signing key and password if absent, stores them outside the repository under ~/.local/share/daily-routine-android, and uploads them to private GitHub Actions secrets. Keep an encrypted backup of both files; do not commit or rotate them between APK builds. Public branch builds use repository secrets only for trusted push/workflow-dispatch events. Pull requests run tests without publishing signed APKs.

### 0.2 phone test

1. Settings → Light, AMOLED dark, Follow device; exit and reopen to verify selection persists.
2. Add a task 2 minutes ahead. Receive the first alert and use Done. Check History timestamp and progress.
3. Skip a task from the app and from a notification. Save a preset and note. Confirm History displays them. Dismiss a reason and confirm it remains available in Today.
4. For a late completion, create a task 31 minutes in the past, then Done; verify reason request and late status.
5. Let a task remain unfinished for 25 minutes with Protect my streak enabled; expect a warning around the last five minutes, unless Android throttles the alarm. Complete another task before the warning to verify no extra nudge.
6. Test reboot while a task is pending, then unlock the device. Test editing and removing reminders again after the upgrade.
7. Complete every task on time across two dates to check both streaks. Mark one late to break the punctuality streak while retaining the completion streak.

## Milestone 0.1 — Daily tasks and exact reminders

- Add, edit and remove repeating daily tasks with a time.
- Receive an exact alarm notification with **Done** / **Skip** actions.
- Record each day's first completion or skip with its original scheduled timestamp and actual timestamp.
- View upcoming, due, overdue, done-on-time, late and skipped states.
- Use system light or AMOLED-black dark mode.
- Reschedule after reboot (after first device unlock), app update, clock/time-zone change and exact-alarm permission grant.
- Catch an unsent reminder up within 30 minutes after its original scheduled time. Do not repeatedly send it on app restart.

The initial milestone intentionally did not request calendar permission, prompt for reasons, or implement the quick logger, weekly statistics or export.

## Build the APK

Install Android Studio with its bundled JDK 17 (or a separate JDK 17), Android SDK Platform 35 and Build Tools 35.0.0. Open this project directory and allow Gradle to sync. The first sync needs internet access to fetch dependencies; the installed app itself does not.

From the project directory on macOS/Linux:

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 17)  # macOS only, if JDK 17 is installed
./gradlew testDebugUnitTest assembleDebug
```

Windows: run `gradlew.bat testDebugUnitTest assembleDebug` using JDK 17.

The signed debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. It can be installed using Android's file installer, or `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Use the same signing key across updates; uninstalling to resolve mismatched signing erases local data.

### GitHub Actions

Pushing to main runs the unit tests and builds a debug APK. To download it, open **Actions** → the successful Android build → **Daily-Routine-debug** artifact, extract the APK, and transfer it to the phone. Version 0.2 and later publish only from trusted branch builds with a configured persistent private signing key. Keep the signing key secure for updates; never commit the keystore or its password.

## Phone-test checklist

1. Install, launch and grant Notifications and **Alarms & reminders** from the setup card.
2. Create a task scheduled for two minutes ahead. Close the app normally (do not force-stop), lock the phone, and verify a notification arrives near its planned time.
3. Expand the notification and tap Done. Reopen and verify the recorded time and on-time state.
4. Create another upcoming task, use Skip from its notification, and verify Skipped. Confirm reopening or tapping an action twice does not add duplicate records.
5. Edit a task to a new future time; confirm only the updated time alerts.
6. Remove a pending task and confirm its reminder no longer alerts.
7. Create tasks for separate future times, reboot and unlock the device, then verify notifications still arrive.
8. Disable exact-alarm access or notification access and check the setup card on the next launch.
9. For a late test, set a task at least 31 minutes earlier and mark Done manually; verify Done late.
10. Switch system themes and verify readability.

Android controls notification delivery (permission, channel controls, DND, force-stop and idle restrictions). Multiple exact alarms close together may be delayed by idle-mode throttling. If an alarm is late, the schedule time is still recorded separately from the tap time. This prototype is not intended for critical reminders.

## Design decisions

- Completion is unique per task/local date. Early completion and completion within 30 minutes after planned time both count on time. At exactly 30 minutes it is still on time.
- Editing a task changes its current and future schedule but does not rewrite saved completion records.
- Removing a task archives it and retains its previous completion records.
- Room tracks times as epoch milliseconds and task occurrences using local calendar dates. Scheduling recalculates against the device time zone rather than adding 24 hours.
- No cloud backup is enabled. Export and backup are later milestones.
- Calendar access is opt-in and read-only from 0.4 onward.

## Roadmap

- 0.2: Settings/theme selection, dashboard, streaks, grace warning, reason presets/notes, and history. Phone testing pending.
- 0.3: One-tap wake/brush/meal activity log, optional calories/notes, timeline, corrections and undo. Phone testing pending.
- 0.4: Interactive progress heatmaps, daily prayer log, and Calendar Provider read-only conflict handling. Phone testing pending.
- 0.5: Weekly on-time percentage, average delay, top reasons and CSV/JSON export.
- 1.0: Device testing, final polish and release.
