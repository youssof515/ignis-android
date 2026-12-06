package com.ignis.app.domain.usecase

import com.ignis.app.domain.progress.ExercisePr
import com.ignis.app.domain.progress.ExerciseSessionPoint
import com.ignis.app.domain.progress.WeekVolume
import com.ignis.app.domain.repository.ProgressRepository
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

class GetExercisePrsUseCase @Inject constructor(private val repository: ProgressRepository) {
    suspend operator fun invoke(athleteId: String? = null): Result<List<ExercisePr>> = repository.exercisePrs(athleteId)
}

class GetExerciseProgressUseCase @Inject constructor(private val repository: ProgressRepository) {
    suspend operator fun invoke(exerciseId: String, athleteId: String? = null, from: Instant? = null): Result<List<ExerciseSessionPoint>> =
        repository.exerciseProgress(exerciseId, athleteId, from)
}

class GetWeeklyVolumeUseCase @Inject constructor(private val repository: ProgressRepository) {
    suspend operator fun invoke(weeks: Int, zone: ZoneId, athleteId: String? = null): Result<List<WeekVolume>> =
        repository.weeklyVolume(weeks, zone, athleteId)
}
