package com.ignis.app.domain.model

// ------------------------------------------------------------------ actual rest (Mission 11c)
//
// Rest is what REALLY happened: the time between the previous set's ✓ Done and this set's ✓ Done, in the same
// exercise. The rest screen's −15 / +15 / Skip never change it. Pure Kotlin, no Android.

enum class RestStatus {
    /** 80–150 % of the planned rest. */
    OK,
    /** Under 80 % of the plan. */
    SHORT,
    /** Over 150 % of the plan. */
    LONG,
    /** No plan (extra exercise) or no recorded rest (first set, or a pause over 30 min). */
    UNKNOWN;

    companion object {
        const val MAX_REST_SECONDS = 1800

        fun of(actualSeconds: Int?, plannedSeconds: Int?): RestStatus {
            if (actualSeconds == null || plannedSeconds == null || plannedSeconds <= 0) return UNKNOWN
            return when {
                actualSeconds * 100 < plannedSeconds * 80 -> SHORT
                actualSeconds * 100 > plannedSeconds * 150 -> LONG
                else -> OK
            }
        }
    }
}

object RestMath {
    /** Seconds between two ✓ Done times, or null: no previous set, a clock oddity, or over 1800 s (a call, a pause). */
    fun between(previousDoneAtMs: Long?, doneAtMs: Long?): Int? {
        if (previousDoneAtMs == null || doneAtMs == null) return null
        val secs = Math.round((doneAtMs - previousDoneAtMs) / 1000.0).toInt()
        return secs.takeIf { it in 0..RestStatus.MAX_REST_SECONDS }
    }

    /** The saved sets of one exercise (only done sets, numbered 1..n) with the actual rest of each. The first set has none. */
    fun loggedSets(e: DraftExercise): List<LoggedSet> {
        val done = e.sets.filter { it.done }
        return done.mapIndexed { i, s ->
            LoggedSet(
                exerciseId = e.exerciseId,
                setIndex = i + 1,
                weightKg = s.weightKg ?: 0.0,
                reps = s.reps,
                rpe = s.rpe,
                failed = s.failed,
                restSeconds = if (i == 0) null else between(done[i - 1].doneAtMs, s.doneAtMs),
                plannedRestSeconds = if (e.fromProgram) e.restSeconds.coerceIn(0, 600) else null,
            )
        }
    }

    fun loggedSets(d: WorkoutDraft): List<LoggedSet> = d.exercises.filterNot { it.skipped }.flatMap { loggedSets(it) }

}

/** "Avg rest 1:12 (planned 1:30) · 3 short". Averages cover the sets that have a recorded rest. */
data class RestSummary(val avgActualSeconds: Int?, val avgPlannedSeconds: Int?, val shortCount: Int) {
    val hasData: Boolean get() = avgActualSeconds != null

    val label: String
        get() {
            val actual = avgActualSeconds ?: return ""
            val planned = avgPlannedSeconds?.let { " (planned ${format(it)})" }.orEmpty()
            return "Avg rest ${format(actual)}$planned · $shortCount short"
        }

    companion object {
        fun format(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

        /** Each set carries the planned rest it was done against (a snapshot, never the current program). */
        fun of(sets: List<LoggedSet>): RestSummary {
            val withRest = sets.filter { it.restSeconds != null }
            val avg = withRest.takeIf { it.isNotEmpty() }?.let { Math.round(it.sumOf { s -> s.restSeconds!! }.toDouble() / it.size).toInt() }
            val plans = withRest.mapNotNull { it.plannedRestSeconds?.takeIf { p -> p > 0 } }
            val avgPlanned = plans.takeIf { it.isNotEmpty() }?.let { Math.round(it.sum().toDouble() / it.size).toInt() }
            val short = sets.count { it.restStatus == RestStatus.SHORT }
            return RestSummary(avg, avgPlanned, short)
        }
    }
}

/** "rest 1:35 · ✓ ok" / "· ⚠ short" / "· ⏱ long": text first, never colour alone. Null when there is no recorded rest. */
fun restLabel(restSeconds: Int?, status: RestStatus): String? {
    if (restSeconds == null) return null
    val tag = when (status) {
        RestStatus.OK -> " · ✓ ok"
        RestStatus.SHORT -> " · ⚠ short"
        RestStatus.LONG -> " · ⏱ long"
        RestStatus.UNKNOWN -> ""
    }
    return "rest ${RestSummary.format(restSeconds)}$tag"
}

/** The status of one saved set, from ITS OWN planned rest. */
val LoggedSet.restStatus: RestStatus get() = RestStatus.of(restSeconds, plannedRestSeconds)
