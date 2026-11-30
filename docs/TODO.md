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


## Performance

- **Baseline Profile (release mission).** Add `androidx.baselineprofile` + a generator module that opens Today and
  scrolls Best For, so Compose code is AOT-compiled at install. Not done now: generating a profile needs Android 13+
  (API 33) or a rooted device, and the test phone (Samsung A12, Android 12) is neither. Generate it on an API 33+
  emulator or phone.
- **Best For scroll is still ~17–25% janky on the benchmark build** (Today is ~2.5%). The remaining cost is on the
  main thread when new rows are composed ("Slow UI thread" ~50 per 10 s scroll). Next steps: precompute row UI
  models in the ViewModel, lighter thumbnail composition (no AsyncImage per row), and measure with a Perfetto trace.
