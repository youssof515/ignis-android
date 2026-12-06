# AGENTS.md — Rules for the coding assistant (IGNIS)

You are the coding assistant for IGNIS, a native Android app. You receive missions written by the tech lead and carry them out in this repo. Follow these rules in every task. If a mission conflicts with these rules, stop and ask.

## 1. How to work
- Read the mission fully before changing anything. Read the existing code you will touch before writing new code, and follow its patterns.
- Do only what the mission asks. Anything extra goes in your report as a suggestion, not in the code.
- If something is unclear, or the code and the mission disagree, STOP and ask. Never guess on: the database, security, auth, deleting data, money, or user data.
- Keep the report honest: what you did, what you didn't, what you changed from the mission and why.

## 2. Stack and architecture
- Kotlin, Jetpack Compose, Material 3, MVVM, Hilt, Coroutines + Flow, Navigation Compose, DataStore, Coil, supabase-kt.
- Package `com.ignis.app`:
  - `core/common`, `core/designsystem` (components, firemap): shared code and the design system
  - `ui/theme`, `ui/body`: theme palettes and body drawing
  - `domain/model`, `domain/repository` (interfaces), `domain/usecase`, plus domain engines (`volume`, `progression`, `training`)
  - `data/remote` (Supabase), `data/local` (DataStore), `data/exercise`, `data/sample`
  - `di/` (Hilt modules), `navigation/`
  - `feature/<name>/`: `XxxScreen.kt` (UI only), `XxxViewModel.kt` (logic), `XxxUiState.kt` (state)
- Screens never call Supabase directly: Screen → ViewModel → UseCase/Repository interface → Impl.
- Every screen handles loading, empty, error and content states.
- Colors come from the palettes (Ember / Violet / Blend); no hard-coded colors in screens.

## 3. Git (non-negotiable)
- Never commit straight to `main`. Create `feature/<mission>` or `fix/<name>` from an up-to-date `main`.
- Small commits with clear messages, e.g. `11: workout logger domain`, `fix: friendly error on program load`.
- Before every commit run `git status` and make sure none of these are staged: `local.properties`, `*.jks`, `*.keystore`, `.env`, `*.apk`, `*.aab`, `replay_pid*.log`, `/build`, large screenshots (keep screenshots as small JPEGs).
- Push the branch and open a Pull Request with: what changed, the PASS/FAIL list, and screenshots. Don't merge it yourself unless told.
- Branch protection on `main` is NOT enforced by GitHub (private repo, free plan), so the rules are manual: the owner merges only PRs whose "Android CI" check is green, and the agent never pushes to `main` directly.
- Never force-push to `main`, rewrite shared history, or delete branches you didn't create.

## 4. Security
- Never put the Supabase service_role key or any secret in the app or the repo. The app uses the anon key from `local.properties` only.
- Never move, rename, delete or overwrite `local.properties` (or any secrets file) to test something. To test the placeholder fallback, override with environment variables (`SUPABASE_URL=… SUPABASE_ANON_KEY=… ./gradlew …`) or a Gradle property, or let CI do it.
- Never ask for, store or print passwords, tokens or keys. Logins happen in the browser or on the phone by the owner.
- SQL: write it to `docs/sql/<name>.sql`, idempotent (`if not exists`, `drop policy if exists`, `create or replace`). DON'T run it. Stop and tell the owner; they review and run it.
- Every new table has RLS enabled and explicit policies. Multi-table writes go through one SECURITY DEFINER RPC with `set search_path = public`, executable by `authenticated` only.
- The coach never writes athlete data. An athlete never reads another athlete's data.
- Debug tools (probes, galleries, diagnostic logs) exist only in debug builds (`src/debug` or `BuildConfig.DEBUG`). Users never see raw errors, codes, table names or stack traces.

## 5. Quality
- `./gradlew assembleDebug testDebugUnitTest` must pass before you say "done".
- Logic gets unit tests: use cases, validation, engines, ViewModels (with fake repositories).
- Network calls go through NetworkRetry; map errors to friendly messages (no connection / not allowed / try again).
- Gender parity: anything built for male users exists for female users and vice versa. Update `docs/parity.md`.
- Known debt goes in `docs/TODO.md`.

## 6. Device checks
- Run the mission's PASS/FAIL checks on the real phone and the real database.
- If the phone is locked or disconnected, stop and ask the owner. Never try to bypass the lock.
- Use the test accounts named in the mission. Create accounts only through the app's sign-up screen, and only when the mission says so.

## 7. Report format (end of every mission)
```
MISSION <n> — <Accepted-ready | Blocked>
Branch / PR: <link>
PASS/FAIL:
- [x] ...
- [ ] ... (why)
Changed from the mission: ...
Needs the owner: (SQL to run, phone to unlock, decision)
TODO added: ...
Screenshots: docs/screens/<mission>/...
```

## Source files and encoding
Source files are UTF-8 with LF line endings (`.editorconfig`). Never write or rewrite source files through PowerShell
redirection or `Set-Content`/`Out-File` (Windows PowerShell 5.1 re-encodes UTF-8 as ANSI and turns "·" into "Â·"). Use the Edit/Write tools.
