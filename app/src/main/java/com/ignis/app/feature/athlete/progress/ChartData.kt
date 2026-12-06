package com.ignis.app.feature.athlete.progress

import androidx.compose.runtime.Immutable
import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.domain.progress.ExerciseSessionPoint
import com.ignis.app.domain.progress.ProgressMath
import com.ignis.app.domain.progress.WeekVolume
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/*
 * Everything a chart draws is computed here, once, in the ViewModel: normalized 0..1 positions plus ready-made strings.
 * The composables only scale these numbers to pixels in the draw phase; nothing is computed or allocated per frame.
 */

private val DAY = DateTimeFormatter.ofPattern("d MMM")

@Immutable
data class BarsData(
    /** Bar heights as 0..1 of the biggest week. */
    val fractions: List<Float>,
    /** A label under every other bar (empty for the rest). */
    val labels: List<String>,
    val description: String,
)

@Immutable
data class LineData(
    /** One 0..1 height per point, oldest first, evenly spaced. */
    val ys: List<Float>,
    val minLabel: String,
    val maxLabel: String,
    val firstLabel: String,
    val lastLabel: String,
    val description: String,
)

@Immutable
data class TrendInfo(
    /** "5 Dec · 62.5 kg × 8 · e1RM 79 kg": the tooltip, and the same text in the history list. */
    val text: String,
    /** The history row adds the set counts. */
    val historyText: String,
)

@Immutable
data class TrendChartData(
    /** 0..1 position of each session (evenly spaced). */
    val xs: List<Float>,
    /** 0..1 height of the estimated 1RM per session, null when the session has none. */
    val e1rm: List<Float?>,
    /** 0..1 height of the top weight per session, null when the session has none. */
    val top: List<Float?>,
    /** The session that holds the record (trophy dot), null when it is outside this range. */
    val prIndex: Int?,
    val infos: List<TrendInfo>,
    val minLabel: String,
    val maxLabel: String,
    val description: String,
)

object ChartBuilder {
    fun bars(weeks: List<WeekVolume>): BarsData? {
        if (weeks.isEmpty() || weeks.all { it.sets == 0 }) return null
        val max = ProgressMath.maxVolume(weeks).toFloat()
        val now = ProgressMath.thisWeek(weeks)
        return BarsData(
            fractions = weeks.map { (it.volumeKg.toFloat() / max).coerceIn(0f, 1f) },
            labels = weeks.mapIndexed { i, w -> if (i % 2 == weeks.lastIndex % 2) w.weekStart.format(DAY) else "" },
            description = "Weekly volume, last ${weeks.size} weeks. This week ${ProgressMath.volume(now?.volumeKg ?: 0.0)} kilograms.",
        )
    }

    fun bodyWeight(weights: List<WeightEntry>): LineData? {
        if (weights.size < 2) return null
        val values = weights.map { it.weightKg }
        val (lo, hi) = range(values)
        return LineData(
            ys = values.map { norm(it, lo, hi) },
            minLabel = ProgressMath.kg(values.min()),
            maxLabel = ProgressMath.kg(values.max()),
            firstLabel = weights.first().date.format(DAY),
            lastLabel = weights.last().date.format(DAY),
            description = "Body weight, ${weights.size} entries, from ${ProgressMath.kg(values.first())} to ${ProgressMath.kg(values.last())} kilograms.",
        )
    }

    /** [prE1rm] / [prWeight]: the records from `exercise_prs`, used to find the trophy point. */
    fun trend(points: List<ExerciseSessionPoint>, prE1rm: Double?, prWeight: Double?, zone: ZoneId): TrendChartData? {
        val p = points.sortedBy { it.performedOn }
        if (p.isEmpty() || p.all { it.topWeightKg == null && it.bestE1rmKg == null }) return null
        val all = p.flatMap { listOfNotNull(it.topWeightKg, it.bestE1rmKg) }
        val (lo, hi) = range(all)
        val n = p.size
        fun date(x: ExerciseSessionPoint) = x.performedOn.atZone(zone).toLocalDate().format(DAY)
        fun topText(x: ExerciseSessionPoint) = x.topWeightKg?.let { "${ProgressMath.kg(it)} kg × ${x.topWeightReps ?: 0}" }
        fun e1Text(x: ExerciseSessionPoint) = x.bestE1rmKg?.let { "e1RM ${ProgressMath.kg(it)} kg" }
        val infos = p.map { x ->
            val text = listOfNotNull(date(x), topText(x), e1Text(x)).joinToString(" · ")
            val sets = "${x.sets} sets" + if (x.failedSets > 0) ", ${x.failedSets} failed" else ""
            TrendInfo(text, "$text · $sets")
        }
        val prIndex = prIndex(p, prE1rm, prWeight)
        return TrendChartData(
            xs = List(n) { if (n == 1) 0.5f else it.toFloat() / (n - 1) },
            e1rm = p.map { it.bestE1rmKg?.let { v -> norm(v, lo, hi) } },
            top = p.map { it.topWeightKg?.let { v -> norm(v, lo, hi) } },
            prIndex = prIndex,
            infos = infos,
            minLabel = ProgressMath.kg(lo),
            maxLabel = ProgressMath.kg(hi),
            description = "Estimated 1RM and top weight per workout, $n workouts" +
                (prIndex?.let { ". Record on ${date(p[it])}." } ?: "."),
        )
    }

    /** The session holding the record: best e1RM (latest on a tie), or best top weight for bodyweight work. Null if it is out of range. */
    internal fun prIndex(p: List<ExerciseSessionPoint>, prE1rm: Double?, prWeight: Double?): Int? {
        val withE = p.withIndex().filter { it.value.bestE1rmKg != null }
        if (withE.isNotEmpty()) {
            val best = withE.maxWithOrNull(compareBy({ it.value.bestE1rmKg }, { it.index }))!!
            return if (prE1rm == null || best.value.bestE1rmKg!! >= prE1rm - 0.05) best.index else null
        }
        val withW = p.withIndex().filter { it.value.topWeightKg != null }
        if (withW.isEmpty()) return null
        val best = withW.maxWithOrNull(compareBy({ it.value.topWeightKg }, { it.index }))!!
        return if (prWeight == null || best.value.topWeightKg!! >= prWeight - 0.05) best.index else null
    }

    private fun range(values: List<Double>): Pair<Double, Double> {
        val lo = values.min()
        val hi = values.max()
        return if (hi - lo < 1e-9) (lo - 1) to (hi + 1) else lo to hi
    }

    private fun norm(v: Double, lo: Double, hi: Double): Float = ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)

    /** Dates the grid marks: every session's start in the phone's zone. */
    fun trainedDays(starts: List<java.time.Instant>, zone: ZoneId): Set<LocalDate> = starts.map { it.atZone(zone).toLocalDate() }.toSet()
}
