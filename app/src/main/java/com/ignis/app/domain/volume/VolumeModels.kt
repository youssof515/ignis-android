package com.ignis.app.domain.volume

import com.ignis.app.domain.model.Equipment
import java.time.LocalDate

/** How much of one set counts for [muscle]: 1.0 = direct work, lower values = indirect (assisting) work. */
data class MuscleContribution(val muscle: Muscle, val coefficient: Double)

/**
 * What the engine needs to know about an exercise.
 * [regionEmphasis] says which regions of a muscle the exercise loads (relative weights, normalised per
 * muscle by the engine). Muscles without any region row are split equally across their regions.
 */
data class ExerciseMuscles(
    val exerciseId: String,
    val equipment: Equipment = Equipment.OTHER,
    val contributions: List<MuscleContribution>,
    val regionEmphasis: Map<MuscleRegion, Double> = emptyMap(),
)

/**
 * A set the athlete performed.
 * - [reps] = reps actually completed.
 * - [rir] = reps in reserve, null when not recorded. A failed set has RIR 0.
 * - [failed] = the athlete attempted a rep and could not complete it.
 */
data class PerformedSet(
    val exerciseId: String,
    val date: LocalDate,
    val setType: SetType,
    val reps: Int,
    val loadKg: Double,
    val rir: Int?,
    val targetReps: Int? = null,
    val failed: Boolean = false,
)

data class PlannedSets(val exerciseId: String, val sets: Int)

/**
 * Tunable assumptions. Coefficients and set weights are ESTIMATES, not measurements,
 * so every one of them can be changed here.
 *
 * @property setTypeWeight how much one set of each type counts (q in the formula). A type missing
 *   from the map counts as 0.0.
 * @property directThreshold a contribution coefficient at or above this is "direct" work.
 * @property maxRir highest accepted reps-in-reserve value (inclusive); the lowest is 0.
 */
data class VolumeConfig(
    val setTypeWeight: Map<SetType, Double> = mapOf(
        SetType.WARM_UP to 0.0,
        SetType.WORKING to 1.0,
        SetType.DROP to 0.5,
        SetType.TO_FAILURE to 1.0,
    ),
    val directThreshold: Double = 1.0,
    val maxRir: Int = 10,
)

/** Weekly volume of one muscle, in "weighted sets". [total] = [direct] + [indirect]. */
data class MuscleVolume(
    val direct: Double,
    val indirect: Double,
    val total: Double,
    /** Distinct days with direct volume > 0 for this muscle. */
    val trainingDays: Int,
)

enum class RejectionReason { UNKNOWN_EXERCISE, NON_POSITIVE_REPS, INVALID_LOAD, RIR_OUT_OF_RANGE }

/** A set that was left out of the calculation, and why. Invalid sets are never counted silently. */
data class RejectedSet(val set: PerformedSet, val reason: RejectionReason)

data class VolumeResult(
    /** Contains every [Muscle]; muscles without work have zeros. */
    val perMuscle: Map<Muscle, MuscleVolume>,
    /** Invalid sets inside the week, in input order. */
    val rejected: List<RejectedSet>,
)

/** [percent] = round(completedDirect / plannedDirect * 100), null when nothing was planned. */
data class Adherence(val plannedDirect: Double, val completedDirect: Double, val percent: Int?)