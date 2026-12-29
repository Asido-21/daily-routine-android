# Usability review

Use these checks before treating a feature branch as a phone-tested release. This is the app's practical review rubric, based on Shneiderman's Eight Golden Rules and Nielsen's Ten Usability Heuristics. It records concrete tests; implementation is not proof that a check has passed on the phone.

## Shneiderman's eight golden rules

| Rule | What it means for Daily Routine |
|---|---|
| Strive for consistency | Material 3, stable tab labels, same time formats and Done/Skip labels, repeated placement of related actions across themes. |
| Seek universal usability | At least 48dp primary interactive targets, readable contrast, explicit labels and icon descriptions, avoid color-only status, test Android font scaling and TalkBack. |
| Offer informative feedback | Log records appear immediately, snackbars confirm saved values, haptic confirmation, visible progress/remaining grace, clear permission state. |
| Design dialogs to yield closure | Dialogs have specific Save / Cancel or Delete / Cancel actions. Optional calories do not block logging. |
| Prevent errors | Validate required title or invalid calories/future activity time, debounce quick taps, confirm deletes, preserve original timestamps when editing notes. |
| Permit easy reversal of actions | Undo for quick logs and activity deletion; edit timestamps/types/details. Task-log correction remains a follow-up improvement. |
| Keep users in control | Manual theme choice, optional grace warnings, direct action controls, no forced calorie entry or shame-based reminder loop. |
| Reduce short-term memory load | Recent timestamps beside one-tap actions, visible daily states and reasons, chronological activity timeline, explicit date picker. |

## Nielsen's ten usability heuristics

| Heuristic | Acceptance criterion |
|---|---|
| Visibility of system status | Completed, late, skipped, due and overdue have text labels; saved activity time is immediately visible; permissions indicate enabled/disabled. |
| Match system and real world | Plain terms such as Wake, Brush, Breakfast, Dinner; dates and local time; calories in kcal. |
| User control and freedom | Undo, Cancel, edit, dismiss/review reason later; no permanent delete without confirmation. |
| Consistency and standards | Same app navigation, button/field conventions and theme behavior on each screen. |
| Error prevention | Duplicate-tap guard, nonnegative whole-number calorie validation, no future activity edits, confirmation for deletion. |
| Recognition rather than recall | Recognizable activity names, last logged time, menu labels and visible timeline. |
| Flexibility and efficiency of use | Common activities are one tap from Today; specific meal types are on Log; optional detail editing only if needed. |
| Aesthetic and minimalist design | Compact dashboard cards; no unrelated badges, decorative numbers, or excessive animation; explicit labels for important controls. |
| Help users recognize, diagnose, recover from errors | Permission setup card, precise invalid-input message, Undo after logging/deletion, error feedback if a write fails. |
| Help and documentation | Clear settings descriptions and README phone-test checklist; concise contextual text rather than long in-app tutorials. |

## Device-test acceptance checks for phase 3

- Log wake, brush and meal directly from Today, each with one tap; verify the timestamp and haptic/visual feedback.
- Double tap the same action rapidly; only one entry should be created. Log it again later; a new entry must be permitted.
- Undo the most recent quick log; verify the entry disappears and the recent-time label updates.
- Open Log and tap Breakfast or Snack. The entry should appear immediately without an obligatory calorie prompt.
- Add optional calories and a note; leave other meal entries blank. Only known calorie values count in the displayed recorded total. No calorie target is implied.
- Edit a log's type and past date/time; original capture time remains stored, minute/second timestamps stay unchanged when only details are edited.
- Delete a log only after confirming; test Undo to restore it.
- Navigate to yesterday and back; no accidental past-date quick logging.
- Switch theme, enlarge system text, and try TalkBack; check labels, tab order, status and action clarity.
- Reinstall/update with stable signing; prior task history, reasons, streak records and themes must remain.
- Do not merge a feature branch until CI passes and device feedback is captured.


## Device-test acceptance checks for phase 4

- Open Progress, swipe the heatmap sideways, switch between 13 weeks and one year, select several dates, and confirm the selection, status legend and actual records agree. Test both themes and TalkBack.
- Switch Tasks ↔ Prayers; task punctuality and prayer completion are independent. Check a pre-tracking date shows no data, not an invented failure.
- Tap a prayer, confirm the recorded time and 1/5 count; rapid double tap must not create a duplicate. Tap the checked prayer to edit; delete or undo through Log. Correct Dhuhr/Jumu’ah to a different Friday/non-Friday date and verify the automatic label. Check a duplicate date edit is rejected.
- Friday shows Fajr, Jumu’ah, Asr, Maghrib, Isha; other days show Dhuhr instead of Jumu’ah. No timezone or location-based prayer schedule is calculated.
- Keep calendar checking off; tasks and notifications still work. Enable it in Settings and allow read access. Ensure actual events are synced into the device calendar.
- Add a timed busy test event intersecting the task time or the next 30 minutes. Confirm Today shows the conflict and the reminder offers Postpone/Skip. An event ending at the planned time or starting at the exact grace deadline does not overlap. An all-day or free event should not block the task.
- Select Postpone; validate a suggested free time, reject a busy/past time, confirm the card and reminder update. After postponing, reboot/unlock and verify the new reminder fires; tomorrow returns to the usual time.
- Confirm a completion after postponement shows both times in Progress/History, with status based on the revised time. Skip and check the reason prompt; grant/revoke calendar permission and confirm normal reminders still work.
- Update over v0.3 using the same signing key; confirm old tasks, activities, notes, and settings remain. Full Android build and phone testing are required before treating the branch as a release.


## Device-test acceptance checks for combined phases 5–7

These checks extend the existing HCI rubric. They are not claims of successful phone testing.

### Installation and data integrity
- Upgrade over 0.4 using the same stable signing certificate. Check all existing tasks, timestamps, reasons, postponements, activity logs, prayer logs, streaks and theme.
- Check old tasks remain every-day routines after migration. Verify switching time zone does not change the stored local timestamp for new completion logs.
- Export CSV and JSON to Android Downloads. Open CSV in a spreadsheet; verify dates, reasons, multiline notes, commas/quotes, activity types, and planned/original/actual times. Upcoming tasks do not appear as missed.
- Make a JSON backup, create a clearly identifiable temporary test record, restore the backup after checking preview counts, verify the temporary record is gone and backup data matches. Export again before this destructive test if any data is important.
- Try malformed JSON, wrong format/version, duplicate prayer or task IDs, or unsupported file size; validation must reject before any data is replaced. Cancel Restore; no changes. Check alarm scheduling after a successful restore.

### Analytics
- Mark one task on time, one late, one skipped, leave one overdue and one upcoming. Verify resolved denominator, average delay (completed tasks only, early = zero), reasons, daily and per-task counts.
- Toggle 7 and 30 days; inspect selected date in Progress; check planned rest does not lower the rate; prior logs from a rest date still appear in history.
- Check prayer counts independently of tasks and Friday labels.

### Routines and corrections
- Create a weekday-only task, a weekend-only task, a daily task with different weekend time, and a one-time task. Check Today lists only today's occurrences. On a non-scheduled day confirm there is no alarm.
- Edit a future task and confirm the new time alerts. Edit one already due/logged; previous occurrence keeps its time and changes start tomorrow; older days do not gain new requirements.
- Choose 5/15/30-minute extra reminders and check each selected option, at-time reminder and optional grace warning; finish early and check remaining reminders stop. Android idle mode may delay close-together exact alarms.
- Schedule vacation for today and future dates; existing logs remain, streak pauses, no task alerts on those dates, prayer reminders unaffected. Remove future rest and verify normal schedule returns. Reboot/unlock while a weekday/one-time task is pending.
- Correct a completion time/status; verify recalculated analytics, editable reason, and captured occurrence date. Undo with confirmation; verify pending state and no duplicated record.

### Prayer timetable
- Logging-only remains default; existing five-prayer quick logger works without any settings.
- Enter manually selected city coordinates and method; compare today's preview and a travel destination with a trusted local mosque timetable. Try an invalid coordinate, switch Asr conventions or method, offsets, high-latitude rule, and on-device time zone. In extreme solar conditions, if unavailable, switch to a locally verified manual timetable rather than silently inventing times.
- Choose manual test times a few minutes ahead (keep the five times in order). Switch individual reminders, grant Notifications and Alarms & reminders, and check prayer channel. Tap Log prayer from the alert; verify one timestamp/entry. Repeat or tap quickly; no duplicate. Log in the app before the alert and confirm no duplicate reminder.
- Configure explicit Jumu’ah time; Friday shows Jumu’ah, not Dhuhr. Without a configured Friday congregation time, there is no invented Jumu’ah alert. Check weekends, midnight Isha attribution, boot/unlock and permission revocation.
- Switch Light/AMOLED themes, enlarge font size, and test TalkBack on tabs, date chips, category/priority controls, analytics and confirmation dialogs. Ensure disabling/restoring has clear feedback and preserves user control.

### Local versus CI validation
The project contains JVM tests for rule logic, schedule versioning, rest days, analytics/CSV escaping, prayer date handling, manual and real calculated prayer times, and backup round-trip/validation. Local isolated tests can run with extracted model data classes; actual Android compilation, Room-generated schema checks, real Adhan calculation and phone behavior must be verified through the signed CI build and device testing.

## Device test acceptance checks for combined phases 8–9

Install over v0.7 without uninstalling. Export a JSON backup first. Check existing routines, prayer and activity history are unchanged.

1. **Focus**: configure a one-minute session; start, background, pause, resume and let it finish. Verify one notification and one stored study session, including after reopening. Reboot mid-block, then verify correct remaining time or completed record. Try finish early and discard; only finish early saves actual worked time. Verify break completion creates no study log. Test with notification/exact-alarm permission denied, then granted.
2. **Habits**: create a daily count target, use +1, −1 and Set amount. Check completed state and tap its insights square. Create a weekday-only habit, change the target, verify prior dates retain old targets, then archive.
3. **Goals**: create daily/manual, weekly/focus and monthly/tasks goals. Verify automatic totals after real logs, correction and deletion. Verify manual date-specific quantity, period boundaries, and archived history.
4. **Journal**: write and save a dated reflection, reopen it, edit and delete a test entry. Cancel a destructive operation. Ensure clipboard/exports are not required; files are personal.
5. **Widgets**: long-press Pixel Launcher → Widgets → Daily Routine. Add Today and Focus; verify summaries, tap navigation, focus state changes, refresh from a reminder Done action, reboot and launcher theme changes.
6. **Motivation**: verify level progress, weekly challenges and personal records. Correct a task or habit and confirm XP is recalculated. Verify eligible recovery is offered once and never modifies a task or prayer streak. Turn motivation off and verify scores/challenges disappear. Enable an optional check-in close to current time, then verify one notification and no notifications on rest days.
7. **Accessibility and design**: test light/AMOLED and enlarged font, date-selection feedback, screen reader labels, back navigation, undo/corrections and confirmation for destructive actions. Verify existing calendar conflicts, reminders, prayer and logging still work. Save and restore test JSON only after checking the preview; verify CSV study/habit/goal rows and JSON journal content.

The original Shneiderman and Nielsen rubric applies: clear feedback, consistency, predictable control, undo/corrections, low memory burden, error prevention, recoverable errors, restrained visuals, and optional rather than compulsory motivation. Phone testing remains necessary for actual alarm and widget behavior.

## Device test acceptance checks for combined phases 10–11

- Install in place over 0.9 after exporting a JSON backup. Confirm all existing task, prayer, activity, focus and growth logs are retained. Do not uninstall.
- Today: verify routine tiles, task Done/Skip and original reminder actions, next task, Manage routines, Focus and Log; navigate every bottom tab. Check Paper, Midnight, AMOLED, Forest and Lavender; test enlarged font and disable companion animation.
- Progress: scroll vertically and drag horizontally across 13 weeks and 1 year, for both Task and Prayer; select old days, jump Today, rotate or change theme. Compare responsiveness with v0.9 on the same Pixel data, particularly rapid horizontal scrolling, date selection and returning to Progress. Check study and habit Insights calendars, older/newer weeks and details. On-device frame timing is not measured by local JVM benchmarks.
- Log: tap wake/brush/prayer, cancel the clock (no record), reopen and confirm a past time; check separate capture time and Undo. Switch to an older date. Verify Friday mapping, no duplicate prayer and future-time rejection. Test a NEW prayer reminder opens the picker; previous already visible notifications from 0.9 may still use their previous action.
- Meals: tap Breakfast, set date/time, write food and portions; save manually with blank, zero and valid nutrition fields; edit/delete and review coverage in summary. Verify cancel has no entry and unsaved changes prompt.
- Gemini optional: without a key or airplane mode, manual log works. Add your own restricted key, enable, estimate synthetic food text, confirm outbound preview, edit values and save. Check invalid key, wrong model, quota/no network and cancelling a request; no results silently save. Turn off/remove key, then manual log works. Gemini estimates are not measurements and may incur API charges.
- Export JSON/CSV with nutrition; verify 18-column CSV rows incl. study/habit/goal and no key; restore v3 and optionally test v2 against a disposable dataset. Existing activity notes preserved. Do not restore older backups over desired records without making a fresh backup.
- Accessibility: tappable heatmap date targets, talkback date/value descriptions, contrast across themes, functional control labels, confirmation for destructive edits, clear network/estimate errors and no hidden logging. Test on actual Pixel Launcher widgets and notifications.
