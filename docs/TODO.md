# TODO (later, not now)

## Programs (Mission 10)

- **`save()` is not one transaction.** `SupabaseProgramRepository.save()` writes the program row, deletes the old
  days, then inserts the new days and exercises as separate requests. If the connection drops in between, the program
  can be left with missing days until it is saved again. Fix: move the whole save into one `SECURITY DEFINER` RPC
  (for example `save_program(p_program jsonb)`) that does all writes in a single transaction and checks ownership.

- **The volume preview does not use `VolumeEngine`.** `ProgramVolumePreviewUseCase` adds `sets x region coefficient`
  per region (the Mission 10 formula) and compares it with a flat 10 sets per muscle per week. `VolumeEngine`
  splits a muscle's volume over its regions by normalised emphasis and only counts DIRECT contributions toward
  targets, so the preview and the athlete's Fire Map can disagree. Fix: build `PlannedSets` from the program and use
  `VolumeEngine.plannedVsCompleted` / `weeklyRegionVolume`, with real per-muscle targets.


## Security (from docs/DATABASE_REVIEW.md)

- **N1: invite codes can be brute-forced.** Codes are 6 hex characters (16.7M combinations) and `accept_invite()` has
  no attempt limit. Fix later: 8-character codes from an unambiguous alphabet (no 0/O, 1/I/L) plus a per-user attempt
  limit inside `accept_invite()`. Needs an app change too (`NormalizeInviteCodeUseCase`, the code field and its tests).

## Play Store

- **Enable R8 for release.** `isMinifyEnabled = true` and `isShrinkResources = true` in the release build type, with
  keep rules for kotlinx.serialization, Hilt and supabase-kt. Today release is not minified, so the text of debug-only
  log lines (`route target`, `profile loaded`, `MEDIA_MISSING`) is still inside the APK even though it never prints.
