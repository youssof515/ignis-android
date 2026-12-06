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

/**
 * Records for the Celebrate screen. [detect] compares a finished workout with the records cached BEFORE it (works offline);
 * [applyLocally] folds the workout into the cache so the next one compares with it; [refresh] replaces the cache with the
 * server's numbers after an upload (and keeps it fresh whenever the app is online).
 */
class RecordsTracker @Inject constructor(
    private val cache: com.ignis.app.domain.repository.RecordsCache,
    private val progress: ProgressRepository,
) {
    suspend fun detect(userId: String, sets: List<com.ignis.app.domain.progress.RecordSet>, names: Map<String, String>): List<com.ignis.app.domain.progress.NewRecord> =
        com.ignis.app.domain.progress.DetectNewRecords.detect(sets, cache.load(userId), names)

    suspend fun applyLocally(userId: String, sets: List<com.ignis.app.domain.progress.RecordSet>) {
        val old = cache.load(userId) ?: return // nothing known yet: wait for the server's numbers
        cache.save(userId, com.ignis.app.domain.progress.Records.merge(old, sets))
    }

    /** Saves records the caller has already fetched (the Progress screen). */
    suspend fun store(userId: String, prs: List<com.ignis.app.domain.progress.ExercisePr>) {
        cache.save(userId, prs.associate { it.exerciseId to com.ignis.app.domain.progress.CachedRecord(it.exerciseId, it.bestWeightKg, it.bestE1rmKg) })
    }

    suspend fun refresh(userId: String) {
        progress.exercisePrs().onSuccess { prs ->
            cache.save(userId, prs.associate { it.exerciseId to com.ignis.app.domain.progress.CachedRecord(it.exerciseId, it.bestWeightKg, it.bestE1rmKg) })
        }
    }
}
