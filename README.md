# IGNIS

**A native Android coaching app: coaches build programs and set nutrition targets; athletes log workouts and meals (offline too), see their week on a Fire Map, and scan a plate with AI.**

[![Android CI](https://github.com/youssof515/ignis-android/actions/workflows/android-ci.yml/badge.svg)](https://github.com/youssof515/ignis-android/actions/workflows/android-ci.yml)

> 🎬 **Demo video:** coming soon.
<!-- TODO: link a 60–90 s screen recording here (unlisted YouTube link or an MP4 attached to a GitHub release). -->

## Screenshots

Taken on a Samsung Galaxy A12. The theme follows the athlete's profile (Ember red or Violet).

<table>
  <tr>
    <td align="center"><img src="docs/screens/showcase/food_tab.jpg" width="200" alt="Food tab with the kcal ring and macro bars"><br><sub>Food tab</sub></td>
    <td align="center"><img src="docs/screens/showcase/scanner_review.jpg" width="200" alt="AI food scanner review screen"><br><sub>AI food scanner: review</sub></td>
    <td align="center"><img src="docs/screens/showcase/progress.jpg" width="200" alt="Progress: weekly volume and trends"><br><sub>Progress</sub></td>
    <td align="center"><img src="docs/screens/showcase/records.jpg" width="200" alt="Personal records"><br><sub>Personal records</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screens/showcase/fire_map.jpg" width="200" alt="Fire Map: weekly volume per muscle on a body"><br><sub>Fire Map</sub></td>
    <td align="center"><img src="docs/screens/showcase/rest_timer.jpg" width="200" alt="Workout rest timer"><br><sub>Workout: rest timer</sub></td>
    <td align="center"><img src="docs/screens/showcase/coach_nutrition.jpg" width="200" alt="Coach view of an athlete's nutrition adherence"><br><sub>Coach: athlete nutrition</sub></td>
    <td align="center"><img src="docs/screens/showcase/coach_targets.jpg" width="200" alt="Coach setting nutrition targets"><br><sub>Coach: nutrition targets</sub></td>
  </tr>
</table>

## Features

**Athlete**
- **Today:** the day's program and one tap to start the workout.
- **Workout logger:** sets and weights, the next weight suggested by a progression engine, a breathing rest timer. The workout in progress survives the app being killed; a workout finished offline uploads later.
- **Fire Map:** weekly sets per muscle shown as flames on a male or female body ([volume engine](docs/VOLUME_ENGINE.md)).
- **Exercise library:** exercises ranked per muscle, exercise cards, swaps for the day.
- **Progress:** weekly volume, personal records, trends, streak and consistency grid, body weight, and a card for every new record.
- **Nutrition:** targets from the coach, a food log per meal, food search (USDA + Lebanese foods), a kcal ring and macro bars. Logs made offline upload later.
- **AI food scanner:** meal photo → foods with grams → a review screen that flags what to check → log. Consent first, 10 scans a day, photos never stored.

**Coach**
- **Dashboard** of linked athletes.
- **Invites:** athletes join with an invite code; either side can end the link.
- **Program editor:** days, exercises, sets and reps, with a preview of the program's weekly Fire Map; assign it to athletes.
- **Athlete detail:** the athlete's program, recent workouts and session details, progress (read-only), nutrition targets and 7-day adherence.

## Tech stack

| Area | Tools |
|---|---|
| Language and UI | Kotlin, Jetpack Compose (Material 3), Navigation Compose |
| Architecture | MVVM + clean layers (the domain layer is pure Kotlin), Hilt |
| Async and storage | Coroutines / Flow, DataStore, WorkManager (offline sync) |
| Backend | Supabase: Postgres + row-level security, Auth, PostgREST and RPCs (supabase-kt) |
| Server code | Supabase Edge Functions (Deno, TypeScript) |
| AI | Google Gemini, called only from the Edge Function |
| Images | Coil |
| Quality | JUnit (~480 unit tests), Deno tests, GitHub Actions CI |

## Architecture

```mermaid
flowchart TB
    subgraph app["Android app"]
        direction TB
        ui["UI: Compose screens<br/>Route → stateless Screen"]
        vm["ViewModels<br/>one StateFlow of UiState each"]
        domain["domain: pure Kotlin<br/>use cases · engines · repository interfaces"]
        data["data: Supabase repositories ·<br/>DataStore (drafts, offline queues) · WorkManager<br/>(bound to the interfaces by Hilt)"]
        ui --> vm --> domain
        data -. implements .-> domain
    end
    subgraph supabase["Supabase"]
        auth["Auth"]
        db[("Postgres<br/>RLS + SECURITY DEFINER RPCs")]
        fn["Edge Function scan-food<br/>(Deno, TypeScript)"]
    end
    gemini["Google Gemini"]
    data -- "sign-in, session" --> auth
    data -- "reads + RPC writes<br/>(user JWT)" --> db
    data -- "meal photo<br/>(resized, EXIF stripped)" --> fn
    fn -- "consent, daily quota,<br/>refund on failure" --> db
    fn -- "API key from<br/>function secrets" --> gemini
```

The layer rules are in [ARCHITECTURE.md](ARCHITECTURE.md).

## Engineering highlights

- **Database security: RLS + SECURITY DEFINER RPCs.** Row-level security is on for every table: athletes see their own data, coaches see only linked athletes, and no policy lets a coach write athlete rows. Writes that span several tables go through RPCs that check the caller with `auth.uid()`. From Mission 11 on, every RPC pins `search_path = ''` and schema-qualifies every name. See [`finish_workout`](docs/sql/mission_11b_workouts.sql), [nutrition](docs/sql/mission_13a_nutrition.sql), [scanner](docs/sql/mission_14_scan.sql), and the [database review](docs/DATABASE_REVIEW.md) of every policy, grant and function.
- **Offline-first workouts, idempotent sync.**
  - The workout in progress is saved on the phone ([`DataStoreWorkoutDraftStore`](app/src/main/java/com/ignis/app/data/local/DataStoreWorkoutDraftStore.kt)).
  - A workout finished offline is queued, and WorkManager retries it ([`PendingUploadWorker`](app/src/main/java/com/ignis/app/data/work/PendingUploadWorker.kt) → `PendingUploader` in [`WorkoutUseCases.kt`](app/src/main/java/com/ignis/app/domain/usecase/WorkoutUseCases.kt): Uploaded / RetryLater / Rejected).
  - Each session carries a `client_id` made on the phone and unique in Postgres, so a retry returns the session already saved instead of a duplicate ([SQL](docs/sql/mission_11b_workouts.sql)).
  - Food logs follow the same pattern ([`LogBook`](app/src/main/java/com/ignis/app/domain/nutrition/LogBook.kt), [`FoodLogUploadWorker`](app/src/main/java/com/ignis/app/data/work/FoodLogUploadWorker.kt)).
- **The AI key never ships in the app.**
  - The app resizes the photo, strips EXIF/GPS ([`ScanPhoto.kt`](app/src/main/java/com/ignis/app/domain/scan/ScanPhoto.kt)) and sends it with the user's JWT to an [Edge Function](supabase/functions/scan-food/index.ts).
  - The function checks the role and the consent version, then takes one scan from a daily quota (`consume_scan`, service role only).
  - It calls Gemini with a key that exists only in the function's secrets, and gives the scan back (`refund_scan`) if Gemini fails.
  - Responses are parsed defensively ([`lib.ts`](supabase/functions/scan-food/lib.ts), with [Deno tests](supabase/functions/scan-food/lib_test.ts)). Photos are not stored ([data disclosure](docs/privacy/data_disclosure.md)).
- **Compose performance, measured on a low-end phone.**
  - **How it's measured:** on a Samsung Galaxy A12 (60 Hz), using a `benchmark` build type (release code, profileable; [build.gradle.kts](app/build.gradle.kts)), `dumpsys gfxinfo` and 3 runs per change.
  - **Results:** the exercise list went from 100 % janky frames (44 ms) to about 17–25 % at the phone's 20 ms floor, and the workout list from 85–95 % to 10–23 %.
  - **Techniques:**
    - glows ([`OuterGlow`](app/src/main/java/com/ignis/app/core/designsystem/components/OuterGlow.kt)) and flame meters ([`FlameMeter`](app/src/main/java/com/ignis/app/core/designsystem/firemap/FlameMeter.kt)) drawn once into cached bitmaps;
    - the background decoded once at screen size ([`ScreenBackground`](app/src/main/java/com/ignis/app/ui/theme/ScreenBackground.kt));
    - thumbnails decoded at row size;
    - animations read only in the draw phase ([`NutritionAnimation`](app/src/main/java/com/ignis/app/feature/athlete/nutrition/NutritionAnimation.kt)).
  - **Numbers and next steps:** [docs/TODO.md](docs/TODO.md).
- **Tests and CI.** About 480 JUnit tests cover the domain engines (volume, progression, nutrition targets), ViewModels, parsers and repositories, using fakes. The Edge Function's parser has Deno tests. [GitHub Actions](.github/workflows/android-ci.yml) builds the app and runs the unit tests on every pull request.

## Exercise media not included (third-party licence)

The exercise pictures are not in this repository or its history. The male set comes from RepDB, whose licence allows use inside the app but not redistribution; the female set was left out with it. Without them, every exercise falls back to the app's own body drawing with the target muscles highlighted, so the app builds and runs as is.

## Run it with your own Supabase

**1. Database.** Create a Supabase project.

The base schema from the first missions was created in the Supabase dashboard and is not in `docs/sql` yet: profiles, athlete profiles, body measurements, coach–athlete links, invites, the exercise library, and their RPCs. Its tables, policies, grants and functions are listed in [docs/DATABASE_REVIEW.md](docs/DATABASE_REVIEW.md) and [docs/sql/review_results.json](docs/sql/review_results.json).

On top of it, run these files in the SQL editor, in this order:

1. [`mission_10_programs.sql`](docs/sql/mission_10_programs.sql)
2. [`review_fixes.sql`](docs/sql/review_fixes.sql)
3. [`mission_11a_save_program.sql`](docs/sql/mission_11a_save_program.sql)
4. [`mission_11b_workouts.sql`](docs/sql/mission_11b_workouts.sql)
5. [`mission_11c_rest.sql`](docs/sql/mission_11c_rest.sql)
6. [`mission_12_progress.sql`](docs/sql/mission_12_progress.sql)
7. [`mission_13a_nutrition.sql`](docs/sql/mission_13a_nutrition.sql)
8. [`mission_13b_foods_seed.sql`](docs/sql/mission_13b_foods_seed.sql)
9. [`mission_14_scan.sql`](docs/sql/mission_14_scan.sql)

(`review_queries.sql` holds read-only checks, not setup.)

**2. AI scanner (optional).** Deploy the `scan-food` Edge Function and set its secrets (`GEMINI_API_KEY`, `GEMINI_MODEL`) as described in [its README](supabase/functions/scan-food/README.md). The key never goes into the app.

**3. App.** You need Android Studio with JDK 17 and Android SDK 35, plus a phone or emulator on Android 8.0 or later. Put your project's URL and anon key in `local.properties` (git-ignored) or in environment variables:

```properties
SUPABASE_URL=https://<your-project>.supabase.co
SUPABASE_ANON_KEY=<your anon key>
```

Without them the app still builds and the unit tests still run with placeholder values; it just can't reach a backend.

```bash
./gradlew assembleDebug testDebugUnitTest   # build + unit tests
./gradlew installDebug                      # install on a connected phone
```

## Repository guide

- [ARCHITECTURE.md](ARCHITECTURE.md): layer rules.
- [AGENTS.md](AGENTS.md) and [CLAUDE.md](CLAUDE.md): the working rules and the code map for the AI coding agents used on this project. Every change lands through a pull request with CI.
- [docs/](docs): the [roadmap](docs/ROADMAP.md), the [database review](docs/DATABASE_REVIEW.md), the [volume engine](docs/VOLUME_ENGINE.md), [male/female parity checks](docs/parity.md), [known debt](docs/TODO.md), and the SQL in [docs/sql](docs/sql).

## Status

Working toward v1.0 on Google Play; closed testing is next. The plan is in [docs/ROADMAP.md](docs/ROADMAP.md).

## About

Built by **Youssof Shhayta** · [LinkedIn](https://www.linkedin.com/in/your-profile)
<!-- TODO: replace the LinkedIn link with the real profile URL. -->

## Licence

All rights reserved. The source is public for viewing and evaluation only; see [LICENSE](LICENSE). Third-party notices: [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
