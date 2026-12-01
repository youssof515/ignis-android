package com.ignis.app

import com.ignis.app.domain.model.LastPerformance
import com.ignis.app.domain.model.LoggedSet
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.model.WorkoutError
import com.ignis.app.domain.model.WorkoutException
import com.ignis.app.domain.model.WorkoutSession
import com.ignis.app.domain.repository.WorkoutDraftStore
import com.ignis.app.domain.repository.WorkoutRepository
import java.time.Instant

/** Behaves like finish_workout on the server: the same clientId twice gives ONE session. */
class FakeWorkoutRepository : WorkoutRepository {
    val sessions = linkedMapOf<String, WorkoutSession>()
    private val byClientId = mutableMapOf<String, String>()
    var failWith: WorkoutError? = null
    var finishCalls = 0
    var last: Map<String, List<LastPerformance>> = emptyMap()
    private var nextId = 1

    private fun <T> result(value: () -> T): Result<T> =
        failWith?.let { Result.failure(WorkoutException(it)) } ?: runCatching(value)

    override suspend fun finishWorkout(draft: WorkoutDraft): Result<String> {
        finishCalls++
        return result {
            byClientId.getOrPut(draft.clientId) {
                val id = "s${nextId++}"
                sessions[id] = WorkoutSession(
                    id = id,
                    athleteId = draft.userId,
                    title = draft.title,
                    startedAt = Instant.ofEpochMilli(draft.startedAtMs),
                    finishedAt = Instant.ofEpochMilli(draft.finishedAtMs!!),
                    programDayId = draft.programDayId,
                    sets = draft.exercises.filterNot { it.skipped }.flatMap { e ->
                        e.sets.filter { it.done }.mapIndexed { i, s -> LoggedSet(e.exerciseId, i + 1, s.weightKg ?: 0.0, s.reps, s.rpe, s.failed) }
                    },
                )
                id
            }
        }
    }

    override suspend fun deleteWorkout(id: String) = result { sessions.remove(id); Unit }
    override suspend fun mySessions(from: Instant, to: Instant) = result { sessions.values.toList() }
    override suspend fun sessionDetail(id: String) = result { sessions.getValue(id) }
    override suspend fun lastPerformances(exerciseId: String, count: Int) = result { last[exerciseId].orEmpty().take(count) }
    override suspend fun athleteSessions(athleteId: String, from: Instant, to: Instant) = result { sessions.values.filter { it.athleteId == athleteId } }
}

class FakeWorkoutDraftStore : WorkoutDraftStore {
    val drafts = mutableMapOf<String, WorkoutDraft>()
    var saves = 0
    override suspend fun load(userId: String) = drafts[userId]
    override suspend fun save(draft: WorkoutDraft) {
        saves++
        drafts[draft.userId] = draft
    }
    override suspend fun clear(userId: String) {
        drafts.remove(userId)
    }
}
