# CLAUDE.md — IGNIS (read this first, then open ONLY the files the task needs)

Rules for how to work: see `AGENTS.md` (branches + PRs, no SQL runs, debug-only tools, report format).
Architecture rules: see `ARCHITECTURE.md`. Database: see `docs/DATABASE_REVIEW.md`.

## Don't re-explore the project
This file is the map. Do NOT scan the whole repo at the start of a task.
- Read only the files named in the mission, plus their direct imports if needed.
- Use `grep`/Glob with a precise name before opening files. Never read `build/`, `.gradle/`, `docs/screens/`, `*.log`, `app/src/main/assets/exercise_media/**` (binary images).
- If something here is out of date, fix this file in the same PR.

## Commands (Windows, PowerShell)
- Build + unit tests: `.\gradlew.bat assembleDebug testDebugUnitTest`
- One test class: `.\gradlew.bat testDebugUnitTest --tests "com.ignis.app.<package>.<ClassName>"`
- Release check: `.\gradlew.bat assembleRelease`
- Performance measuring: `.\gradlew.bat assembleBenchmark` → install `app/build/outputs/apk/benchmark/app-benchmark.apk` (release code, not debuggable, profileable, debug-signed), then `adb shell dumpsys gfxinfo com.ignis.app reset` → scroll 10 s → `adb shell dumpsys gfxinfo com.ignis.app`, 3 runs. Never judge performance on a debug build.
- Install on phone: `.\gradlew.bat installDebug` (phone via adb; if locked/missing, stop and ask)
- If Gradle says a file is locked: `.\gradlew.bat --stop`, delete `app/build/tmp/kotlin-classes`, rebuild.

## Stack
Kotlin · Jetpack Compose (Material 3) · MVVM · Hilt · Coroutines/Flow · Navigation Compose · DataStore · Coil · supabase-kt 3.0.2 (Auth, Postgrest, RPC). Keys in `local.properties` → BuildConfig (anon key only).

## Map: `app/src/main/java/com/ignis/app/`
- `IgnisApplication.kt` (Hilt), `MainActivity.kt`
- `navigation/` — `IgnisNavHost.kt` (all routes), `Routes.kt`, `RootViewModel.kt` + `RootUiState.kt` (role → Coach/Athlete/Welcome), `ProfileErrorScreen.kt`, `TabNavigation.kt`
- `di/` — `SupabaseModule`, `WorkModule`, `RepositoryModule` (interface → impl bindings), `DataStoreModule`, `TimeModule`, `TrainingDataModule`
- `core/common/` — `Format`, `Initials`, `Log` (debugLog), `PerfSwitches` (debug only: `adb shell setprop debug.ignis.perf "nothumb,noflames"` hides parts of Best For while measuring)
- `core/designsystem/` — `Type.kt`; `components/` (GlowButton, GlassCard, ListCard (GlassCard look for long lists, no clip), IgnisBottomBar, IgnisTextField, RoleCard, GenderCards, StepIndicator, OuterGlow (cached bitmap)…); `firemap/` (BodyMap, BodyMapData, FireBody, FireColors, FireLegend, FlameMeter (one cached bitmap per meter), PathBounds)
- `ui/theme/` — `Palettes.kt` (Ember red / Violet / Blend: ALL colors live here), `IgnisTheme`, `ThemeViewModel` (theme from gender, cached per user id), `PaletteAccessors`, `ScreenBackground` (smoke background decoded once at screen size)
- `ui/body/` — `BodyThumbnail`, `Crop`, `ExerciseMotion`, `MotionGeometry`, `SleekFemaleBody`
- `domain/model/` — UserRole, Gender, UserProfile, AuthState, AuthError, AthleteProfile(+Draft), ProfileEnums, WeightEntry, CoachDashboard, LinkedPerson, LinkError, Exercise, Equipment, Program models
- `domain/repository/` — interfaces: Auth, AthleteProfile, Coaching, Dashboard, Role, ThemeCache, Program
- `domain/usecase/` — one class per action (SignIn/Up/Out, invites, profile, weight, NetworkRetry, Program use cases…)
- `domain/volume/` — `VolumeEngine` (weekly volume per muscle/region), `WeeklyTargets` + `WeeklyFireLevels` (THE sets → Fire Map formula, used by the program preview and the Fire Map), `FireLevel`, `Muscle`, `MuscleRegion`, `VolumeModels`, `RegionTipUseCase` (see `docs/VOLUME_ENGINE.md`)
- `domain/progression/` — `ProgressionEngine` (next weight after done/failed sets), `Formulas`, models
- `domain/progress/` — `ProgressModels` (ExercisePr, ExerciseSessionPoint, WeekVolume, `ProgressMath` (streak, consistency grid), `DetectNewRecords`, `RecordsCache` → `data/local/DataStoreRecordsCache`, `RecordsTracker` in ProgressUseCases; ProgressViewModel is read-only when `athleteId` is in the saved state = coach "Progress" tab; charts are precomputed in `ChartData.kt`); repository `ProgressRepository` → `data/remote/SupabaseProgressRepository` (read-only RPCs `exercise_prs`, `exercise_progress`, `weekly_volume`)
- `domain/nutrition/` — `NutritionModels` (Food, FoodLog, DaySummary…), `NutritionMath` (TargetCalculator = THE targets formula, AdherenceMath, FoodHistory, FoodMatcher (reused by the Mission 14 scanner)), `LogBook` (phone copy + upload queue); repos `NutritionRepository` → `data/remote/SupabaseNutritionRepository`, `FoodLogStore` → `data/local/DataStoreFoodLogStore`; `FoodLogUploader` (in `domain/usecase/NutritionUseCases.kt`, with `LogFoodUseCase` taking a LIST of items for the scanner) + `data/work/FoodLogUploadWorker`; SQL `docs/sql/mission_13*.sql`, seed script `tools/gen_foods_seed.ps1`, notes `docs/nutrition/`. UI: athlete `feature/athlete/nutrition/` (Food tab + AddFood + Scan button per meal; kcal ring + macro bars animation = `NutritionMotion` (pure timings / targets) + `NutritionAnimation` (Animatables read in the draw phase, rememberSaveable)), coach `feature/coach/nutrition/` (tab inside athlete detail)
- `domain/scan/` — Mission 14 AI food scanner: `ScanModels` (ScanError, ReviewItem, `ScanReviewRules` = THE "Check this" rule, `ScanTotals`), `ScanResponseParser` (defensive), `ScanPhoto` (`ScanPhotoMath` resize, `JpegMetadata.strip` = EXIF/GPS removal); use cases in `domain/usecase/ScanUseCases.kt` (ScanFood = compress → scan-food → MatchFood); repo `ScanRepository` + `NetworkMonitor` → `data/remote/SupabaseScanRepository` (POST to the Edge Function + consent RPCs), `data/scan/` (AndroidPhotoCompressor, ScanCameraFiles (FileProvider cache/scan/, deleted after use; leftovers older than 1 h deleted at app start in `IgnisApplication`; the pending camera uri lives in ScanViewModel's SavedStateHandle), AndroidNetworkMonitor). UI `feature/athlete/nutrition/scan/` (ScanRoute: consent → photo → review → log), Settings toggle `feature/settings/ScanSettingsViewModel`. Privacy: `docs/privacy/data_disclosure.md`
- `domain/training/` — `TrainingDataSource` interface, `TrainingSummaries` (Fire Map week + Celebrate from sessions), `JustFinishedWorkout`
- `data/remote/` — `SupabaseAuthRepository` (auth state: keeps the screen on Initializing / refresh failure for a signed-in user; asks the auth server after each Authenticated status, so a session revoked on the server signs the phone out), `SupabaseAthleteProfileRepository`, `SupabaseCoachingRepository`, `SupabaseDashboardRepository`, `SupabaseProgramRepository`, `SupabaseWorkoutRepository` (+ `RoleGuardedWorkoutRepository`), `SupabaseTrainingDataSource`
- `data/local/` — `DataStoreRoleRepository`, `DataStoreThemeCache`, `DataStoreWorkoutDraftStore` (in-progress workout JSON)
- `data/work/` — `PendingUploadWorker` (thin WorkManager wrapper) + `WorkManagerPendingUploadScheduler`; the logic is `domain/usecase/PendingUploader` (session → role → finish_workout → Uploaded/RetryLater/Rejected)
- `data/exercise/` — `ExerciseRepository`, `ExerciseDto`, `ExerciseSources`, `ExerciseMediaRepository` (reads `assets/exercise_media/manifest.json`)
- `data/sample/` — `EmptyTrainingDataSource` (main); `SampleTrainingDataSource` is in `src/debug` only. Per-build fallback: `di/TrainingFallbackModule` in `src/debug` and `src/release` (benchmark uses release)
- `feature/` — each screen = `XxxScreen` + `XxxViewModel` + `XxxUiState`
  - `welcome/`, `auth/` (signin, signup, gender, AuthMessages)
  - `athlete/` — `AthleteShell` (tabs), `onboarding/`, `today/` (+ My program card, Start workout), `progress/` (FireMap, ProgressScreen + ProgressViewModel + ProgressCharts: weekly volume, PRs, trend, body weight), `workout/` (WorkoutScreen + WorkoutViewModel, WorkoutHistory (history, session detail, coach Recent workouts), WorkoutComplete), `profile/`
  - `coach/` — `CoachShell` (tabs), `home/` (dashboard), `athletes/` (list + invites), `athletedetail/`, `training/` (programs list, editor, assign sheet)
  - `exercises/` — BestFor, ExerciseCard, ExerciseMovePanel, ExercisePicker (also pick mode), ExerciseRow, ViewModels
  - `profile/` (shared form), `settings/` (About → Credits), `credits/`, `link/`
- Debug-only screens (RLS probe, sleek gallery) live in `app/src/debug/`.
- Edge Functions (Deno, outside the app): `supabase/functions/scan-food/` (Mission 14 AI food scanner; Gemini key only in function secrets; `lib.ts` = pure parsing, `README.md` = secrets + deploy)

## Tests: `app/src/test/java/com/ignis/app/`
Fakes at the root: `FakeAuthRepository`, `FakeAthleteProfileRepository`, `FakeCoachingRepository`, `FakeDashboardRepository`, `FakeProgramRepository`. Tests mirror the main packages.

## Assets
`app/src/main/assets/` — `body/` (body_paths male/female JSON), `exercise_media/{male,female}/<slug>_start|end.webp` + `manifest.json`, `THIRD_PARTY_NOTICES.md`.

## Database (Supabase, project opqrtfikvgghsaaxaxfe)
Tables: profiles, athlete_profiles, body_measurements, coach_athletes, invites, exercises, exercise_muscles, exercise_regions, programs, program_days, program_exercises, program_assignments. RPCs: exercise_prs, exercise_progress, weekly_volume, accept_invite, create_invite, remove_link, coach_dashboard, set_my_gender, assign_program, end_assignment, save_program, finish_workout, delete_workout. Workout tables: workout_sessions, workout_sets (writes only via RPCs). Nutrition (Mission 13): foods, nutrition_targets, food_logs; RPCs set_nutrition_targets, search_foods. Scanner (Mission 14, `docs/sql/mission_14_scan.sql`): ai_consents, scan_usage; RPCs accept_scan_consent, revoke_scan_consent, my_scans_left, consume_scan + refund_scan (service role only). SQL files in `docs/sql/` — write them, never run them.

## Docs
`docs/missions/` (mission specs, e.g. `mission_14.md`), `docs/privacy/` (data disclosure for Play Data safety + privacy policy), `docs/ROADMAP.md` (plan, one row per GitHub issue), `docs/parity.md` (male/female parity), `docs/TODO.md` (known debt), `docs/VOLUME_ENGINE.md`, `docs/DATABASE_REVIEW.md`, `docs/MASTER_PROMPT_claude_project.md`.

## Status
Done: missions 1–11 (+ 10-fix), DB review fixes. Done: Mission 12 (Progress). Mission 13 (Nutrition): see map below, PR #26. Mission 14 (AI food scanner): branch `feature/mission-14`, closes #15. CI: `.github/workflows/android-ci.yml` (build + unit tests on PRs; Supabase keys fall back to placeholders). Plan: `docs/ROADMAP.md`.
