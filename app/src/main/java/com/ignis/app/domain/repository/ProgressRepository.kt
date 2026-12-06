package com.ignis.app.domain.repository

import com.ignis.app.domain.progress.ExercisePr
import com.ignis.app.domain.progress.ExerciseSessionPoint
import com.ignis.app.domain.progress.WeekVolume
import java.time.Instant
import java.time.ZoneId

/**
 * Read-only progress numbers from the server (RPCs exercise_prs / exercise_progress / weekly_volume; row-level security
 * decides what is visible). [athleteId] null = the signed-in user; a linked coach passes the athlete's id.
 */
interface ProgressRepository {
    suspend fun exercisePrs(athleteId: String? = null): Result<List<ExercisePr>>

    /** Sessions that included [exerciseId], oldest first. [from] null = all. */
    suspend fun exerciseProgress(exerciseId: String, athleteId: String? = null, from: Instant? = null): Result<List<ExerciseSessionPoint>>

    /** The last [weeks] weeks (Monday start in [zone]), oldest first, empty weeks included as zeros. */
    suspend fun weeklyVolume(weeks: Int, zone: ZoneId, athleteId: String? = null): Result<List<WeekVolume>>
}

/** The athlete's records as last known on this phone, so a finished workout can be compared offline. */
interface RecordsCache {
    /** null = never cached (no comparison is possible). */
    suspend fun load(userId: String): Map<String, com.ignis.app.domain.progress.CachedRecord>?
    suspend fun save(userId: String, records: Map<String, com.ignis.app.domain.progress.CachedRecord>)
}
