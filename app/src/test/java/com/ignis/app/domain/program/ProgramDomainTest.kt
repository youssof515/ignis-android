package com.ignis.app.domain.program

import com.ignis.app.FakeProgramRepository.Companion.exercise
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.model.ProgramExercise
import com.ignis.app.domain.usecase.DuplicateProgramUseCase
import com.ignis.app.domain.usecase.ProgramField
import com.ignis.app.domain.usecase.ProgramSchedule
import com.ignis.app.domain.usecase.ProgramToday
import com.ignis.app.domain.usecase.ProgramVolumePreviewUseCase
import com.ignis.app.domain.usecase.ValidateProgramUseCase
import com.ignis.app.domain.volume.FireLevel
import com.ignis.app.domain.model.ProgramGoal
import com.ignis.app.domain.volume.MuscleRegion
import com.ignis.app.domain.volume.PerformedSet
import com.ignis.app.domain.volume.SetType
import com.ignis.app.domain.volume.WeeklyFireLevels
import com.ignis.app.domain.volume.WeeklyTargets
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramDomainTest {

    private val bench = exercise(
        "barbell_bench_press",
        regions = mapOf("chest_mid" to 4, "chest_upper" to 3, "chest_lower" to 3, "front_delts" to 3, "triceps_long" to 2),
    )
    private val curl = exercise("dumbbell_curl", ExerciseGroup.BICEPS, mapOf("biceps_short" to 3, "biceps_long" to 3, "brachialis" to 2, "forearm_flexors" to 2))

    private fun valid() = Program(name = "Push", days = listOf(ProgramDay(dayIndex = 1, exercises = listOf(ProgramExercise(exercise = bench)))))
    private val validate = ValidateProgramUseCase()
    private fun fields(p: Program) = validate(p).map { it.field }

    // ------------------------------------------------ validation: every rule

    @Test
    fun validProgram_hasNoErrors() = assertEquals(emptyList<ProgramField>(), fields(valid()))

    @Test
    fun name_isRequired_andMax60() {
        assertEquals(listOf(ProgramField.NAME), fields(valid().copy(name = "   ")))
        assertEquals(listOf(ProgramField.NAME), fields(valid().copy(name = "x".repeat(61))))
        assertEquals(emptyList<ProgramField>(), fields(valid().copy(name = "x".repeat(60))))
    }

    @Test
    fun weeks_1to16() {
        assertEquals(listOf(ProgramField.WEEKS), fields(valid().copy(weeks = 0)))
        assertEquals(listOf(ProgramField.WEEKS), fields(valid().copy(weeks = 17)))
        assertEquals(emptyList<ProgramField>(), fields(valid().copy(weeks = 16)))
    }

    @Test
    fun days_1to7() {
        assertEquals(listOf(ProgramField.DAYS), fields(valid().copy(days = emptyList())))
        val eight = (1..8).map { ProgramDay(dayIndex = it, exercises = listOf(ProgramExercise(exercise = bench))) }
        assertEquals(listOf(ProgramField.DAYS), fields(valid().copy(days = eight)))
    }

    @Test
    fun everyDay_needsAnExercise() {
        val errors = validate(valid().copy(days = valid().days + ProgramDay(dayIndex = 2)))
        assertEquals(listOf(ProgramField.DAY_EXERCISES), errors.map { it.field })
        assertEquals(2, errors.single().dayIndex)
    }

    private fun withExercise(e: ProgramExercise) = valid().copy(days = listOf(ProgramDay(dayIndex = 1, exercises = listOf(e))))

    @Test
    fun sets_reps_rest_rpe_inRange() {
        assertEquals(listOf(ProgramField.SETS), fields(withExercise(ProgramExercise(exercise = bench, sets = 0))))
        assertEquals(listOf(ProgramField.SETS), fields(withExercise(ProgramExercise(exercise = bench, sets = 11))))
        assertEquals(listOf(ProgramField.REPS), fields(withExercise(ProgramExercise(exercise = bench, repsMin = 0))))
        assertEquals(listOf(ProgramField.REPS), fields(withExercise(ProgramExercise(exercise = bench, repsMax = 51))))
        assertEquals(listOf(ProgramField.REST), fields(withExercise(ProgramExercise(exercise = bench, restSeconds = 10))))
        assertEquals(listOf(ProgramField.REST), fields(withExercise(ProgramExercise(exercise = bench, restSeconds = 601))))
        assertEquals(listOf(ProgramField.RPE), fields(withExercise(ProgramExercise(exercise = bench, targetRpe = 4.5))))
        assertEquals(listOf(ProgramField.RPE), fields(withExercise(ProgramExercise(exercise = bench, targetRpe = 10.5))))
        assertEquals(emptyList<ProgramField>(), fields(withExercise(ProgramExercise(exercise = bench, targetRpe = null))))
    }

    @Test
    fun repsMin_notAboveRepsMax() {
        val errors = validate(withExercise(ProgramExercise(exercise = bench, repsMin = 12, repsMax = 8)))
        assertEquals(listOf(ProgramField.REPS), errors.map { it.field })
        assertEquals(0, errors.single().position)
    }

    @Test
    fun copyName_fitsIn60() {
        assertEquals("PPL (copy)", DuplicateProgramUseCase.copyName("PPL"))
        assertEquals(60, DuplicateProgramUseCase.copyName("x".repeat(60)).length)
    }

    @Test
    fun summary_text() {
        assertEquals("3 × 8–12 · 90 s · RPE 8", ProgramExercise(exercise = bench, targetRpe = 8.0).summary)
        assertEquals("5 × 5 · 180 s", ProgramExercise(exercise = bench, sets = 5, repsMin = 5, repsMax = 5, restSeconds = 180).summary)
    }

    // ------------------------------------------------ volume preview

    @Test
    fun volumePreview_knownProgram_usesVolumeEngine() {
        // bench: 4 sets on day 1 + 2 sets on day 2; curl: 3 sets. Hypertrophy targets (chest 12, front delts 6,
        // triceps 10, biceps 10 sets/week), split over each muscle's regions.
        val program = Program(
            name = "Test",
            days = listOf(
                ProgramDay(dayIndex = 1, exercises = listOf(ProgramExercise(exercise = bench, sets = 4), ProgramExercise(exercise = curl, sets = 3))),
                ProgramDay(dayIndex = 2, exercises = listOf(ProgramExercise(exercise = bench, sets = 2))),
            ),
        )
        val preview = ProgramVolumePreviewUseCase()(program)
        // chest 6 sets x 1.0, chest_mid emphasis 1.0 / (1.0 + 0.75 + 0.75) = 0.4 -> 2.4 vs 12/3 = 4 -> 60% -> warming
        assertEquals(2.4, preview.regionVolume.getValue(MuscleRegion.CHEST_MID), 1e-9)
        assertEquals(FireLevel.WARMING, preview.regionLevels.getValue(MuscleRegion.CHEST_MID))
        // front delts: 6 x 0.75 = 4.5 vs 6 -> 75% -> burning
        assertEquals(FireLevel.BURNING, preview.regionLevels.getValue(MuscleRegion.FRONT_DELTS))
        // triceps 6 x 0.5 = 3, all on the long head (only emphasis row) vs 10/3 -> 90% -> burning
        assertEquals(FireLevel.BURNING, preview.regionLevels.getValue(MuscleRegion.TRICEPS_LONG))
        // biceps 3 x 0.75 = 2.25, short head 0.75 / 2.0 -> 0.84 vs 10/3 -> 25% -> embers
        assertEquals(FireLevel.EMBERS, preview.regionLevels.getValue(MuscleRegion.BICEPS_SHORT))
        assertEquals(FireLevel.ASH, preview.regionLevels.getValue(MuscleRegion.LATS))
        assertTrue(MuscleRegion.LATS !in preview.bodyLevels)
    }

    @Test
    fun sameSets_giveSameLevels_inPreviewAndFireMap() {
        val program = Program(
            name = "PPL",
            goal = ProgramGoal.STRENGTH,
            days = listOf(
                ProgramDay(dayIndex = 1, exercises = listOf(ProgramExercise(exercise = bench, sets = 5), ProgramExercise(exercise = curl, sets = 3))),
                ProgramDay(dayIndex = 2, exercises = listOf(ProgramExercise(exercise = bench, sets = 3))),
            ),
        )
        // The athlete does exactly the planned sets this week, on two different days, with real loads and reps.
        val monday = LocalDate.of(2026, 11, 30)
        val done = program.days.flatMapIndexed { i, day ->
            day.exercises.flatMap { pe ->
                List(pe.sets) { PerformedSet(pe.exercise.id, monday.plusDays(i * 2L), SetType.WORKING, reps = 8, loadKg = 60.0, rir = 2) }
            }
        }
        val exercises = listOf(bench, curl).map { it.toExerciseMuscles() }

        val fireMap = WeeklyFireLevels()(done, exercises, monday, WeeklyTargets.forGoal(program.goal))
        val preview = ProgramVolumePreviewUseCase()(program)

        assertEquals(fireMap.regionLevels, preview.regionLevels)
        MuscleRegion.entries.forEach { r ->
            assertEquals("$r", fireMap.regionVolume.getValue(r), preview.regionVolume.getValue(r), 1e-9)
        }
    }

    // ------------------------------------------------ today mapping

    private val threeDays = Program(
        name = "PPL",
        weeks = 2,
        days = listOf(ProgramDay(dayIndex = 1, title = "Push"), ProgramDay(dayIndex = 2, title = "Pull"), ProgramDay(dayIndex = 3, title = "Legs")),
    )
    private val start = LocalDate.of(2026, 11, 23) // a Monday

    private fun title(d: LocalDate) = (ProgramSchedule.today(threeDays, start, d) as? ProgramToday.Training)?.day?.title

    @Test
    fun threeDays_spreadOverTheWeek() {
        assertEquals(listOf(0, 2, 5), ProgramSchedule.trainingSlots(3))
        assertEquals("Push", title(start))
        assertTrue(ProgramSchedule.today(threeDays, start, start.plusDays(1)) is ProgramToday.Rest)
        assertEquals("Pull", title(start.plusDays(2)))
        assertEquals("Legs", title(start.plusDays(5)))
        assertTrue(ProgramSchedule.today(threeDays, start, start.plusDays(6)) is ProgramToday.Rest)
        assertEquals("Push", title(start.plusDays(7))) // week 2 starts again with day 1
        assertEquals(2, (ProgramSchedule.today(threeDays, start, start.plusDays(7)) as ProgramToday.Training).week)
    }

    @Test
    fun beforeStart_andAfterTheLastWeek() {
        assertEquals(ProgramToday.NotStarted, ProgramSchedule.today(threeDays, start, start.minusDays(1)))
        assertEquals(ProgramToday.Finished, ProgramSchedule.today(threeDays, start, start.plusDays(14)))
    }

    @Test
    fun sevenDays_haveNoRest_andOneDayIsWeekly() {
        assertEquals((0..6).toList(), ProgramSchedule.trainingSlots(7))
        assertEquals(listOf(0), ProgramSchedule.trainingSlots(1))
    }
}
