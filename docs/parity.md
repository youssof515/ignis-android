# Gender parity

Rule: every screen and feature exists for both genders. Only the palette (EMBER red for male, VIOLET for female), the body drawing file
and the exercise pictures change. Nothing is built for one gender only.

Checked on a Samsung A12 on 2026-11-25 with four accounts:

| | Male | Female |
|---|---|---|
| Athlete | `ember1@example.com` (prefix `ma_`) | `athlete1@example.com` (prefix `fa_`) |
| Coach | `coach1@example.com` (prefix `mc_`) | `coach2@example.com` (prefix `fc_`) |

Screenshots are in `docs/screens/` (`sheet_*.jpg` are side-by-side sheets). ✅ = checked on the phone, – = the role has no such screen.

| Screen / feature | Male athlete | Female athlete | Male coach | Female coach |
|---|---|---|---|---|
| Sign up (role + gender sent lowercase) | ✅ | (older account) | (older account) | ✅ |
| Sign in, route by server role (case-insensitive, no default) | ✅ | ✅ | ✅ 3× fresh | ✅ 3× fresh |
| Athlete onboarding (4 steps) | ✅ | – (done earlier) | – | – |
| Home (Today / Dashboard) | ✅ `ma_home` | ✅ `fa_home` | ✅ `mc_home` | ✅ `fc_home` |
| Fire Map (front/back, tap muscle opens Best For) | ✅ `ma_firemap` | ✅ `fa_firemap` | – | – |
| Best For list (END picture, else body drawing) | ✅ `ma_bestfor_*` | ✅ `fa_bestfor_*` | ✅ `mc_bestfor_chest` | ✅ `fc_bestfor_chest` |
| Exercise picker (Training tab) | – | – | ✅ `mc_picker` | ✅ `fc_picker`, `fc_picker_hip` |
| Exercise card with pictures (START → END, tap loop) | ✅ `ma_card_*` | ✅ `fa_card_curl`, `fa_card_lateral` | ✅ `mc_card_bench` | ✅ `fc_card_curl` |
| Exercise card without a picture for this body (body only) | n/a (all male slugs have pictures) | ✅ `fa_card_bench`, `fa_card_hipthrust` | n/a | ✅ `fc_card_bench`, `fc_card_hipthrust` |
| Muscles panel (front + back, only worked muscles lit) | ✅ | ✅ | ✅ | ✅ |
| Technique tiles + SEE BEST FOR button | ✅ | ✅ | ✅ | ✅ `fc_card_curl_bottom` |
| RepDB credit line (only on RepDB pictures) | ✅ | not shown (IGNIS art) ✅ | ✅ | not shown (IGNIS art) ✅ |
| Profile | ✅ `ma_profile` | ✅ `fa_profile` | – | – |
| Settings → About → Credits | ✅ `ma_settings`, `ma_credits` | ✅ `fa_settings`, `fa_credits` | ✅ `mc_settings`, `mc_credits` | ✅ `fc_settings`, `fc_credits` |
| Theme follows account gender | ✅ red | ✅ violet | ✅ red | ✅ violet |
| Exercise visuals | ✅ RepDB recolor | ✅ IGNIS sleek (20 slugs START→END, SleekFemaleBody fallback) | ✅ RepDB recolor | ✅ IGNIS sleek |

Profile and Settings are the same composables for both genders; only the palette differs (`sheet_parity_settings.jpg`).

## Rules enforced in code and tests

- A female body never gets a male picture: `ExerciseMediaRepository.mediaFor(slug, FEMALE)` returns the female set or `null` (`MediaRepoTest`).
- No female manifest entry points to the `male/` folder, and every manifest path exists (`ManifestTest`).
- A slug without female media shows the female body drawing (and the animated body for curls/raises, if one ever lacks a picture).
- The role string is parsed case-insensitively; an unknown role is never athlete (`UserRoleTest`); a failed profile load shows a retry screen (`RootViewModelTest`).
- The theme cache is keyed by user id and cleared on sign-out (`ThemeViewModelTest`).
- The coach picker has no athlete selected, so it uses the coach's own gender. Coach screens about one athlete use that athlete's gender.

## Open points

- `athlete1@example.com` shows "Sex: Male" in Profile. New onboarding fills it from the account gender (ember1 shows Male), so this is old test data
  saved before the gender existed. Fix the row in SQL or edit it in the app.

## Programs (Mission 10)

Checked on 2026-11-27 with coach1 (Ember, male) and coach2 (Violet, female); same screens, only the palette and the
coach's own body in the volume preview differ. Screenshots in `docs/screens/9h/` (`sheet_c1_*`, `sheet_c2_*`, `sheet_today`, `sheet_probes`).

| Screen / feature | Male coach (coach1) | Female coach (coach2) |
|---|---|---|
| Programs list (goal pill, days/week, weeks, Assigned to N, Active/Archived) | ✅ | ✅ |
| Editor (name, goal, weeks, days, exercises, reorder, edit sheet) | ✅ | ✅ |
| Volume preview (coach's own body and palette) | ✅ red, male body | ✅ violet, female body |
| Duplicate / Archive / Restore | ✅ | (same code path) |
| Assign sheet (+ "This replaces …") | ✅ | ✅ |
| Athlete detail: active program + End program | ✅ | (same screen) |

| Athlete Today "My program" | Male athlete | Female athlete |
|---|---|---|
| No coach: no card, no error | ✅ ember1 | ✅ violet1 (before linking) |
| Coach, no program: "Your coach hasn't assigned a program yet." | (same code) | ✅ violet1 |
| Coach + program: name, coach, week X of Y, today's exercises | (same code) | ✅ athlete1, violet1 |

## Workouts (Mission 11)

Same screens for every athlete and coach; only the palette, the thumbnails (gender-correct media / body) and the
body on Celebrate and the Fire Map change.

| Screen / feature | Male athlete (ember1) | Female athlete (violet1) | Male coach | Female coach |
|---|---|---|---|---|
| Today: Start workout / Rest day + Train anyway | ✅ | ✅ | – | – |
| Workout screen (timer, steppers, RPE, failed, ✓, rest bar) | ✅ | ✅ | – | – |
| Resume / Discard after closing the app | ✅ | ✅ | – | – |
| Finish sheet → Celebrate (real muscles) | ✅ | ✅ | – | – |
| Offline finish → "Saved on phone · will upload" | ✅ | ✅ | – | – |
| Workouts history + detail (delete within 24 h) | ✅ | ✅ (detail; delete on ember1) | – | – |
| Actual rest per set + status (✓ ok / ⚠ short / ⏱ long) in finish sheet and session detail (11c) | ✅ | ✅ | ✅ | ✅ |
| Fire Map from this week's real sets | ✅ | ✅ | – | – |
| Athlete detail: Recent workouts + read-only detail | – | – | ✅ | ✅ |

## Progress (Mission 12)

Same screen for every athlete; only the palette changes. Charts use the palette accent, so they follow Ember / Violet.

| Screen / feature | Male athlete (ember1) | Female athlete (violet1) |
|---|---|---|
| Fire Map → "My progress" button | ✅ | ✅ |
| Weekly volume (8 weeks, this week highlighted) | ✅ | ✅ |
| Personal records (+ NEW badge) and per-exercise trend | ✅ | ⏳ |
| Body-weight chart (90 days) | ✅ | ⏳ |
| Empty state (no workouts / no weights) | ⏳ | ⏳ |
