package com.ignis.app.domain.repository

import com.ignis.app.domain.model.LastPerformance
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.model.WorkoutSession
import java.time.Instant

/** Failures are `Result.failure(WorkoutException(workoutError))`. The server (RLS + RPCs) enforces who may do what. */
interface WorkoutRepository {
    /** Saves the session and its done sets in one transaction (finish_workout). Same clientId again → same id. */
    suspend fun finishWorkout(draft: WorkoutDraft): Result<String>

    /** Only the owner, only within 24 h of finishing (delete_workout). */
    suspend fun deleteWorkout(id: String): Result<Unit>

    suspend fun mySessions(from: Instant, to: Instant): Result<List<WorkoutSession>>
    suspend fun sessionDetail(id: String): Result<WorkoutSession>

    /** The signed-in athlete's last [count] sessions that include [exerciseId], newest first. */
    suspend fun lastPerformances(exerciseId: String, count: Int = 2): Result<List<LastPerformance>>

    /** A linked coach reading one athlete's sessions (read-only). */
    suspend fun athleteSessions(athleteId: String, from: Instant, to: Instant): Result<List<WorkoutSession>>
}

/** The in-progress workout, saved on the phone after every change. One draft per user id. */
interface WorkoutDraftStore {
    suspend fun load(userId: String): WorkoutDraft?
    suspend fun save(draft: WorkoutDraft)
    suspend fun clear(userId: String)
}


/** Asks the system to upload a finished-but-pending workout as soon as there is a network (WorkManager). Safe to call again: one job per [clientId]. */
fun interface PendingUploadScheduler {
    fun schedule(userId: String, clientId: String)
}
