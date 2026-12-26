# Daily Routine

An offline-only personal Android app, designed for one user on a Pixel 7 Pro. Kotlin, Jetpack Compose, Material 3 and Room. No Internet permission, cloud service, accounts or analytics.

## Milestone 0.1 — Daily tasks and exact reminders

- Add, edit and remove repeating daily tasks with a time.
- Receive an exact alarm notification with **Done** / **Skip** actions.
- Record each day's first completion or skip with its original scheduled timestamp and actual timestamp.
- View upcoming, due, overdue, done-on-time, late and skipped states.
- Use system light or AMOLED-black dark mode.
- Reschedule after reboot (after first device unlock), app update, clock/time-zone change and exact-alarm permission grant.
- Catch an unsent reminder up within 30 minutes after its original scheduled time. Do not repeatedly send it on app restart.

This milestone intentionally doesn't request calendar permission, prompt for reasons, or implement the quick logger, weekly statistics or export.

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

Pushing to main runs the unit tests and builds a debug APK. To download it, open **Actions** → the successful Android build → **Daily-Routine-debug** artifact, extract the APK, and transfer it to the phone. GitHub-hosted runs can use different debug keys; for reliable upgrades, configure a permanent private signing key before collecting valuable data. Never commit the keystore or its password.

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
- No Google Calendar permissions are requested until the read-only calendar milestone.

## Roadmap

- 0.2: Reason presets/notes, late and skipped history; harden reminder behavior after phone feedback.
- 0.3: One-tap wake/brush/meal log and optional calories.
- 0.4: Calendar Provider read-only conflict handling.
- 0.5: Weekly on-time percentage, average delay, top reasons and CSV/JSON export.
- 1.0: Theme selection, device testing, durable signing and release.
