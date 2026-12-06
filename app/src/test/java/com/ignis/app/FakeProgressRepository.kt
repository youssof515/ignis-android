package com.ignis.app

import com.ignis.app.domain.progress.ExercisePr
import com.ignis.app.domain.progress.ExerciseSessionPoint
import com.ignis.app.domain.progress.WeekVolume
import com.ignis.app.domain.repository.ProgressRepository
import java.time.Instant
import java.time.ZoneId

class FakeProgressRepository : ProgressRepository {
    var prs: Result<List<ExercisePr>> = Result.success(emptyList())
    var weeks: Result<List<WeekVolume>> = Result.success(emptyList())
    val points = mutableMapOf<String, Result<List<ExerciseSessionPoint>>>()
    var weeksCalls = 0
    var lastZone: ZoneId? = null
    val progressCalls = mutableListOf<String>()
    val fromArgs = mutableListOf<Instant?>()

    override suspend fun exercisePrs(athleteId: String?) = prs
    override suspend fun exerciseProgress(exerciseId: String, athleteId: String?, from: Instant?): Result<List<ExerciseSessionPoint>> {
        progressCalls += exerciseId
        fromArgs += from
        return points[exerciseId] ?: Result.success(emptyList())
    }
    override suspend fun weeklyVolume(weeks: Int, zone: ZoneId, athleteId: String?): Result<List<WeekVolume>> {
        weeksCalls++
        lastZone = zone
        return this.weeks
    }
}

class FakeRecordsCache : com.ignis.app.domain.repository.RecordsCache {
    val stored = mutableMapOf<String, Map<String, com.ignis.app.domain.progress.CachedRecord>>()
    override suspend fun load(userId: String) = stored[userId]
    override suspend fun save(userId: String, records: Map<String, com.ignis.app.domain.progress.CachedRecord>) {
        stored[userId] = records
    }
}
