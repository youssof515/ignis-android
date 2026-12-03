# TODO (later, not now)

## Programs (Mission 10)

- **Creating a program has no idempotency key.** `save_program` (Mission 11a, one transaction) is retried for a NEW
  program only when the request never left the phone, so a lost response can't create a duplicate, but then the
  coach sees an error for a program that was in fact saved. Fix: a `client_id` on `programs`, like `workout_sessions`.
- **Weekly targets are estimates.** `WeeklyTargets` (sets per muscle per week, scaled by goal) feeds both the program
  preview and the Fire Map. Later: per-athlete targets set by the coach.


## Security (from docs/DATABASE_REVIEW.md)

- **N1: invite codes can be brute-forced.** Codes are 6 hex characters (16.7M combinations) and `accept_invite()` has
  no attempt limit. Fix later: 8-character codes from an unambiguous alphabet (no 0/O, 1/I/L) plus a per-user attempt
  limit inside `accept_invite()`. Needs an app change too (`NormalizeInviteCodeUseCase`, the code field and its tests).

## Play Store

- **Enable R8 for release.** `isMinifyEnabled = true` and `isShrinkResources = true` in the release build type, with
  keep rules for kotlinx.serialization, Hilt and supabase-kt. Today release is not minified, so the text of debug-only
  log lines (`route target`, `profile loaded`, `MEDIA_MISSING`) is still inside the APK even though it never prints.

## Performance

- **Baseline Profile (release mission).** Add `androidx.baselineprofile` + a generator module that opens Today and
  scrolls Best For, so Compose code is AOT-compiled at install. Not done now: generating a profile needs Android 13+
  (API 33) or a rooted device, and the test phone (Samsung A12, Android 12) is neither. Generate it on an API 33+
  emulator or phone.
- **Best For scroll is still ~17–25% janky on the benchmark build** (Today is ~2.5%). The remaining cost is on the
  main thread when new rows are composed ("Slow UI thread" ~50 per 10 s scroll). Next steps: precompute row UI
  models in the ViewModel, lighter thumbnail composition (no AsyncImage per row), and measure with a Perfetto trace.

## Workouts (Mission 11)

- **Session detail order**: exercises in history / coach detail are ordered by exercise id, not by the order done in the workout
  (needs a `position` on `workout_sets` or the program day order).
- **Old sessions have no planned rest** (saved before 11c): their rest status shows no ✓/⚠/⏱, only the time.
- **Bottom bar hides on the rest screen only in the athlete shell**; the coach shell has no workout, so nothing to do there.
- **Weekly target estimates / program create idempotency** (from Mission 10) still open.
- **Silent-mode vibration** is guarded in code (`RINGER_MODE_SILENT` → no vibration) but not device-tested.
- **Settings toggle "Auto-start rest timer"** (default off). Since the Start rest button change the timer never starts by itself;
  the toggle would bring the old behaviour back for athletes who want it. Later, not now.
- **Workout list scroll is janky on the benchmark build** (Samsung A12, 3 exercises × 3 sets, 6 swipes up/down, 2 runs): 30–32 % janky
  frames, p50 19 ms, p90 53 ms, p99 ~120 ms. Every set row of every exercise is composed at once (steppers + 4 RPE chips + ✓ per
  row, ~9 rows). Next: make the set rows lighter (one shared stepper style, fewer nested Rows/semantics) or lazy-compose the
  exercise cards; measure again with a Perfetto trace.
- **Pending upload only retries at the next app start.** The airplane-mode test uploaded once (no duplicate) after the restart, but the
  upload does not run by itself when the network comes back while the app is open. Add a connectivity callback (or retry on resume).
