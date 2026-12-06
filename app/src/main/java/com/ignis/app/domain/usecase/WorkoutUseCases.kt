package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.DraftExercise
import com.ignis.app.domain.model.DraftSet
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.domain.model.LastPerformance
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.model.ProgramGoal
import com.ignis.app.domain.model.SuggestionRule
import com.ignis.app.domain.model.WeightSuggestion
import com.ignis.app.domain.model.WorkoutError
import com.ignis.app.domain.model.WorkoutException
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.model.WorkoutSession
import com.ignis.app.domain.progression.LoadAction
import com.ignis.app.domain.progression.Prescription
import com.ignis.app.domain.progression.ProgressionConfig
import com.ignis.app.domain.progression.ProgressionEngine
import com.ignis.app.domain.repository.AuthRepository
import com.ignis.app.domain.repository.PendingUploadScheduler
import com.ignis.app.domain.repository.SessionCheck
import com.ignis.app.domain.repository.WorkoutDraftStore
import com.ignis.app.domain.repository.WorkoutRepository
import com.ignis.app.domain.volume.PerformedSet
import com.ignis.app.domain.volume.SetType
import com.ignis.app.domain.volume.WeeklyFireLevels
import com.ignis.app.domain.volume.WeeklyTargets
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import kotlin.math.floor
import kotlin.math.roundToLong

// ================================================================== next weight

/**
 * The next weight for an exercise, from the last sessions (newest first). Rules, in this order:
 * 1. no history → no suggestion (the athlete picks a weight)
 * 2. failed sets in the last TWO sessions → −10 %
 * 3. any failed set last time → the same weight
 * 4. every set reached the top of the rep range (ProgressionEngine) → +2.5 kg upper body, +5 kg lower body
 * 5. otherwise → the same weight
 * Always rounded to 1.25 kg, never below 0. "Last weight" = the heaviest set of the last session.
 */
class SuggestNextWeightUseCase @Inject constructor() {

    operator fun invoke(group: ExerciseGroup?, repsMin: Int, repsMax: Int, last: List<LastPerformance>): WeightSuggestion? {
        val latest = last.firstOrNull()?.takeIf { it.sets.isNotEmpty() } ?: return null
        val weight = latest.sets.maxOf { it.weightKg }
        val failedNow = latest.sets.any { it.failed }
        val failedBefore = last.getOrNull(1)?.sets?.any { it.failed } == true

        if (failedNow && failedBefore) {
            val next = round(weight * 0.9)
            return WeightSuggestion(next, SuggestionRule.FAILED_TWICE, "Failed 2 sessions in a row → −10% (${kg(next)} kg)")
        }
        if (failedNow) {
            return WeightSuggestion(round(weight), SuggestionRule.FAILED_SET, "A set failed last time → same weight")
        }
        val step = stepFor(group)
        val engine = ProgressionEngine(ProgressionConfig(incrementKg = com.ignis.app.domain.model.Equipment.entries.associateWith { step }))
        val suggestion = engine.suggestNext(
            Prescription(repMin = repsMin, repMax = repsMax, rirMin = 0, rirMax = 10, loadKg = weight, equipment = com.ignis.app.domain.model.Equipment.OTHER),
            latest.sets.map { PerformedSet(it.exerciseId, latest.date, SetType.WORKING, it.reps, it.weightKg, rir = null, failed = it.failed) },
        )
        return if (suggestion.action == LoadAction.INCREASE) {
            val next = round(weight + step)
            WeightSuggestion(next, SuggestionRule.TOP_OF_RANGE, "All sets hit $repsMax → +${kg(step)} kg")
        } else {
            WeightSuggestion(round(weight), SuggestionRule.KEEP, "Same weight → aim for $repsMax reps")
        }
    }

    companion object {
        const val UPPER_STEP = 2.5
        const val LOWER_STEP = 5.0
        private val LOWER_BODY = setOf(ExerciseGroup.QUADS, ExerciseGroup.HAMSTRINGS_GLUTES, ExerciseGroup.CALVES)

        fun stepFor(group: ExerciseGroup?): Double = if (group in LOWER_BODY) LOWER_STEP else UPPER_STEP

        /** Nearest 1.25 kg (halves up), never below 0. */
        fun round(kg: Double): Double = (floor(kg / 1.25 + 0.5 + 1e-9) * 1.25).coerceAtLeast(0.0)

        fun kg(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else "%.2f".format(v).trimEnd('0').trimEnd('.')
    }
}

// ================================================================== the draft (pure edits)

/** Every change to an in-progress workout. Pure: the ViewModel saves the result after each call. */
object WorkoutDraftEdits {

    fun start(
        userId: String,
        title: String,
        nowMs: Long,
        assignmentId: String? = null,
        day: ProgramDay? = null,
        startWeights: Map<String, Double> = emptyMap(),
    ): WorkoutDraft = WorkoutDraft(
        clientId = UUID.randomUUID().toString(),
        userId = userId,
        title = title,
        startedAtMs = nowMs,
        assignmentId = assignmentId,
        programDayId = day?.id,
        exercises = day?.exercises.orEmpty().map { pe ->
            // No history -> blank weight (the athlete types it, or picks Bodyweight); never a silent 0 kg.
            draftExercise(pe.exercise, pe.sets, pe.repsMin, pe.repsMax, pe.restSeconds, startWeights[pe.exercise.id], fromProgram = true)
        },
    )

    fun draftExercise(e: Exercise, sets: Int, repsMin: Int, repsMax: Int, restSeconds: Int, weight: Double?, fromProgram: Boolean = true) = DraftExercise(
        exerciseId = e.id,
        slug = e.slug,
        name = e.name,
        group = e.group.serverValue,
        repsMin = repsMin,
        repsMax = repsMax,
        restSeconds = restSeconds,
        fromProgram = fromProgram,
        sets = List(sets.coerceIn(1, 20)) { DraftSet(weightKg = weight, reps = repsMax) },
    )

    private fun WorkoutDraft.editExercise(ex: Int, block: (DraftExercise) -> DraftExercise) =
        // any edit hides the "Start rest" button (logSet puts it back right after)
        copy(exercises = exercises.mapIndexed { i, e -> if (i == ex) block(e) else e }, restOfferExercise = null, restOfferSet = null)

    private fun DraftExercise.editSet(set: Int, block: (DraftSet) -> DraftSet) =
        copy(sets = sets.mapIndexed { i, s -> if (i == set) block(s) else s })

    /** Changes a set's values (weight is kept to 0..500 and rounded to 0.25; reps 0..100; RPE 5..10 or none). */
    fun editSet(d: WorkoutDraft, ex: Int, set: Int, weightKg: Double? = null, reps: Int? = null, rpe: Double? = null, clearRpe: Boolean = false, failed: Boolean? = null) =
        d.editExercise(ex) { e ->
            e.editSet(set) { s ->
                s.copy(
                    weightKg = weightKg?.let { (Math.round(it.coerceIn(0.0, 500.0) * 4) / 4.0) } ?: s.weightKg,
                    reps = reps?.coerceIn(0, 100) ?: s.reps,
                    rpe = if (clearRpe) null else rpe?.coerceIn(5.0, 10.0) ?: s.rpe,
                    failed = failed ?: s.failed,
                )
            }
        }

    /** ±step from the current weight. From blank: + gives the step, − stays blank. */
    fun stepWeight(d: WorkoutDraft, ex: Int, set: Int, deltaKg: Double): WorkoutDraft {
        val w = d.exercises.getOrNull(ex)?.sets?.getOrNull(set)?.weightKg
        val next = when {
            w != null -> (w + deltaKg).coerceAtLeast(0.0)
            deltaKg > 0 -> deltaKg
            else -> return d
        }
        return editSet(d, ex, set, weightKg = next)
    }

    /** Bodyweight work: an explicit 0 kg (blank is never logged as 0). */
    fun bodyweight(d: WorkoutDraft, ex: Int, set: Int) = editSet(d, ex, set, weightKg = 0.0)

    fun canLog(d: WorkoutDraft, ex: Int, set: Int): Boolean = d.exercises.getOrNull(ex)?.sets?.getOrNull(set)?.weightKg != null

    /** ✓ Done: the set is logged, the next not-done set gets the same values. The timer does NOT start: [startRest] does, from the "Start rest" button (offered when the exercise has a planned rest and another set follows). A blank weight is refused. */
    fun logSet(d: WorkoutDraft, ex: Int, set: Int, nowMs: Long): WorkoutDraft {
        if (!canLog(d, ex, set)) return d
        val logged = d.editExercise(ex) { e ->
            val current = e.sets.getOrNull(set) ?: return@editExercise e
            e.copy(sets = e.sets.mapIndexed { i, s ->
                when {
                    i == set -> s.copy(done = true, doneAtMs = nowMs)
                    i == set + 1 && !s.done -> s.copy(weightKg = current.weightKg, reps = current.reps, rpe = current.rpe)
                    else -> s
                }
            })
        }
        val rest = d.exercises.getOrNull(ex)?.restSeconds ?: 0
        val cleared = skipRest(logged) // a new Done ends any earlier rest
        return if (rest > 0 && nextSet(cleared, ex, set) != null) cleared.copy(restOfferExercise = ex, restOfferSet = set) else cleared
    }

    /** The "Start rest · 1:30" button: the countdown starts NOW, from the planned rest of the set that was just done. */
    fun startRest(d: WorkoutDraft, nowMs: Long): WorkoutDraft {
        val ex = d.restOfferExercise ?: return d
        val set = d.restOfferSet ?: return d
        val rest = d.exercises.getOrNull(ex)?.restSeconds ?: return d
        if (rest <= 0) return d
        return d.copy(restEndsAtMs = nowMs + rest * 1000L, restTotalMs = rest * 1000L, restAfterExercise = ex, restAfterSet = set, restMinimized = false, restOfferExercise = null, restOfferSet = null)
    }

    /** Seconds on the button, or null when no rest is offered. */
    fun offeredRestSeconds(d: WorkoutDraft): Int? =
        if (d.restEndsAtMs != null) null else d.restOfferExercise?.let { d.exercises.getOrNull(it)?.restSeconds }?.takeIf { it > 0 }

    fun undoSet(d: WorkoutDraft, ex: Int, set: Int) = d.editExercise(ex) { e -> e.editSet(set) { it.copy(done = false, doneAtMs = null) } }

    fun addSet(d: WorkoutDraft, ex: Int) = d.editExercise(ex) { e ->
        if (e.sets.size >= 20) e else e.copy(sets = e.sets + (e.sets.lastOrNull()?.copy(done = false, failed = false, doneAtMs = null) ?: DraftSet(null, e.repsMax)))
    }

    fun removeSet(d: WorkoutDraft, ex: Int, set: Int) = d.editExercise(ex) { e ->
        if (e.sets.size <= 1) e else e.copy(sets = e.sets.filterIndexed { i, _ -> i != set })
    }

    fun addExercise(d: WorkoutDraft, e: Exercise, weight: Double? = null) =
        d.copy(exercises = d.exercises + draftExercise(e, sets = 3, repsMin = 8, repsMax = 12, restSeconds = 90, weight = weight, fromProgram = false))

    fun setSkipped(d: WorkoutDraft, ex: Int, skipped: Boolean) = d.editExercise(ex) { it.copy(skipped = skipped) }

    fun skipRest(d: WorkoutDraft) = d.copy(restEndsAtMs = null, restTotalMs = null, restAfterExercise = null, restAfterSet = null, restMinimized = false, restOfferExercise = null, restOfferSet = null)

    /** Time left in the rest, or null when there is none or it is over (the bar is hidden). */
    fun restLeftMs(d: WorkoutDraft, nowMs: Long): Long? = d.restEndsAtMs?.let { it - nowMs }?.takeIf { it > 0 }

    /** "1:24" (whole seconds rounded up, so the last second shows 0:01, never 0:00 while resting). */
    fun formatRest(leftMs: Long): String {
        val secs = ((leftMs.coerceAtLeast(0) + 999) / 1000).toInt()
        return "%d:%02d".format(secs / 60, secs % 60)
    }

    /** Clears the rest when the countdown that just ended is still the current one (+15 s moves the end). */
    fun restFinished(d: WorkoutDraft, endedAtMs: Long) = if (d.restEndsAtMs == endedAtMs) skipRest(d) else d

    /**
     * ±[seconds] on the running rest (−15 / +15). The end never goes before now (time left ≥ 0); the ring's total
     * grows with +15 so it never jumps back to full.
     */
    fun addRest(d: WorkoutDraft, seconds: Int, nowMs: Long): WorkoutDraft {
        val end = d.restEndsAtMs ?: return d
        val newEnd = maxOf(end + seconds * 1000L, nowMs)
        val total = maxOf(d.restTotalMs ?: 0L, newEnd - nowMs)
        return d.copy(restEndsAtMs = newEnd, restTotalMs = total)
    }

    fun minimizeRest(d: WorkoutDraft) = if (d.restEndsAtMs != null) d.copy(restMinimized = true) else d
    fun reopenRest(d: WorkoutDraft) = d.copy(restMinimized = false)

    /** The next set to do after (ex, set): the next not-done set of that exercise, else of the next exercises. */
    fun nextSet(d: WorkoutDraft, ex: Int, set: Int): Pair<Int, Int>? {
        d.exercises.forEachIndexed { e, exercise ->
            if (e < ex || exercise.skipped) return@forEachIndexed
            exercise.sets.forEachIndexed { s, it -> if (!it.done && (e > ex || s > set)) return e to s }
        }
        return null
    }}

class StartWorkoutUseCase @Inject constructor() {
    operator fun invoke(userId: String, title: String, nowMs: Long, assignmentId: String?, day: ProgramDay?, startWeights: Map<String, Double>) =
        WorkoutDraftEdits.start(userId, title, nowMs, assignmentId, day, startWeights)

    fun empty(userId: String, nowMs: Long) = WorkoutDraftEdits.start(userId, "Workout", nowMs)
}

// ================================================================== finish (offline-safe)

sealed interface FinishResult {
    data class Uploaded(val sessionId: String) : FinishResult
    /** Saved on the phone; it uploads later (same clientId, so never twice). */
    data object Pending : FinishResult
    /** The server refused it for good (validation, not allowed, too old): kept on the phone and flagged, never retried. */
    data object Rejected : FinishResult
}

/** What a background upload attempt says to WorkManager. */
enum class UploadOutcome { Uploaded, RetryLater, Rejected }

/**
 * Finish = mark the draft finished and SAVE it locally first (nothing can be lost), then upload.
 * On success the draft is cleared; on failure it stays as "Pending upload" for the next try.
 * A workout must have at least one done set, and its duration is capped at 6 h (the server's limit).
 */
class FinishWorkoutUseCase @Inject constructor(
    private val repository: WorkoutRepository,
    private val drafts: WorkoutDraftStore,
    private val scheduler: PendingUploadScheduler = PendingUploadScheduler { _, _ -> },
) {
    suspend operator fun invoke(draft: WorkoutDraft, nowMs: Long): Result<FinishResult> {
        if (draft.doneSets == 0) return Result.failure(IllegalStateException("no done sets"))
        val maxEnd = draft.startedAtMs + SIX_HOURS_MS
        val finished = if (draft.isPendingUpload) draft else draft.copy(finishedAtMs = minOf(maxOf(nowMs, draft.startedAtMs), maxEnd), restEndsAtMs = null)
        drafts.save(finished)
        return Result.success(upload(finished))
    }

    /** Safety net on app start: tries the pending draft of [userId] again. A rejected one is left alone. */
    suspend fun retryPending(userId: String): FinishResult? {
        val pending = drafts.load(userId)?.takeIf { it.isPendingUpload && !it.uploadRejected } ?: return null
        return upload(pending)
    }

    /** One background attempt (WorkManager worker): the same client_id every time, so never twice. */
    suspend fun uploadPending(userId: String): UploadOutcome {
        val pending = drafts.load(userId)?.takeIf { it.isPendingUpload } ?: return UploadOutcome.Uploaded
        if (pending.uploadRejected) return UploadOutcome.Rejected
        return when (attempt(pending)) {
            is FinishResult.Uploaded -> UploadOutcome.Uploaded
            FinishResult.Pending -> UploadOutcome.RetryLater
            FinishResult.Rejected -> UploadOutcome.Rejected
        }
    }

    /** The athlete opened a rejected workout to fix it: back to an editable draft. */
    suspend fun reopenRejected(userId: String): WorkoutDraft? {
        val d = drafts.load(userId)?.takeIf { it.uploadRejected } ?: return null
        return d.copy(finishedAtMs = null, uploadRejected = false).also { drafts.save(it) }
    }

    private suspend fun upload(draft: WorkoutDraft): FinishResult =
        attempt(draft).also { if (it == FinishResult.Pending) scheduler.schedule(draft.userId, draft.clientId) }

    private suspend fun attempt(draft: WorkoutDraft): FinishResult =
        repository.finishWorkout(draft).fold(
            onSuccess = { id ->
                drafts.clear(draft.userId)
                FinishResult.Uploaded(id)
            },
            onFailure = { e ->
                if (e.isPermanentUploadError()) {
                    drafts.save(draft.copy(uploadRejected = true))
                    FinishResult.Rejected
                } else {
                    FinishResult.Pending
                }
            },
        )

    /** Network and 5xx errors may work later; everything else the server said is final (a 4xx must never loop forever). */
    private fun Throwable.isPermanentUploadError(): Boolean =
        (this as? WorkoutException)?.error.let { it != null && it != WorkoutError.Network && it != WorkoutError.Server }

    companion object {
        const val SIX_HOURS_MS = 6 * 60 * 60 * 1000L
    }
}

class DeleteWorkoutUseCase @Inject constructor(private val repository: WorkoutRepository) {
    suspend operator fun invoke(id: String) = repository.deleteWorkout(id)
}

class GetLastPerformanceUseCase @Inject constructor(private val repository: WorkoutRepository) {
    suspend operator fun invoke(exerciseId: String): Result<List<LastPerformance>> = repository.lastPerformances(exerciseId, 2)
}

class GetMySessionsUseCase @Inject constructor(private val repository: WorkoutRepository) {
    suspend operator fun invoke(from: Instant, to: Instant) = repository.mySessions(from, to)
}

class GetSessionDetailUseCase @Inject constructor(private val repository: WorkoutRepository) {
    suspend operator fun invoke(id: String) = repository.sessionDetail(id)
}

class GetAthleteSessionsUseCase @Inject constructor(private val repository: WorkoutRepository) {
    suspend operator fun invoke(athleteId: String, from: Instant, to: Instant) = repository.athleteSessions(athleteId, from, to)
}

// ================================================================== completed volume

/**
 * This week's completed volume as Fire Map levels: done sets of the sessions (failed sets count, the muscle
 * did the work) through the same [WeeklyFireLevels] formula as the program preview.
 */
class WeeklyCompletedVolumeUseCase @Inject constructor() {
    private val levels = WeeklyFireLevels()

    operator fun invoke(
        sessions: List<WorkoutSession>,
        library: List<Exercise>,
        weekStart: LocalDate,
        goal: ProgramGoal,
        zone: ZoneId = ZoneId.systemDefault(),
    ): WeeklyFireLevels.Result {
        val sets = sessions.flatMap { s ->
            val date = s.startedAt.atZone(zone).toLocalDate()
            s.sets.map { PerformedSet(it.exerciseId, date, SetType.WORKING, reps = it.reps, loadKg = it.weightKg, rir = null, failed = it.failed) }
        }
        val used = sets.map { it.exerciseId }.toSet()
        val exercises = library.filter { it.id in used }.map { it.toExerciseMuscles() }
        return levels(sets, exercises, weekStart, WeeklyTargets.forGoal(goal))
    }
}

/** Minutes between two epoch-millisecond times, for the summary. */
fun durationMinutes(startMs: Long, endMs: Long): Int = ((endMs - startMs) / 60_000.0).roundToLong().toInt().coerceAtLeast(0)

/** The clock as epoch milliseconds (one place, so tests can fix it). */
fun Clock.nowMs(): Long = millis()

/**
 * One background upload of the workout waiting on the phone, with no Android types (so plain JUnit tests it).
 * Order: the stored session first (the process may be new, hours later), then the upload (the repository checks the
 * athlete role), then the outcome. Signed out, another user, a failed refresh, an unknown role and network/5xx errors
 * are all [UploadOutcome.RetryLater] (the draft stays pending); only a real server refusal is [UploadOutcome.Rejected].
 */
class PendingUploader @Inject constructor(
    private val auth: AuthRepository,
    private val finishWorkout: FinishWorkoutUseCase,
) {
    suspend operator fun invoke(userId: String): UploadOutcome {
        if (auth.awaitSession(userId) != SessionCheck.READY) return UploadOutcome.RetryLater
        return finishWorkout.uploadPending(userId)
    }
}
