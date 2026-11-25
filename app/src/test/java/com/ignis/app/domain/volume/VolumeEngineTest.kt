package com.ignis.app.domain.volume

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeEngineTest {

    private val monday = LocalDate.of(2026, 11, 16) // a Monday
    private val engine = VolumeEngine()

    private val bench = ExerciseMuscles(
        "bench",
        contributions = listOf(
            MuscleContribution(Muscle.CHEST, 1.0),
            MuscleContribution(Muscle.TRICEPS, 0.5),
            MuscleContribution(Muscle.FRONT_DELTS, 0.5),
        ),
    )
    private val deadlift = ExerciseMuscles(
        "deadlift",
        contributions = listOf(
            MuscleContribution(Muscle.BACK, 1.0),
            MuscleContribution(Muscle.GLUTES, 0.75),
            MuscleContribution(Muscle.HAMSTRINGS, 0.75),
            MuscleContribution(Muscle.TRAPS, 0.5),
        ),
    )
    private val incline = ExerciseMuscles(
        "incline",
        contributions = listOf(MuscleContribution(Muscle.CHEST, 1.0)),
        regionEmphasis = mapOf(MuscleRegion.CHEST_UPPER to 0.6, MuscleRegion.CHEST_MID to 0.3, MuscleRegion.CHEST_LOWER to 0.1),
    )
    private val library = listOf(bench, deadlift, incline)

    private fun set(
        id: String = "bench",
        date: LocalDate = monday,
        type: SetType = SetType.WORKING,
        reps: Int = 8,
        load: Double = 80.0,
        rir: Int? = 2,
    ) = PerformedSet(id, date, type, reps, load, rir)

    private fun volume(sets: List<PerformedSet>, config: VolumeConfig = VolumeConfig()) =
        VolumeEngine(config).weeklyVolume(sets, library, monday)

    @Test
    fun threeWorkingBenchSets() {
        val result = volume(List(3) { set() })
        val chest = result.perMuscle.getValue(Muscle.CHEST)
        assertEquals(3.0, chest.direct, 1e-9)
        assertEquals(0.0, chest.indirect, 1e-9)
        assertEquals(1, chest.trainingDays)
        val triceps = result.perMuscle.getValue(Muscle.TRICEPS)
        assertEquals(0.0, triceps.direct, 1e-9)
        assertEquals(1.5, triceps.indirect, 1e-9)
        assertEquals(1.5, triceps.total, 1e-9)
        assertEquals(0, triceps.trainingDays) // indirect work is not a training day
        assertEquals(1.5, result.perMuscle.getValue(Muscle.FRONT_DELTS).indirect, 1e-9)
        assertTrue(result.rejected.isEmpty())
    }

    @Test
    fun everyMuscleIsInTheResult_withZerosWhenUntrained() {
        val result = volume(emptyList())
        assertEquals(Muscle.entries.size, result.perMuscle.size)
        assertEquals(MuscleVolume(0.0, 0.0, 0.0, 0), result.perMuscle.getValue(Muscle.CALVES))
    }

    @Test
    fun warmUpSetsAddNothing() {
        val result = volume(listOf(set(type = SetType.WARM_UP), set(type = SetType.WARM_UP)))
        assertEquals(0.0, result.perMuscle.getValue(Muscle.CHEST).direct, 1e-9)
        assertEquals(0, result.perMuscle.getValue(Muscle.CHEST).trainingDays)
        assertTrue(result.rejected.isEmpty()) // valid, just worth 0
    }

    @Test
    fun dropSetCountsHalf() {
        val chest = volume(listOf(set(type = SetType.DROP))).perMuscle.getValue(Muscle.CHEST)
        assertEquals(0.5, chest.direct, 1e-9)
        assertEquals(0.25, volume(listOf(set(type = SetType.DROP))).perMuscle.getValue(Muscle.TRICEPS).indirect, 1e-9)
    }

    @Test
    fun failureSetCountsFully() {
        assertEquals(1.0, volume(listOf(set(type = SetType.TO_FAILURE))).perMuscle.getValue(Muscle.CHEST).direct, 1e-9)
    }

    @Test
    fun setsOutsideTheWeekAreIgnored() {
        val result = volume(
            listOf(
                set(date = monday.minusDays(1)),  // previous Sunday
                set(date = monday.plusDays(7)),   // next Monday
                set(date = monday.plusDays(6)),   // Sunday of this week: counts
                set(date = monday),               // Monday: counts
            ),
        )
        assertEquals(2.0, result.perMuscle.getValue(Muscle.CHEST).direct, 1e-9)
    }

    @Test
    fun invalidSetsOutsideTheWeekAreNotReported() {
        val result = volume(listOf(set(date = monday.minusDays(3), reps = 0)))
        assertTrue(result.rejected.isEmpty())
    }

    @Test
    fun weekStartThatIsNotMonday_isMovedToItsMonday() {
        val result = VolumeEngine().weeklyVolume(listOf(set(date = monday)), library, monday.plusDays(3)) // Thursday
        assertEquals(1.0, result.perMuscle.getValue(Muscle.CHEST).direct, 1e-9)
    }

    @Test
    fun twoDifferentDays_areTwoTrainingDays_sameDayIsOne() {
        val twoDays = volume(listOf(set(date = monday), set(date = monday.plusDays(2))))
        assertEquals(2, twoDays.perMuscle.getValue(Muscle.CHEST).trainingDays)
        val oneDay = volume(listOf(set(date = monday), set(date = monday)))
        assertEquals(1, oneDay.perMuscle.getValue(Muscle.CHEST).trainingDays)
    }

    @Test
    fun invalidSets_areRejectedWithReasons_andNotCounted() {
        val zeroReps = set(reps = 0)
        val negativeReps = set(reps = -3)
        val negativeLoad = set(load = -5.0)
        val rirTooHigh = set(rir = 12)
        val rirNegative = set(rir = -1)
        val unknown = set(id = "mystery")
        val good = set()

        val result = volume(listOf(zeroReps, negativeReps, negativeLoad, rirTooHigh, rirNegative, unknown, good))

        assertEquals(1.0, result.perMuscle.getValue(Muscle.CHEST).direct, 1e-9) // only the good set
        assertEquals(
            listOf(
                RejectedSet(zeroReps, RejectionReason.NON_POSITIVE_REPS),
                RejectedSet(negativeReps, RejectionReason.NON_POSITIVE_REPS),
                RejectedSet(negativeLoad, RejectionReason.INVALID_LOAD),
                RejectedSet(rirTooHigh, RejectionReason.RIR_OUT_OF_RANGE),
                RejectedSet(rirNegative, RejectionReason.RIR_OUT_OF_RANGE),
                RejectedSet(unknown, RejectionReason.UNKNOWN_EXERCISE),
            ),
            result.rejected,
        )
    }

    @Test
    fun boundaryValues_areValid() {
        val result = volume(listOf(set(reps = 1, load = 0.0, rir = 0), set(rir = 10), set(rir = null)))
        assertTrue(result.rejected.isEmpty())
        assertEquals(3.0, result.perMuscle.getValue(Muscle.CHEST).direct, 1e-9)
    }

    @Test
    fun nanLoad_isRejected() {
        val bad = set(load = Double.NaN)
        assertEquals(RejectionReason.INVALID_LOAD, volume(listOf(bad)).rejected.single().reason)
    }

    @Test
    fun customConfig_changesResults() {
        val config = VolumeConfig(
            setTypeWeight = mapOf(SetType.WARM_UP to 0.25, SetType.WORKING to 1.0, SetType.DROP to 0.75, SetType.TO_FAILURE to 1.5),
            directThreshold = 0.5,
            maxRir = 5,
        )
        val result = volume(listOf(set(type = SetType.WARM_UP), set(type = SetType.DROP), set(type = SetType.TO_FAILURE)), config)
        // chest: (0.25 + 0.75 + 1.5) * 1.0 = 2.5 direct. triceps is now direct too (0.5 >= threshold): 2.5 * 0.5 = 1.25
        assertEquals(2.5, result.perMuscle.getValue(Muscle.CHEST).direct, 1e-9)
        assertEquals(1.25, result.perMuscle.getValue(Muscle.TRICEPS).direct, 1e-9)
        assertEquals(0.0, result.perMuscle.getValue(Muscle.TRICEPS).indirect, 1e-9)
        assertEquals(1, result.perMuscle.getValue(Muscle.TRICEPS).trainingDays)
        // maxRir = 5 now rejects rir 6
        assertEquals(RejectionReason.RIR_OUT_OF_RANGE, volume(listOf(set(rir = 6)), config).rejected.single().reason)
    }

    @Test
    fun setTypeMissingFromConfig_countsZero() {
        val config = VolumeConfig(setTypeWeight = mapOf(SetType.WORKING to 1.0))
        assertEquals(0.0, volume(listOf(set(type = SetType.DROP)), config).perMuscle.getValue(Muscle.CHEST).direct, 1e-9)
    }

    @Test
    fun deadliftContributesToFourMuscles() {
        val v = volume(List(3) { set(id = "deadlift") }).perMuscle
        assertEquals(3.0, v.getValue(Muscle.BACK).direct, 1e-9)
        assertEquals(2.25, v.getValue(Muscle.GLUTES).indirect, 1e-9)
        assertEquals(2.25, v.getValue(Muscle.HAMSTRINGS).indirect, 1e-9)
        assertEquals(1.5, v.getValue(Muscle.TRAPS).indirect, 1e-9)
        val touched = v.filterValues { it.total > 0.0 }.keys
        assertEquals(setOf(Muscle.BACK, Muscle.GLUTES, Muscle.HAMSTRINGS, Muscle.TRAPS), touched)
    }

    @Test
    fun mixedExercisesAddUpPerMuscle() {
        // back is direct from deadlift only; traps indirect. Bench adds nothing to back.
        val v = volume(listOf(set(id = "deadlift"), set(id = "bench"))).perMuscle
        assertEquals(1.0, v.getValue(Muscle.BACK).direct, 1e-9)
        assertEquals(1.0, v.getValue(Muscle.CHEST).direct, 1e-9)
    }

    @Test
    fun plannedTwelveChestVsCompletedTen_is83Percent() {
        val adherence = engine.plannedVsCompleted(
            planned = listOf(PlannedSets("bench", 12)),
            completed = List(10) { set() },
            exercises = library,
            weekStart = monday,
        )
        val chest = adherence.getValue(Muscle.CHEST)
        assertEquals(12.0, chest.plannedDirect, 1e-9)
        assertEquals(10.0, chest.completedDirect, 1e-9)
        assertEquals(83, chest.percent)
    }

    @Test
    fun plannedZero_hasNullPercent() {
        val adherence = engine.plannedVsCompleted(emptyList(), List(3) { set() }, library, monday)
        val chest = adherence.getValue(Muscle.CHEST)
        assertNull(chest.percent)
        assertEquals(3.0, chest.completedDirect, 1e-9)
    }

    @Test
    fun plannedOnlyCountsDirectWork_andIgnoresUnknownExercises() {
        val adherence = engine.plannedVsCompleted(
            planned = listOf(PlannedSets("bench", 4), PlannedSets("ghost", 5)),
            completed = emptyList(),
            exercises = library,
            weekStart = monday,
        )
        assertEquals(4.0, adherence.getValue(Muscle.CHEST).plannedDirect, 1e-9)
        assertEquals(0, adherence.getValue(Muscle.CHEST).percent)
        assertNull(adherence.getValue(Muscle.TRICEPS).percent) // indirect only: not planned as direct
    }

    @Test
    fun overAchievementCanExceed100Percent() {
        val adherence = engine.plannedVsCompleted(listOf(PlannedSets("bench", 2)), List(3) { set() }, library, monday)
        assertEquals(150, adherence.getValue(Muscle.CHEST).percent)
    }

    @Test
    fun roundingIsForDisplayOnly() {
        assertEquals(1.5, roundToTenth(1.4999), 1e-9)
        assertEquals(0.3, roundToTenth(0.25), 1e-9)
        // internal results keep full precision: 3 drop sets of 0.5 * 0.5 triceps = 0.75, not 0.8
        val triceps = volume(List(3) { set(type = SetType.DROP) }).perMuscle.getValue(Muscle.TRICEPS)
        assertEquals(0.75, triceps.indirect, 1e-12)
        assertEquals(0.8, roundToTenth(triceps.indirect), 1e-9)
    }

    @Test
    fun failedWorkingSet_withCompletedReps_stillCountsFully() {
        val failed = set(reps = 6).copy(failed = true, rir = 0, targetReps = 8)
        val chest = volume(listOf(failed)).perMuscle.getValue(Muscle.CHEST)
        assertEquals(1.0, chest.direct, 1e-9)
        assertEquals(1, chest.trainingDays)
    }

    @Test
    fun failedSetWithZeroReps_isRejected() {
        val none = set(reps = 0).copy(failed = true, rir = 0)
        assertEquals(RejectionReason.NON_POSITIVE_REPS, volume(listOf(none)).rejected.single().reason)
    }

    @Test
    fun inclinePress_splitsChestByRegionEmphasis() {
        val sets = List(3) { set(id = "incline") }
        val chest = volume(sets).perMuscle.getValue(Muscle.CHEST)
        assertEquals(3.0, chest.direct, 1e-9)
        val regions = engine.weeklyRegionVolume(sets, library, monday)
        assertEquals(1.8, regions.getValue(MuscleRegion.CHEST_UPPER), 1e-9)
        assertEquals(0.9, regions.getValue(MuscleRegion.CHEST_MID), 1e-9)
        assertEquals(0.3, regions.getValue(MuscleRegion.CHEST_LOWER), 1e-9)
    }

    @Test
    fun missingRegionRows_splitEqually() {
        val regions = engine.weeklyRegionVolume(List(3) { set() }, library, monday) // bench has no emphasis rows
        MuscleRegion.entries.filter { it.parent == Muscle.CHEST }.forEach {
            assertEquals(1.0, regions.getValue(it), 1e-9) // 3.0 / 3 regions
        }
        MuscleRegion.entries.filter { it.parent == Muscle.TRICEPS }.forEach {
            assertEquals(0.5, regions.getValue(it), 1e-9) // 1.5 / 3 regions
        }
        assertEquals(1.5, regions.getValue(MuscleRegion.FRONT_DELTS), 1e-9) // delts are regions of themselves
    }

    @Test
    fun regionsOfEachMuscleSumToItsTotal() {
        val sets = listOf(
            set(id = "incline"), set(id = "incline", type = SetType.DROP), set(id = "bench"),
            set(id = "deadlift"), set(id = "deadlift", date = monday.plusDays(2)),
        )
        val result = volume(sets)
        val regions = engine.weeklyRegionVolume(sets, library, monday)
        Muscle.entries.forEach { m ->
            val regionSum = regions.filterKeys { it.parent == m }.values.sum()
            assertEquals("muscle $m", result.perMuscle.getValue(m).total, regionSum, 1e-9)
        }
    }

    @Test
    fun regionVolume_ignoresRejectedSetsAndOtherWeeks() {
        val regions = engine.weeklyRegionVolume(
            listOf(set(id = "incline", reps = 0), set(id = "incline", date = monday.minusDays(1)), set(id = "incline")),
            library, monday,
        )
        assertEquals(0.6, regions.getValue(MuscleRegion.CHEST_UPPER), 1e-9)
    }

    @Test
    fun everyMuscleHasAtLeastOneRegion() {
        Muscle.entries.forEach { assertTrue("$it", it.regions.isNotEmpty()) }
        assertEquals(30, MuscleRegion.entries.size)
    }
}