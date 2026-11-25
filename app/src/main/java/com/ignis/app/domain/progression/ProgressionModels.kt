package com.ignis.app.domain.progression

import com.ignis.app.domain.model.Equipment

/**
 * Tunable progression rules (estimates).
 *
 * @property incrementKg the smallest load step per equipment; 0.0 means the load is not progressed
 *   (bodyweight and band work progresses by reps).
 * @property maxDecreasePercent a suggestion never drops more than this below the current load.
 * @property maxIncreaseSteps how many increments an increase may add at once.
 */
data class ProgressionConfig(
    val incrementKg: Map<Equipment, Double> = mapOf(
        Equipment.BARBELL to 2.5,
        Equipment.DUMBBELL to 2.0,
        Equipment.MACHINE to 5.0,
        Equipment.CABLE to 2.5,
        Equipment.KETTLEBELL to 4.0,
        Equipment.BODYWEIGHT to 0.0,
        Equipment.BAND to 0.0,
        Equipment.OTHER to 2.5,
    ),
    val maxDecreasePercent: Double = 10.0,
    val maxIncreaseSteps: Int = 1,
)

/** What the coach prescribed for an exercise. Reps and RIR are inclusive ranges. */
data class Prescription(
    val repMin: Int,
    val repMax: Int,
    val rirMin: Int,
    val rirMax: Int,
    val loadKg: Double,
    val equipment: Equipment,
)

enum class LoadAction { INCREASE, KEEP, DECREASE, ADD_REPS }

enum class SuggestionReason { TOP_OF_RANGE_REACHED, WITHIN_RANGE, FAILED_SET, BELOW_RANGE, BODYWEIGHT, NO_DATA }

/**
 * Advice for the next session. It never replaces the coach's prescription; it is shown to the
 * athlete and the coach.
 */
data class LoadSuggestion(
    val nextLoadKg: Double?,
    val action: LoadAction,
    val reason: SuggestionReason,
    val basedOnE1rm: Double?,
    val failedSets: Int,
)