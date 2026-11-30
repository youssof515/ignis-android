package com.ignis.app.data.sample

import com.ignis.app.domain.training.MuscleWeek
import com.ignis.app.domain.training.TrainingDataSource
import com.ignis.app.domain.training.TrainingWeek
import com.ignis.app.domain.training.WorkoutSummary
import com.ignis.app.domain.volume.Muscle
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Before an athlete has logged anything (release builds): everything is ash. */
@Singleton
class EmptyTrainingDataSource @Inject constructor() : TrainingDataSource {
    override suspend fun week(athleteId: String, weekStart: LocalDate): Result<TrainingWeek> =
        Result.success(TrainingWeek(weekStart, emptyMap(), Muscle.entries.associateWith { MuscleWeek(0.0, 0.0, 0.0) }))

    override suspend fun lastWorkout(athleteId: String): Result<WorkoutSummary?> = Result.success(null)
}