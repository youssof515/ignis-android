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

## Before Play Store → performance pass (one pass, on the final build)

Decision (Mission 11 review): the A12 is the device floor; 10-23 % janky at a 19 ms median is accepted for now. Profile everything once on the final release build (Perfetto + Baseline Profile), not screen by screen.

Context: on the Samsung A12 (low-end, 60 Hz) Best For went from 100 % janky / 44 ms to ~17–25 % janky at the phone's 20 ms floor on the benchmark build (PR #2, accepted). Today is ~2.5 %. The workout list is at 10–23 % (see Workouts below).

1. **Precompute Best For row data in the ViewModel.** The remaining cost is on the main thread when new rows are composed ("Slow UI thread" ~50 per 10 s scroll vs ~12 on Today). Build ready-made, immutable row UI models (name, flames, focus, top pick, thumbnail path, crop/levels) in `BestForViewModel` and pass them to `ExerciseRow`; then re-measure on the benchmark build (3 runs, `dumpsys gfxinfo`).
2. **Baseline Profile on an API 33+ emulator.** Add `androidx.baselineprofile` + a generator that opens Today and scrolls Best For, so Compose code is AOT-compiled at install. Generate it on an API 33+ emulator (works without root), not on the A12 (Android 12, not rooted).
3. **Re-measure Best For and the workout list on a mid-range phone.** Acceptance there: < 5 % janky on the benchmark build, 3 runs. Use a fresh Perfetto trace on the final release build.

## Workouts (Mission 11)

- **Session detail order**: exercises in history / coach detail are ordered by exercise id, not by the order done in the workout
  (needs a `position` on `workout_sets` or the program day order).
- **Old sessions have no planned rest** (saved before 11c): their rest status shows no ✓/⚠/⏱, only the time.
- **Bottom bar hides on the rest screen only in the athlete shell**; the coach shell has no workout, so nothing to do there.
- **Weekly target estimates / program create idempotency** (from Mission 10) still open.
- **Settings toggle "Auto-start rest timer"** (default off). Since the Start rest button change the timer never starts by itself;
  the toggle would bring the old behaviour back for athletes who want it. Later, not now.
- **Workout list scroll (accepted for now)**: thumbnails on an offscreen layer took the benchmark build from 85-95 % to 10-23 % janky (p50 19 ms, p90 22-28 ms). Dropped attempts: one lazy item per set row (33-38 %), plain clickable step buttons, no clip on chips, a layer per row. Part of the performance pass above (a 20 s Perfetto trace was recorded and deleted, so record a new one on the final build).
- **Manual checks still open**: silent-mode vibration (phone in silent: no vibration at rest 0) and the delete-after-24 h refusal on a real session older than a day.

## Progress (Mission 12)

- **Trend x axis is the n-th workout, not calendar days** (evenly spaced points).

## Before Play Store → manual checks (Mission 12 leftovers)

- Trend chart: tap a point → tooltip (date, top set, e1RM); only the chips, legend and list were checked on the phone.
- Empty states on a brand-new athlete (retest1): Progress with no workouts / no weights.
- Font scale 1.3 on Progress and the trend panel.
- New PR cards offline (Finish in airplane mode → compares against the cached records).
- violet1: records/trend and body-weight card (parity table ⏳ cells).
- Celebrate shows weights with one decimal (13.8 kg for 13.75 kg), while "Personal bests" shows 13.75: pick one format.

## Nutrition (Mission 13)

- **Offline search**: the food search and "usual foods" need a connection (they read the foods table); offline you can only Quick add. Tracked in [#27](https://github.com/youssof515/ignis/issues/27) (v1.0): recent/frequent foods from a local cache, searched locally when offline.
- **Rejected logs** (older than 7 days) stay in the list until you delete them; there is no bulk clear.
- `FoodLogUploader` logs a rejected change only by reason (older than 7 days / other), not the server message.
- **Weak connection**: the food search shows the old list with no spinner until the HTTP timeout (about 90 s). Tracked in #27: spinner, 8 s timeout, "Slow connection, showing your recent foods". (Add/edit/delete themselves no longer wait: 3 s, then WorkManager.)

## Before Play Store → manual checks (Mission 13 leftovers)

- Smooth scrolling of the Food tab on the A12 (benchmark build, gfxinfo, 3 runs): not measured yet. Rows are static, rings are drawn in the draw phase.
- Male coach (coach1) adherence + today's log view of ember1 (the code is the same as coach2's checked view); RLS probe run as ember1; coach Nutrition tab at font scale 1.3 (Quick add / Food checked on both genders).
- Coach Nutrition tab at font scale 1.3; empty states (no targets, nothing logged) as coach.
- Rejected log ("Couldn't sync — older than 7 days" + Delete) end to end on the phone (unit-tested only).
- Quick add with a name offline on the phone also shows in the coach's log (checked: appears once).

## Mission 14 phone checks (add to the Mission 14 list)

- ~~coach1 sees ember1's food log + 7-day adherence, read-only~~ done on 2026-12-22 (also coach2 → violet1).
- ~~RLS probe as ember1~~ done on 2026-12-20 (own food_logs only, set_nutrition_targets refused, scanner checks pass).

## AI food scanner (Mission 14)

- **Cancel after upload**: Cancel stops the app waiting, but once the photo has reached scan-food the scan counts (the function takes the scan before calling Gemini; only Gemini failures are refunded).
- **"Today" is UTC**: the 10-scan limit resets at midnight UTC (02:00 in Lebanon); "N scans left today" doesn't say so.
- **Camera**: the system camera app (TakePicture) instead of CameraX: no new dependency, no CAMERA permission. Photo → review checked on the A12 (also with "Don't keep activities" ON). **Real-food camera photo: to do by Youssof.**
- **The AI can see food that isn't there**: a camera photo with no food came back with 3 items (roasted chicken 450 g, lettuce, cherry tomatoes; two marked HIGH). Another empty photo correctly gave "No food found". The review step is the guard (nothing is logged unchecked); a stricter prompt or a minimum confidence could help later.
- **Matching misses some names**: "cherry tomatoes" found no food (plural / two words) while "Tomato" exists; "sun-dried tomato" matched plain "Tomato" with a HIGH/MEDIUM chip. The review handles both (pick a food / change it). Improve `FoodMatcher` (plurals, head noun) when there's real data.
- **Revoked sessions** are now caught when the app comes back (one GET /auth/v1/user after each Authenticated status). A deleted user (user_not_found) or a banned one is still only signed out at the next token refresh (up to an hour).
