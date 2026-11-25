package com.ignis.app.domain.progression

import com.ignis.app.domain.volume.PerformedSet
import com.ignis.app.domain.volume.SetType
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Suggests the next load from the last session's sets. Pure rules, no AI.
 *
 * Only WORKING and TO_FAILURE sets are used (warm-ups and drop sets are ignored). In this order:
 * 1. no sets -> KEEP the current load (NO_DATA)
 * 2. increment 0 (bodyweight, band) -> ADD_REPS
 * 3. any failed set, or a set below the rep range -> DECREASE (or KEEP when nothing changes). The new
 *    load is the one that should allow the bottom of the rep range at the middle RIR, based on the weakest
 *    such set's estimated 1RM, rounded to the nearest increment (ties down). It never drops more than
 *    `maxDecreasePercent` (rounded up to the increment) and never rises above the current load.
 * 4. every set at the top of the range with enough RIR -> INCREASE by `maxIncreaseSteps` increments
 * 5. otherwise KEEP
 */
class ProgressionEngine(private val config: ProgressionConfig = ProgressionConfig()) {

    fun suggestNext(prescription: Prescription, lastSessionSets: List<PerformedSet>): LoadSuggestion {
        val sets = lastSessionSets.filter { it.setType == SetType.WORKING || it.setType == SetType.TO_FAILURE }
        val load = prescription.loadKg
        val failedSets = sets.count { it.failed }

        if (sets.isEmpty()) {
            return LoadSuggestion(load, LoadAction.KEEP, SuggestionReason.NO_DATA, null, 0)
        }
        val increment = config.incrementKg[prescription.equipment] ?: DEFAULT_INCREMENT
        if (increment <= 0.0) {
            return LoadSuggestion(load, LoadAction.ADD_REPS, SuggestionReason.BODYWEIGHT, null, failedSets)
        }

        val struggled = sets.filter { it.failed || it.reps < prescription.repMin }
        if (struggled.isNotEmpty()) {
            val e1rm = struggled.minOf { estimateE1rm(it.loadKg, it.reps, rirOf(it)) }
            val target = loadForReps(e1rm, prescription.repMin, (prescription.rirMin + prescription.rirMax) / 2.0)
            val floor = ceilToIncrement(load * (1 - config.maxDecreasePercent / 100.0), increment)
            val next = min(max(roundToIncrement(target, increment), floor), load)
            val reason = if (failedSets > 0) SuggestionReason.FAILED_SET else SuggestionReason.BELOW_RANGE
            val action = if (next < load) LoadAction.DECREASE else LoadAction.KEEP
            return LoadSuggestion(clean(next), action, reason, e1rm, failedSets)
        }

        val bestE1rm = sets.maxOf { estimateE1rm(it.loadKg, it.reps, rirOf(it)) }
        val atTop = sets.all { it.reps >= prescription.repMax && (it.rir == null || it.rir >= prescription.rirMin) }
        return if (atTop) {
            LoadSuggestion(clean(load + increment * config.maxIncreaseSteps), LoadAction.INCREASE, SuggestionReason.TOP_OF_RANGE_REACHED, bestE1rm, 0)
        } else {
            LoadSuggestion(load, LoadAction.KEEP, SuggestionReason.WITHIN_RANGE, bestE1rm, 0)
        }
    }

    /** A failed set has RIR 0 by definition; a missing RIR counts as 0 (the conservative choice). */
    private fun rirOf(set: PerformedSet): Int = if (set.failed) 0 else set.rir ?: 0

    /** Nearest multiple of [increment]; exact halves round DOWN. */
    private fun roundToIncrement(value: Double, increment: Double): Double =
        ceil(value / increment - 0.5 - EPS) * increment

    private fun ceilToIncrement(value: Double, increment: Double): Double =
        ceil(value / increment - EPS) * increment

    /** Removes binary noise such as 82.50000000000001. */
    private fun clean(value: Double): Double = Math.round(value * 1_000_000.0) / 1_000_000.0

    private companion object {
        const val EPS = 1e-9
        const val DEFAULT_INCREMENT = 2.5
    }
}