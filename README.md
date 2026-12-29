# Daily Routine

An offline-first personal Android app, designed for one user on a Pixel 7 Pro. Kotlin, Jetpack Compose, Material 3 and Room. No account, cloud synchronization or analytics. Only optional, explicitly requested Gemini meal estimates use Internet access.

## Milestone 1.0 — Combined phases 10 and 11

### Phase 10: design and performance
- New original Paper, Midnight, AMOLED, Forest and Lavender themes, plus Follow device. Warm surfaces, coloured actions, stronger typographic hierarchy, compact task agenda, an original animated seed companion and new launcher icon. Companion animation can be disabled in Settings. Nothing is copied from the referenced productivity apps.
- Bottom navigation is Today, Log, Growth, Progress and Settings. Routines/rest days are accessible through Today → Manage or Settings → Routines & rest days. Full Log is now directly accessible. Existing notifications, tasks, prayer settings, focus timer and exports continue.
- Today prioritizes today's actual routine, progress, next task and quick actions. Growth has coloured category cards; meal logging has a full-screen form.
- Performance: precompute routine/prayer and study/habit heatmap models off the main thread. The shared fixed-height, keyed lazy week strip renders visible weeks only with 48 dp selection targets. Indexed habit history avoids scanning every log for every calendar cell; goals and motivation use an indexed/background calculation. Historical streak calculations are moved off the UI thread and only recomputed when records/schedules/date or current grace-period eligibility changes. Stable Room flows, memoized day lists and scoped timer composition reduce unnecessary recompositions.
- Local synthetic JVM benchmark (730 days, 24 habits, 17,520 logs, 86 visible-period dates): naive repeated scans ~42.34 ms, indexed model construction ~0.93 ms, same completion counts. This is a calculation benchmark on the development Mac, not an Android rendering or frame-rate measurement. Test on Pixel.

### Phase 11: intentional logging and optional AI
- Wake, brush and prayer buttons open a clock picker. Press OK to save selected time, or cancel without a record. Past dates can be logged from Log. New prayer notification actions open the confirmation flow; routine task Done/Skip still records the actual action timestamp as designed. Separate capture timestamp is retained.
- Breakfast, lunch, dinner, snack and other meal open a details form with selectable date/time, food/portions description, optional kcal and protein/carbs/fat amounts. Save explicitly. Historical entries can be edited/deleted; local daily totals distinguish missing fields from zero and show coverage.
- Gemini setup is optional and disabled by default. Settings → Gemini meal estimates → Add API key, enter your own restricted key from Google AI Studio and supported model ID (default Gemini 3.5 Flash-Lite). A key is encrypted using Android Keystore and is not embedded in source, exported or sent to the GitHub build. A personal mobile key is not equivalent to proxy-backed production credential security; restrict quota/key, revoke if needed, and do not share it. See [Gemini API key documentation](https://ai.google.dev/gemini-api/docs/api-key).
- The only network request is a user-confirmed HTTPS estimate to Google's Gemini API. Only the food description and generic nutrition-estimation instruction are sent (not date, prayer, task or journal history). No auto-retries, telemetry or sync. API usage may incur charges depending on key/project. Estimates are approximate, include assumptions, and are editable; no dietary targets or advice. Manual logging works without a key or network. Live Gemini calls require the user's key and have not been exercised with personal food data in CI.
- Database schema 6→7 adds five nullable nutrition fields, preserving existing activities. JSON backup v3 reads v1/v2; CSV adds protein_g, carbs_g, fat_g, nutrition_source, estimate_note columns. No API key included. As always, export a JSON backup before updating and install over the previous persistently signed APK.

See [phase 10–11 device checklist](docs/usability-review.md#device-test-acceptance-checks-for-combined-phases-1011).

## Milestone 0.9 — Combined phases 8 and 9

A single test APK brings study, habits, goals, journaling and optional motivation into the existing offline app. The Growth tab replaces the bottom Log shortcut; the full activity logger remains available from Today → Quick log. Existing task and prayer analytics remain unchanged.

### Phase 8 — Personal growth
- **Focus:** configurable work, short break and long break durations; subject labels, pause/resume, finish early or discard, and manual dated sessions. The timer persists in Room, uses monotonic time during the same boot and restores from the wall-clock deadline after reboot. Completing a focus block saves one session; a break is never counted as study. Start the next block manually. Accurate notification delivery requires Android notification and exact-alarm permissions; otherwise the timer catches up when opened.
- **Habits:** count or amount targets with units and weekday schedules. Update a target from tomorrow without rewriting past records; archive from tomorrow, or correct quantities by selecting an earlier date.
- **Goals:** daily, Monday–Sunday weekly and calendar-month targets. Track study minutes, task completions and completed habits automatically, or enter a manual quantity per date. Targets begin on their creation date. Archived goals remain available by selecting earlier dates.
- **Journal:** dated private text reflections, wins and next steps; explicitly save, edit or delete. Journal contents are included in plaintext JSON backups but not spreadsheet CSV.
- **Insights:** separate interactive 13-week study and habit contribution grids, earlier periods, selected-day details and 30-day subject totals.
- **Widgets:** Today (task, habit, prayer and study summary) and Focus (timer state and estimated end time). Tap to open the relevant app screen; launcher widgets follow system light/dark colors, not the separate in-app theme. Widgets refresh on relevant changes, notification completion, reboot and periodic launcher updates.

### Phase 9 — Optional motivation
- XP and levels derived from recorded task completions, completed habit targets and focused minutes. Daily category caps limit point farming. No penalties or points for prayer, meals or journals. Corrections recalculate XP rather than duplicating rewards.
- Separate activity streak, personal records, milestone achievements and daily/weekly challenges. One missed day can be recovered per rolling seven days, when the day before it was active. Recovering a streak earns no points and cannot change strict task/prayer stats.
- Optional once-per-day adaptive check-in (off by default). A gentle message depends on recorded activity; planned rest days suppress it. XP/challenges can also be disabled separately.
- Progress animations are subtle. All data and notifications remain offline; no new network permissions or account.

### Upgrade and rollback
Room 5→6 adds only growth tables. It preserves existing records. JSON backup format v2 includes growth data and idle timer settings; v1 backups still import (growth will be empty). Active timers, transient alarm receipts and Android permissions are not restored. The CSV's existing 13-column layout gains study, habit and manual goal rows; journal text is intentionally JSON-only. Export a JSON backup before updating. Same signing key and app ID support in-place upgrade. A previous APK cannot safely open a newer Room schema: use Git branches/tags for source rollback, and restore a compatible backup only if needed.

See [phase 8–9 device checks](docs/usability-review.md#device-test-acceptance-checks-for-combined-phases-89).

## Milestone 0.7 — Combined phases 5, 6 and 7

One sideloadable test release combines analytics, advanced routines and offline prayer scheduling. The earlier v0.4 branch is preserved.

### Phase 5 — Analytics and local files
- Progress → Analytics: rolling 7-day and 30-day reports, on-time rate, average completed-task delay, daily trends, per-task outcomes, top saved late/skip reasons, and prayer completion by prayer type. Pending occurrences do not lower the on-time percentage; missed and skipped occurrences do. Early completion contributes zero delay. Rest days are excluded from task targets.
- Settings → Export CSV: task occurrences (including missed and pending), planned/actual and original postponed times, status, reasons, notes, plus activity/prayer entries, calories and capture timestamps. Existing records are preserved in export; inferred missed occurrences are bounded to the last 10 years. New completion logs preserve their recording timezone; older records fall back to the current device zone.
- Settings → Export JSON backup / Restore JSON backup: portable structured backup of all tasks, schedule versions, completions, activities, postponements, rest dates and prayer configuration. Restore validates format, IDs, dates, duplicate prayers and references before a confirmation, then replaces local records in one Room transaction and reschedules alarms. It does not transfer Android permissions, signing secrets, transient notification receipts, theme or calendar/grace toggles. JSON and CSV are **unencrypted**; choose a local folder and store these files securely. CSV is for analysis, not restoration.

### Phase 6 — Advanced routines
- New Routines tab: create and manage repeating or one-time tasks, choose specific weekdays, configure different weekend times, optional category and priority, plus 5/15/30-minute advance reminders. Original at-time reminder and optional grace warning continue. Advance reminders stay within the occurrence's local calendar date.
- One-time task dates can be selected up to 365 days ahead. Versioned schedules preserve historical recurrence and times: changes start today when the occurrence has not yet become due; an already-due, completed or postponed occurrence keeps its schedule and changes begin tomorrow.
- Routines → Plan rest days: inclusive vacation range up to 90 days at a time. Rest days suppress task reminders and pause task streaks, while recorded task logs remain accessible. Cancel upcoming rest dates or clear the remaining range. Prayer schedules are independent.
- Correct or undo a completion from Today task options, Progress date details or All history. Corrections retain planned time and recompute status. Undo restores a pending occurrence and its reminder when still within grace.

### Phase 7 — Offline prayer timetable
- Settings → Prayer timetable (or Today → Daily prayers): logging-only, calculated, or manual daily times. Calculation uses the locally bundled [Adhan Java library](https://github.com/batoulapps/adhan-java), pinned to Maven artifact `com.batoulapps.adhan:adhan:1.2.1`. No runtime network or location permission.
- Enter approximate city coordinates manually, use the phone's timezone, select Karachi/Muslim World League/North America/Egyptian/Umm al-Qura methods, Hanafi or standard Asr, high-latitude twilight rule and per-prayer minute adjustments. Karachi/Hanafi are initial selectable settings, not inferred religious preferences. Verify the preview against your local mosque timetable.
- Manual mode is available if astronomical times cannot be calculated reliably, especially at high latitudes. Defaults are editable placeholders, not a verified timetable. Invalid or unavailable calculated times do not trigger invented alerts. Jumu’ah congregation time must be entered explicitly; it is not derived from Dhuhr.
- Individual switches for Fajr, Dhuhr, Asr, Maghrib, Isha and Jumu’ah; Friday automatically replaces Dhuhr. Prayer reminders have their own Android channel and a Log prayer action, with duplicate protection, 5-minute catch-up, and reboot/timezone/package-update rescheduling. Late-night Isha logged from the notification retains its scheduled prayer date.
- Existing prayer completion heatmap, timestamps and manual logging remain available in every mode.

### Update and testing
Room schema migration 4→5 seeds existing tasks as daily routines, adds historical schedule versions, rest days, prayer configuration/receipts and optional completion timezone. It does not delete existing data. Install the new APK over v0.4 with the same signing certificate; do not uninstall to resolve signing conflicts. The previous branch is still available, but Android/Room cannot safely downgrade the new local database to an older APK.

Run from the project folder:
```sh
git push -u origin feature/v0.7-routines-analytics-prayers
./scripts/download-build.sh
```
See [combined release phone checks](docs/usability-review.md#device-test-acceptance-checks-for-combined-phases-57). All Android/Compose/Room compilation and on-device notification checks remain release gates; the local Mac has no Android SDK.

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
- 0.7 (combined phases 5–7): Analytics, export/restore, recurring and one-time schedules, priorities, rest days, corrections, configurable offline prayer timetable and reminders. Android CI/device testing pending.
- 0.8: Personal-development modules (Pomodoro, study sessions, goals, habits, journal and widgets).
- 0.9: Optional motivation system, records, milestones, challenges and animations.
- 1.0: Device reliability testing, accessibility audit, backup recovery and release polish.
