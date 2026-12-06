package com.ignis.app.domain.progress

import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

/** A personal record per exercise (failed sets never count). Mirrors the `exercise_prs` RPC. */
data class ExercisePr(
    val exerciseId: String,
    val bestWeightKg: Double?,
    val bestWeightReps: Int?,
    val bestWeightOn: Instant?,
    val bestE1rmKg: Double?,
    val bestE1rmOn: Instant?,
    val bestSetVolumeKg: Double,
    /** Most reps at bodyweight (weight 0); null for loaded exercises. */
    val bestReps: Int?,
    val sessions: Int,
    val lastDoneOn: Instant,
)

/** One session of one exercise (the trend chart). Mirrors the `exercise_progress` RPC. */
data class ExerciseSessionPoint(
    val sessionId: String,
    val performedOn: Instant,
    val topWeightKg: Double?,
    val topWeightReps: Int?,
    val bestE1rmKg: Double?,
    val totalVolumeKg: Double,
    val sets: Int,
    val failedSets: Int,
)

/** One training week (Monday start). Mirrors the `weekly_volume` RPC. */
data class WeekVolume(
    val weekStart: LocalDate,
    val sessions: Int,
    val sets: Int,
    val volumeKg: Double,
)

/** Small pure helpers behind the Progress screen (tested without Android). */
object ProgressMath {
    /** A record set in the last [days] days gets a "NEW" badge. */
    fun isRecent(on: Instant?, now: Instant, days: Long = 14): Boolean =
        on != null && !on.isAfter(now.plus(1, ChronoUnit.DAYS)) && on.isAfter(now.minus(days, ChronoUnit.DAYS))

    /** "100 kg × 5" for a loaded exercise, "12 reps" for a bodyweight one, null when there is nothing to show. */
    fun headline(pr: ExercisePr): String? = when {
        pr.bestWeightKg != null && pr.bestWeightReps != null -> "${kg(pr.bestWeightKg)} kg × ${pr.bestWeightReps}"
        pr.bestReps != null -> "${pr.bestReps} reps"
        else -> null
    }

    /** Whole kg when it is whole (60), one decimal otherwise (62.5). */
    fun kg(value: Double): String =
        if (value == value.roundToInt().toDouble()) value.roundToInt().toString() else String.format(Locale.US, "%.1f", value)

    /** 12400.0 -> "12,400". */
    fun volume(valueKg: Double): String = String.format(Locale.US, "%,d", valueKg.roundToInt())

    /** The trend points that have a top weight, oldest first. */
    fun weightPoints(points: List<ExerciseSessionPoint>): List<ExerciseSessionPoint> =
        points.filter { it.topWeightKg != null }.sortedBy { it.performedOn }

    /** Change of the top weight from the first to the last session (kg), null with fewer than 2 sessions. */
    fun weightChange(points: List<ExerciseSessionPoint>): Double? {
        val p = weightPoints(points)
        if (p.size < 2) return null
        return p.last().topWeightKg!! - p.first().topWeightKg!!
    }

    /** "+5 kg", "-2.5 kg", "no change". */
    fun changeLabel(delta: Double?): String? = when {
        delta == null -> null
        kotlin.math.abs(delta) < 0.05 -> "no change"
        delta > 0 -> "+${kg(delta)} kg"
        else -> "-${kg(-delta)} kg"
    }

    /**
     * Consecutive weeks with at least one workout, newest backwards. [weeks] is oldest first and ends with the current week:
     * the current week counts only if it has a workout, and an empty current week does not break the streak.
     */
    fun streak(weeks: List<WeekVolume>): Int {
        val ordered = weeks.sortedBy { it.weekStart }.toMutableList()
        if (ordered.lastOrNull()?.sessions == 0) ordered.removeAt(ordered.lastIndex)
        var n = 0
        for (w in ordered.asReversed()) { if (w.sessions > 0) n++ else break }
        return n
    }

    /**
     * The consistency grid: [weeks] rows (oldest first) x 7 columns (Monday..Sunday). true = trained that day,
     * false = not, null = still in the future.
     */
    fun consistencyGrid(trainedDays: Set<LocalDate>, today: LocalDate, weeks: Int = 8): List<List<Boolean?>> {
        val thisMonday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        return (weeks - 1 downTo 0).map { back ->
            val monday = thisMonday.minusWeeks(back.toLong())
            (0..6).map { d ->
                val day = monday.plusDays(d.toLong())
                if (day.isAfter(today)) null else day in trainedDays
            }
        }
    }

    /** The newest week (the chart's last bar) is the current one. */
    fun thisWeek(weeks: List<WeekVolume>): WeekVolume? = weeks.maxByOrNull { it.weekStart }

    /** The biggest week, for the bar scale (never 0). */
    fun maxVolume(weeks: List<WeekVolume>): Double = (weeks.maxOfOrNull { it.volumeKg } ?: 0.0).coerceAtLeast(1.0)
}

/** Range chips on the trend chart. */
enum class TrendRange(val label: String, val days: Long) {
    MONTH("1M", 30), QUARTER("3M", 90), HALF_YEAR("6M", 180), YEAR("1Y", 365),
}

/** What a finished workout beat. [previous] is the old record, null when only the new value is known. */
data class NewRecord(
    val exerciseId: String,
    val exerciseName: String,
    val kind: Kind,
    val valueKg: Double,
    val previousKg: Double,
) {
    enum class Kind { HEAVIEST, E1RM }

    /** "Barbell bench press · new heaviest 62.5 kg" / "Barbell bench press · e1RM 75 kg (+2.5)". */
    val text: String
        get() = when (kind) {
            Kind.HEAVIEST -> "$exerciseName · new heaviest ${ProgressMath.kg(valueKg)} kg"
            Kind.E1RM -> "$exerciseName · e1RM ${ProgressMath.kg(valueKg)} kg (+${ProgressMath.kg(valueKg - previousKg)})"
        }
}

/** The records known before a workout (cached copy of `exercise_prs`): only what the comparison needs. */
data class CachedRecord(val exerciseId: String, val bestWeightKg: Double?, val bestE1rmKg: Double?)

/** One set of a finished workout, as far as records care. */
data class RecordSet(val exerciseId: String, val weightKg: Double, val reps: Int, val failed: Boolean)

object Records {
    /** Same formula and limits as the server: Epley, weight > 0, 1..12 reps, rounded to 0.1. */
    fun e1rm(weightKg: Double, reps: Int): Double? =
        if (weightKg > 0 && reps in 1..12) Math.round(weightKg * (1 + reps / 30.0) * 10) / 10.0 else null

    /** The cache entries after folding in [sets] (used offline, so the next workout compares with this one). */
    fun merge(cache: Map<String, CachedRecord>, sets: List<RecordSet>): Map<String, CachedRecord> {
        val out = cache.toMutableMap()
        sets.filter { !it.failed && it.reps >= 1 }.groupBy { it.exerciseId }.forEach { (id, s) ->
            val w = s.filter { it.weightKg > 0 }.maxOfOrNull { it.weightKg }
            val e = s.mapNotNull { e1rm(it.weightKg, it.reps) }.maxOrNull()
            val old = out[id]
            out[id] = CachedRecord(
                id,
                listOfNotNull(old?.bestWeightKg, w).maxOrNull(),
                listOfNotNull(old?.bestE1rmKg, e).maxOrNull(),
            )
        }
        return out
    }
}

/**
 * Compares a finished workout with the records cached BEFORE it. Failed sets never count. An exercise with no cached
 * record is a first time, not a record (no cards for it); no cache at all gives no cards.
 */
object DetectNewRecords {
    fun detect(sets: List<RecordSet>, cache: Map<String, CachedRecord>?, names: Map<String, String>): List<NewRecord> {
        if (cache == null) return emptyList()
        val out = mutableListOf<NewRecord>()
        sets.filter { !it.failed && it.reps >= 1 }.groupBy { it.exerciseId }.forEach { (id, s) ->
            val old = cache[id] ?: return@forEach
            val name = names[id] ?: "Exercise"
            val heaviest = s.filter { it.weightKg > 0 }.maxOfOrNull { it.weightKg }
            val e1rm = s.mapNotNull { e1rm(it.weightKg, it.reps) }.maxOrNull()
            val oldW = old.bestWeightKg
            if (heaviest != null && oldW != null && heaviest > oldW + EPS) out += NewRecord(id, name, NewRecord.Kind.HEAVIEST, heaviest, oldW)
            val oldE = old.bestE1rmKg
            if (e1rm != null && oldE != null && e1rm > oldE + EPS) out += NewRecord(id, name, NewRecord.Kind.E1RM, e1rm, oldE)
        }
        return out
    }

    private fun e1rm(w: Double, r: Int) = Records.e1rm(w, r)
    private const val EPS = 0.05
}
