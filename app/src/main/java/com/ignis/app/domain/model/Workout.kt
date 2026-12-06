package com.ignis.app.domain.model

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

// ------------------------------------------------------------------ local draft (in progress, saved on the phone)
//
// @Serializable is kotlinx.serialization (pure Kotlin, no Android): the draft is stored as JSON after every change.

@Serializable
data class DraftSet(
    /** null = not entered yet (no history): ✓ Done is refused until a weight, or Bodyweight (0 kg), is set. */
    val weightKg: Double? = null,
    val reps: Int,
    val rpe: Double? = null,
    val failed: Boolean = false,
    /** Ticked with ✓ Done; only done sets are saved. */
    val done: Boolean = false,
    /** When ✓ Done was tapped (epoch ms). Actual rest = the gap to the previous done set; kept across app kill. */
    val doneAtMs: Long? = null,
)

@Serializable
data class DraftExercise(
    val exerciseId: String,
    val slug: String,
    val name: String,
    /** ExerciseGroup.serverValue: decides the progression step (lower body +5 kg, upper body +2.5 kg). */
    val group: String,
    val repsMin: Int,
    val repsMax: Int,
    val restSeconds: Int,
    val sets: List<DraftSet>,
    val skipped: Boolean = false,
    /** From the program day (true) or added by the athlete (false): extra exercises have no planned rest. */
    val fromProgram: Boolean = true,
) {
    /** "3 × 8–12 · 90 s" */
    val target: String
        get() = "${sets.size} × ${if (repsMin == repsMax) "$repsMin" else "$repsMin–$repsMax"} · $restSeconds s"
}

@Serializable
data class WorkoutDraft(
    /** Idempotency key for finish_workout: retries after a network drop never create a second session. */
    val clientId: String,
    val userId: String,
    val title: String,
    val startedAtMs: Long,
    val assignmentId: String? = null,
    val programDayId: String? = null,
    val exercises: List<DraftExercise> = emptyList(),
    /** The rest timer, as a timestamp: it keeps counting while the app is closed. */
    val restEndsAtMs: Long? = null,
    val restTotalMs: Long? = null,
    /** The set the rest follows (exercise index, set index): "Set 2 of 3 done". */
    val restAfterExercise: Int? = null,
    val restAfterSet: Int? = null,
    /** The rest screen was minimized to the "REST 1:12" pill (Back / swipe down). */
    val restMinimized: Boolean = false,
    /** The "Start rest" button is shown after this set (exercise index, set index); the timer has NOT started. */
    val restOfferExercise: Int? = null,
    val restOfferSet: Int? = null,
    /** Finished on the phone but not on the server yet ("Saved on phone · will upload"). */
    val finishedAtMs: Long? = null,
    /** The server refused this finished workout for good (validation): it is kept, never retried, and the athlete reviews it. */
    val uploadRejected: Boolean = false,
    val notes: String = "",
) {
    val isPendingUpload: Boolean get() = finishedAtMs != null
    val doneSets: Int get() = exercises.filterNot { it.skipped }.sumOf { e -> e.sets.count { it.done } }

    /** Total volume in kg: weight × reps of done, not-failed sets. */
    val volumeKg: Double
        get() = exercises.filterNot { it.skipped }.sumOf { e -> e.sets.filter { it.done && !it.failed }.sumOf { (it.weightKg ?: 0.0) * it.reps } }
}

// ------------------------------------------------------------------ saved on the server

data class LoggedSet(
    val exerciseId: String,
    val setIndex: Int,
    val weightKg: Double,
    val reps: Int,
    val rpe: Double?,
    val failed: Boolean,
    /** Actual rest before this set in seconds; null for the first set, a pause over 30 min, or older sessions. */
    val restSeconds: Int? = null,
    /** The rest the program asked for when this workout was done, SAVED with the set: later program edits never change it. */
    val plannedRestSeconds: Int? = null,
)

data class WorkoutSession(
    val id: String,
    val athleteId: String,
    val title: String,
    val startedAt: Instant,
    val finishedAt: Instant,
    val programDayId: String?,
    val sets: List<LoggedSet>,
) {
    val restSummary: RestSummary get() = RestSummary.of(sets)
    val durationMinutes: Int get() = ((finishedAt.toEpochMilli() - startedAt.toEpochMilli()) / 60_000).toInt()
    val setCount: Int get() = sets.size
}

/** One earlier session's sets of one exercise ("Last: 60 kg × 10, 10, 9"). */
data class LastPerformance(val exerciseId: String, val date: LocalDate, val sets: List<LoggedSet>) {
    val label: String
        get() {
            if (sets.isEmpty()) return ""
            val weights = sets.map { it.weightKg }.distinct()
            fun kg(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else "%.2f".format(v).trimEnd('0').trimEnd('.')
            val reps = sets.joinToString(", ") { if (it.failed) "${it.reps}✗" else "${it.reps}" }
            return if (weights.size == 1) "Last: ${kg(weights[0])} kg × $reps"
            else "Last: " + sets.joinToString(", ") { "${kg(it.weightKg)}×${it.reps}" }
        }
}

enum class SuggestionRule { NO_HISTORY, TOP_OF_RANGE, FAILED_SET, FAILED_TWICE, KEEP }

/** The next weight and the reason in one short line ("All sets hit 12 → +2.5 kg"). */
data class WeightSuggestion(val weightKg: Double, val rule: SuggestionRule, val reason: String)

sealed class WorkoutError {
    data object NotAllowed : WorkoutError()
    data object Network : WorkoutError()
    data object TooOld : WorkoutError()
    /** 5xx: the server had a problem, trying again later may work. */
    data object Server : WorkoutError()
    data class Unknown(val message: String?) : WorkoutError()
}

class WorkoutException(val error: WorkoutError, cause: Throwable? = null) : Exception(error.toString(), cause)
