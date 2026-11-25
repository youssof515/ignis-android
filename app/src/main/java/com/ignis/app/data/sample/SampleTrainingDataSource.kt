package com.ignis.app.data.sample

import com.ignis.app.domain.training.MuscleGain
import com.ignis.app.domain.training.MuscleWeek
import com.ignis.app.domain.training.TrainingDataSource
import com.ignis.app.domain.training.TrainingWeek
import com.ignis.app.domain.training.WorkoutSummary
import com.ignis.app.domain.volume.Muscle
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.MuscleRegion
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Fixed sample week (the same for every athlete) so the Fire Map can be built before workouts exist. */
@Singleton
class SampleTrainingDataSource @Inject constructor() : TrainingDataSource {

    override suspend fun week(athleteId: String, weekStart: LocalDate): Result<TrainingWeek> =
        Result.success(TrainingWeek(weekStart, SAMPLE_LEVELS, SAMPLE_MUSCLES))

    override suspend fun lastWorkout(athleteId: String): Result<WorkoutSummary?> = Result.success(
        WorkoutSummary(
            title = "UPPER A",
            durationMinutes = 58,
            totalSets = 18,
            gains = listOf(
                MuscleGain(MuscleGroup.CHEST, 3, support = false),
                MuscleGain(MuscleGroup.SHOULDERS, 1, support = false),
                MuscleGain(MuscleGroup.BACK, 4, support = false),
                MuscleGain(MuscleGroup.TRICEPS, 0, support = true),
                MuscleGain(MuscleGroup.BICEPS, 0, support = true),
            ),
            regionLevels = SAMPLE_LEVELS,
            highlightGroup = MuscleGroup.CHEST,
            highlightSetsLeft = 2,
        ),
    )

    companion object {
        /** Region levels of the sample week; every region not listed is 0 (ash). */
        val SAMPLE_LEVELS: Map<MuscleRegion, Int> = mapOf(
            MuscleRegion.CHEST_UPPER to 2, MuscleRegion.CHEST_MID to 4, MuscleRegion.CHEST_LOWER to 3,
            MuscleRegion.FRONT_DELTS to 4, MuscleRegion.SIDE_DELTS to 1, MuscleRegion.REAR_DELTS to 1,
            MuscleRegion.BICEPS_LONG to 3, MuscleRegion.BICEPS_SHORT to 3, MuscleRegion.BRACHIALIS to 1,
            MuscleRegion.TRICEPS_LONG to 2, MuscleRegion.TRICEPS_LATERAL to 4, MuscleRegion.TRICEPS_MEDIAL to 4,
            MuscleRegion.LATS to 4, MuscleRegion.UPPER_BACK to 3, MuscleRegion.LOWER_BACK to 2,
            MuscleRegion.UPPER_TRAPS to 1,
            MuscleRegion.FOREARM_FLEXORS to 1,
            MuscleRegion.RECTUS_FEMORIS to 2, MuscleRegion.VASTUS_LATERALIS to 3, MuscleRegion.VASTUS_MEDIALIS to 3,
            MuscleRegion.BICEPS_FEMORIS to 2, MuscleRegion.SEMITENDINOSUS to 1,
            MuscleRegion.GLUTE_MAX to 3, MuscleRegion.GLUTE_MED to 1,
        )

        /** done / planned direct sets and indirect volume per muscle; roughly in line with the levels above. */
        val SAMPLE_MUSCLES: Map<Muscle, MuscleWeek> = mapOf(
            Muscle.CHEST to MuscleWeek(done = 9.0, planned = 12.0, indirect = 0.0),
            Muscle.FRONT_DELTS to MuscleWeek(done = 6.0, planned = 6.0, indirect = 5.5),
            Muscle.SIDE_DELTS to MuscleWeek(done = 1.0, planned = 8.0, indirect = 0.0),
            Muscle.REAR_DELTS to MuscleWeek(done = 1.0, planned = 6.0, indirect = 0.0),
            Muscle.BICEPS to MuscleWeek(done = 8.0, planned = 10.0, indirect = 4.5),
            Muscle.TRICEPS to MuscleWeek(done = 11.0, planned = 12.0, indirect = 4.5),
            Muscle.BACK to MuscleWeek(done = 13.0, planned = 16.0, indirect = 0.0),
            Muscle.TRAPS to MuscleWeek(done = 1.0, planned = 6.0, indirect = 2.0),
            Muscle.FOREARMS to MuscleWeek(done = 1.0, planned = 6.0, indirect = 3.0),
            Muscle.QUADRICEPS to MuscleWeek(done = 7.0, planned = 12.0, indirect = 0.0),
            Muscle.HAMSTRINGS to MuscleWeek(done = 4.0, planned = 8.0, indirect = 1.5),
            Muscle.GLUTES to MuscleWeek(done = 5.0, planned = 8.0, indirect = 3.0),
            Muscle.CALVES to MuscleWeek(done = 0.0, planned = 6.0, indirect = 0.0),
            Muscle.ABS to MuscleWeek(done = 0.0, planned = 6.0, indirect = 0.0),
        )
    }
}

/** Used when the sample flag is off and real data does not exist yet: everything is ash. */
@Singleton
class EmptyTrainingDataSource @Inject constructor() : TrainingDataSource {
    override suspend fun week(athleteId: String, weekStart: LocalDate): Result<TrainingWeek> =
        Result.success(TrainingWeek(weekStart, emptyMap(), Muscle.entries.associateWith { MuscleWeek(0.0, 0.0, 0.0) }))

    override suspend fun lastWorkout(athleteId: String): Result<WorkoutSummary?> = Result.success(null)
}