# IGNIS — Database review (2026-11-30)

Source: `docs/sql/review_results.json` (read-only dump of the live Supabase schema). Fixes: `docs/sql/review_fixes.sql`.

**Verdict:** the base is solid. RLS is on for all 12 tables, every SECURITY DEFINER function sets `search_path`, one coach per athlete is enforced, and there are no views or athletes with two coaches. One HIGH issue needs fixing now: a user can change their own role.

## Schema

| Table | Purpose | Key links |
| --- | --- | --- |
| profiles | One row per user: role (coach/athlete), gender, full_name | id → auth.users |
| athlete_profiles | Onboarding data: birth date, sex, height, experience, activity, goal | athlete_id → profiles |
| body_measurements | Weight / waist log, one per day | athlete_id → profiles |
| coach_athletes | Coach ↔ athlete link (unique per athlete) | coach_id, athlete_id → profiles |
| invites | Coach invite codes (6 chars, 7 days) | coach_id, used_by → profiles |
| exercises | Library (slug not null) + coach custom exercises (created_by) | created_by → profiles |
| exercise_muscles | Muscle contribution per exercise (VolumeEngine) | exercise_id → exercises |
| exercise_regions | Region level 1–4 per exercise (Fire Map, cards) | exercise_id → exercises |
| programs | Coach training programs | coach_id → auth.users |
| program_days | Days 1–7 of a program | program_id → programs |
| program_exercises | Exercises of a day: sets, reps, rest, RPE | day_id → program_days, exercise_id → exercises |
| program_assignments | Program → athlete, one active per athlete | program_id, coach_id, athlete_id |

## Who can do what (after the fixes)

| Table | Athlete (own) | Coach | Linked coach on athlete data | Not signed in |
| --- | --- | --- | --- | --- |
| profiles | read own; update full_name only | read own; update full_name only | read linked profiles | nothing |
| athlete_profiles | read, insert, update own | — | read | nothing |
| body_measurements | read, write own | — | read | nothing |
| coach_athletes | read own links; join via accept_invite(); leave via remove_link() | read own links; remove_link() | — | nothing |
| invites | — (accept via RPC) | read own; create via create_invite() | — | nothing |
| exercises | read library + own coach's custom | read library + own; CRUD own custom | — | nothing |
| programs / days / exercises | read only the actively assigned program | full CRUD on own (role must be coach) | — | nothing |
| program_assignments | read own | read own; write only via assign_program() / end_assignment() | — | nothing |

The coach never writes athlete data: confirmed. No table has an UPDATE, INSERT or DELETE policy that lets a coach touch athlete rows.

## Findings

| # | Severity | Problem | Fix |
| --- | --- | --- | --- |
| F1 | HIGH | `profiles` UPDATE policy allows any column, so a user can set their own `role` (athlete → coach) and then create programs and invites. They could also change `gender` after it was set. | Column grant: users update `full_name` only. Gender stays set-once via `set_my_gender()`. The app only reads profiles, so nothing in the app changes. |
| F2 | MEDIUM | `remove_link()` deletes the link but leaves the program assignment active, so an unlinked athlete still sees the old coach's program. | `remove_link()` also ends the pair's active assignments. |
| F3 | MEDIUM | `anon` has every privilege on every table (including TRUNCATE) and can execute every function. RLS blocks rows today; this removes the margin for error. | Revoke all table privileges and EXECUTE from anon; revoke TRUNCATE/TRIGGER/REFERENCES from authenticated; explicit EXECUTE grants to authenticated; default privileges for future objects. |
| F4 | LOW | `athlete_profiles.sex` duplicates `profiles.gender` and drifted (athlete1 showed Male). | Trigger copies sex from profiles.gender on insert/update; existing rows synced. |
| F5 | LOW | No index on `invites.coach_id` and `exercises.created_by` (used by policies). | Two indexes. |
| N1 | LOW (later) | Invite codes are 6 hex chars (16.7M combinations) with no attempt limit, so they can be brute-forced. | Later: 8-char codes from an unambiguous alphabet + a per-user attempt limit in `accept_invite()`. Needs an app change (NormalizeInviteCode). |
| N2 | INFO | Anyone can sign up as a coach (role comes from sign-up metadata). Fine for now. | When coach subscriptions arrive, gate coach features on an active subscription, server-side. |
| N3 | INFO | FKs point to `auth.users` in program tables and to `profiles` elsewhere. Works; just inconsistent. | No action. |

## After running the fixes — quick checks
1. Athlete: edit profile name works; nothing else changes.
2. A direct PATCH of `profiles.role` from the app (RLS probe) is refused.
3. Unlink an athlete who has a program → their Today shows no program card.
4. All existing flows (sign-up, invite, onboarding, programs, assign) still work.
