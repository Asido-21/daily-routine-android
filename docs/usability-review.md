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
