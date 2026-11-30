package com.ignis.app.domain.volume

import com.ignis.app.domain.model.ProgramGoal

/**
 * Weekly direct-set targets per muscle: what "on fire" means for the Fire Map and the program preview.
 * These are ESTIMATES (common hypertrophy guidance is ~10–20 hard sets per muscle per week), tunable here.
 * Big muscles get more, small and frequently-assisting muscles less; the goal scales the whole table.
 */
object WeeklyTargets {
    private val hypertrophy: Map<Muscle, Double> = mapOf(
        Muscle.CHEST to 12.0,
        Muscle.BACK to 12.0,
        Muscle.QUADRICEPS to 12.0,
        Muscle.HAMSTRINGS to 10.0,
        Muscle.GLUTES to 10.0,
        Muscle.FRONT_DELTS to 6.0,
        Muscle.SIDE_DELTS to 10.0,
        Muscle.REAR_DELTS to 8.0,
        Muscle.BICEPS to 10.0,
        Muscle.TRICEPS to 10.0,
        Muscle.CALVES to 8.0,
        Muscle.ABS to 8.0,
        Muscle.FOREARMS to 6.0,
        Muscle.TRAPS to 6.0,
    )

    private fun scale(goal: ProgramGoal): Double = when (goal) {
        ProgramGoal.HYPERTROPHY -> 1.0
        ProgramGoal.STRENGTH -> 0.7
        ProgramGoal.FAT_LOSS -> 0.8
        ProgramGoal.GENERAL -> 0.6
    }

    /** Sets per muscle per week for [goal]. Every [Muscle] has a value. */
    fun forGoal(goal: ProgramGoal): Map<Muscle, Double> =
        Muscle.entries.associateWith { (hypertrophy[it] ?: 6.0) * scale(goal) }
}

/**
 * The ONE formula from sets to Fire Map levels, used by the program preview and the athlete's Fire Map:
 * [VolumeEngine.weeklyRegionVolume] (direct + indirect, split over regions by emphasis), then
 * [FireLevel.ofRegion] against each muscle's weekly target.
 */
class WeeklyFireLevels(private val engine: VolumeEngine = VolumeEngine()) {

    data class Result(val regionVolume: Map<MuscleRegion, Double>, val regionLevels: Map<MuscleRegion, FireLevel>) {
        /** For FireBody: region -> level 0..4, lit regions only. */
        val bodyLevels: Map<MuscleRegion, Int> get() = regionLevels.filterValues { it.level > 0 }.mapValues { it.value.level }
    }

    operator fun invoke(
        sets: List<PerformedSet>,
        exercises: List<ExerciseMuscles>,
        weekStart: java.time.LocalDate,
        targets: Map<Muscle, Double>,
    ): Result {
        val volume = engine.weeklyRegionVolume(sets, exercises, weekStart)
        val levels = MuscleRegion.entries.associateWith { region ->
            FireLevel.ofRegion(region, volume[region] ?: 0.0, targets[region.parent])
        }
        return Result(volume, levels)
    }
}
