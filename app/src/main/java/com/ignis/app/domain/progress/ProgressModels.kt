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

    /** The newest week (the chart's last bar) is the current one. */
    fun thisWeek(weeks: List<WeekVolume>): WeekVolume? = weeks.maxByOrNull { it.weekStart }

    /** The biggest week, for the bar scale (never 0). */
    fun maxVolume(weeks: List<WeekVolume>): Double = (weeks.maxOfOrNull { it.volumeKg } ?: 0.0).coerceAtLeast(1.0)
}
