package com.ignis.app.domain.volume

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Pure training-volume maths. No Android, no database, no clock.
 *
 * Formula, for muscle m over one ISO week (Monday..Sunday):
 *
 *     V_m = sum over valid sets s in the week of  w(s, m) * q(s)
 *
 * - w(s, m) is the coefficient of the set's exercise for muscle m (see [MuscleContribution]).
 * - q(s) is `config.setTypeWeight[s.setType]` (warm-up 0, working 1, drop 0.5, to-failure 1 by default).
 * - A contribution is DIRECT when its coefficient is >= `config.directThreshold`, otherwise INDIRECT.
 * - A WORKING set the athlete could not finish (`failed = true`) still counts fully as long as
 *   reps > 0: the muscle did the work.
 *
 * Region volume: the volume a set gives to a muscle (direct or indirect) is split over that muscle's
 * regions by the exercise's region emphasis, normalised so the shares of one muscle sum to 1. Without
 * emphasis rows the split is equal. The regions of a muscle therefore always sum to its total.
 *
 * Assumptions (also listed in docs/VOLUME_ENGINE.md):
 * - Coefficients, emphasis and set weights are estimates; they are inputs, not facts.
 * - Reps, load and RIR do not change the volume: a set is a set. They are only validated.
 * - The week is the ISO week containing [weekStart]; a date that is not a Monday is moved back to its Monday.
 * - All internal maths keeps full precision; use [roundToTenth] only for display.
 */
class VolumeEngine(private val config: VolumeConfig = VolumeConfig()) {

    /**
     * Weekly volume per muscle plus the sets that were rejected.
     * Only sets inside the week are looked at; invalid ones among them are returned in
     * [VolumeResult.rejected] with a reason and are NOT counted. The result has an entry for every [Muscle].
     */
    fun weeklyVolume(
        sets: List<PerformedSet>,
        exercises: List<ExerciseMuscles>,
        weekStart: LocalDate,
    ): VolumeResult {
        val byId = exercises.associateBy { it.exerciseId }
        val rejected = mutableListOf<RejectedSet>()
        val valid = validSets(sets, byId, weekStart, rejected)

        val direct = DoubleArray(Muscle.entries.size)
        val indirect = DoubleArray(Muscle.entries.size)
        val days = Muscle.entries.map { mutableSetOf<LocalDate>() }

        for (set in valid) {
            val exercise = byId.getValue(set.exerciseId)
            val q = weight(set)
            for (c in exercise.contributions) {
                val amount = amountOf(c, q) ?: continue
                val i = c.muscle.ordinal
                if (c.coefficient >= config.directThreshold) {
                    direct[i] += amount
                    days[i] += set.date
                } else {
                    indirect[i] += amount
                }
            }
        }

        val perMuscle = Muscle.entries.associateWith { m ->
            val i = m.ordinal
            MuscleVolume(direct[i], indirect[i], direct[i] + indirect[i], days[i].size)
        }
        return VolumeResult(perMuscle, rejected)
    }

    /**
     * Weekly volume per region (direct and indirect together). Has an entry for every [MuscleRegion];
     * the regions of one muscle sum to that muscle's total from [weeklyVolume].
     */
    fun weeklyRegionVolume(
        sets: List<PerformedSet>,
        exercises: List<ExerciseMuscles>,
        weekStart: LocalDate,
    ): Map<MuscleRegion, Double> {
        val byId = exercises.associateBy { it.exerciseId }
        val valid = validSets(sets, byId, weekStart, mutableListOf())
        val totals = DoubleArray(MuscleRegion.entries.size)

        for (set in valid) {
            val exercise = byId.getValue(set.exerciseId)
            val q = weight(set)
            for (c in exercise.contributions) {
                val amount = amountOf(c, q) ?: continue
                val regions = c.muscle.regions
                val rows = regions.mapNotNull { r -> exercise.regionEmphasis[r]?.takeIf { it > 0.0 }?.let { r to it } }
                if (rows.isEmpty()) {
                    regions.forEach { totals[it.ordinal] += amount / regions.size }
                } else {
                    val sum = rows.sumOf { it.second }
                    rows.forEach { (region, emphasis) -> totals[region.ordinal] += amount * emphasis / sum }
                }
            }
        }
        return MuscleRegion.entries.associateWith { totals[it.ordinal] }
    }

    /**
     * Compares planned direct sets with completed direct volume per muscle.
     * Planned direct volume = sets * coefficient for every DIRECT contribution of the planned exercise,
     * counted as working sets. Planned exercises that are not in [exercises] are ignored.
     * [Adherence.percent] is null when nothing direct was planned for the muscle.
     */
    fun plannedVsCompleted(
        planned: List<PlannedSets>,
        completed: List<PerformedSet>,
        exercises: List<ExerciseMuscles>,
        weekStart: LocalDate,
    ): Map<Muscle, Adherence> {
        val byId = exercises.associateBy { it.exerciseId }
        val plannedDirect = DoubleArray(Muscle.entries.size)
        val workingWeight = config.setTypeWeight[SetType.WORKING] ?: 1.0
        for (p in planned) {
            val exercise = byId[p.exerciseId] ?: continue
            for (c in exercise.contributions) {
                if (c.coefficient >= config.directThreshold && c.coefficient > 0.0) {
                    plannedDirect[c.muscle.ordinal] += p.sets.coerceAtLeast(0) * c.coefficient * workingWeight
                }
            }
        }
        val done = weeklyVolume(completed, exercises, weekStart).perMuscle
        return Muscle.entries.associateWith { m ->
            val plannedValue = plannedDirect[m.ordinal]
            val completedValue = done.getValue(m).direct
            Adherence(
                plannedDirect = plannedValue,
                completedDirect = completedValue,
                percent = if (plannedValue == 0.0) null else Math.round(completedValue / plannedValue * 100).toInt(),
            )
        }
    }

    private fun validSets(
        sets: List<PerformedSet>,
        byId: Map<String, ExerciseMuscles>,
        weekStart: LocalDate,
        rejected: MutableList<RejectedSet>,
    ): List<PerformedSet> {
        val start = weekStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val end = start.plusDays(6)
        val valid = mutableListOf<PerformedSet>()
        for (set in sets) {
            if (set.date.isBefore(start) || set.date.isAfter(end)) continue
            val reason = rejectionReason(set, byId.containsKey(set.exerciseId))
            if (reason != null) rejected += RejectedSet(set, reason) else valid += set
        }
        return valid
    }

    private fun weight(set: PerformedSet): Double = config.setTypeWeight[set.setType] ?: 0.0

    /** coefficient * q, or null when the contribution adds nothing (a non-positive coefficient is ignored). */
    private fun amountOf(c: MuscleContribution, q: Double): Double? {
        if (c.coefficient <= 0.0) return null
        val amount = c.coefficient * q
        return amount.takeIf { it > 0.0 }
    }

    private fun rejectionReason(set: PerformedSet, exerciseKnown: Boolean): RejectionReason? = when {
        !exerciseKnown -> RejectionReason.UNKNOWN_EXERCISE
        set.reps <= 0 -> RejectionReason.NON_POSITIVE_REPS
        set.loadKg < 0.0 || set.loadKg.isNaN() || set.loadKg.isInfinite() -> RejectionReason.INVALID_LOAD
        set.rir != null && (set.rir < 0 || set.rir > config.maxRir) -> RejectionReason.RIR_OUT_OF_RANGE
        else -> null
    }
}

/** Display helper: 1.4999 -> 1.5, 1.25 -> 1.3 (half up). Never use the rounded value for further maths. */
fun roundToTenth(value: Double): Double = BigDecimal.valueOf(value).setScale(1, RoundingMode.HALF_UP).toDouble()