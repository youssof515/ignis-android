# Volume Engine

Pure Kotlin (`domain/volume`), no Android and no Supabase. Everything here is an **estimate**:
muscle contributions and set weights are configurable inputs, not measured facts.

## Formula

For muscle `m` over one ISO week (Monday to Sunday):

```
V_m = sum over valid sets s in the week of  w(s, m) * q(s)
```

- `w(s, m)`: coefficient of the set's exercise for muscle `m` (1.0 = direct work, 0 < w < 1 = indirect).
- `q(s)`: weight of the set type, from `VolumeConfig.setTypeWeight`.
- Volume is reported as `direct`, `indirect` and `total = direct + indirect`, never as one merged number only.
- `trainingDays` = number of distinct dates with direct volume > 0 for that muscle.

## Defaults (`VolumeConfig`)

| Setting | Default | Meaning |
| --- | --- | --- |
| `setTypeWeight[WARM_UP]` | 0.0 | warm-ups do not count |
| `setTypeWeight[WORKING]` | 1.0 | a normal set |
| `setTypeWeight[DROP]` | 0.5 | a drop set counts half |
| `setTypeWeight[FAILURE]` | 1.0 | a set to failure counts fully |
| `directThreshold` | 1.0 | coefficient >= this is *direct* |
| `maxRir` | 10 | accepted reps-in-reserve range is 0..maxRir |

A set type that is missing from the map counts as 0.0.

## Assumptions

1. **Coefficients are estimates.** They vary with technique, range of motion and anatomy.
2. **A set is a set.** Reps, load and RIR do not change the volume; they are only validated.
3. **The week is the ISO week** that contains `weekStart`. A date that is not a Monday is moved back to its Monday.
4. **Sets outside the week are ignored**, whether valid or not.
5. **Invalid sets are rejected, never silently counted.** Inside the week, a set is rejected when:
   - its exercise is unknown (`UNKNOWN_EXERCISE`),
   - `reps <= 0` (`NON_POSITIVE_REPS`),
   - `loadKg < 0`, NaN or infinite (`INVALID_LOAD`),
   - `rir` is present and outside `0..maxRir` (`RIR_OUT_OF_RANGE`).
   The first failing rule is the reason. Rejected sets are returned in `VolumeResult.rejected`.
6. **Every muscle is in the result**, with zeros when nothing was trained.
7. A contribution with coefficient <= 0 is ignored. If an exercise lists the same muscle twice, both add up.
8. **Rounding is for display only.** `roundToTenth` rounds half up to 0.1; all internal maths keeps full precision.

## Planned vs completed

`plannedVsCompleted` compares, per muscle, **direct** volume only:

- planned direct = sum of `sets * coefficient * workingSetWeight` over planned exercises with a direct contribution to the muscle;
- completed direct = the weekly direct volume of the completed sets (same validation as above);
- `percent = round(completed / planned * 100)` (half up), or `null` when nothing direct was planned.

Planned exercises that are not in the exercise list are ignored. Percentages can exceed 100.

## Worked example

Bench press (chest 1.0, triceps 0.5, front delts 0.5), 3 working sets:
chest direct 3.0, triceps indirect 1.5, front delts indirect 1.5, chest training days 1.