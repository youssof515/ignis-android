package com.ignis.app.domain.volume

/** Rule-based hints (no AI). The UI maps each key to text. */
enum class RegionTip {
    CHEST_UPPER_BEHIND,
    DELTS_SIDE_REAR_BEHIND,
    TRICEPS_LONG_BEHIND,
    BICEPS_BRACHIALIS_BEHIND,
    HAMSTRINGS_INNER_BEHIND,
}

/**
 * Returns a tip when a region of the group is at least [GAP] levels below a sibling region.
 * Rules (region that is behind -> sibling it is compared with):
 * - upper chest vs the best of middle and lower chest
 * - side and rear delts vs the front delts
 * - triceps long head vs the best of the lateral and medial heads
 * - brachialis vs the best of the biceps heads
 * - semitendinosus (inner hamstring) vs biceps femoris
 * Missing regions count as level 0. The first matching rule of the group wins.
 */
class RegionTipUseCase {

    operator fun invoke(group: MuscleGroup, levels: Map<MuscleRegion, Int>): RegionTip? {
        fun level(r: MuscleRegion) = levels[r] ?: 0
        fun behind(region: MuscleRegion, vararg siblings: MuscleRegion) =
            siblings.maxOf { level(it) } - level(region) >= GAP

        return when (group) {
            MuscleGroup.CHEST ->
                RegionTip.CHEST_UPPER_BEHIND.takeIf { behind(MuscleRegion.CHEST_UPPER, MuscleRegion.CHEST_MID, MuscleRegion.CHEST_LOWER) }
            MuscleGroup.SHOULDERS ->
                RegionTip.DELTS_SIDE_REAR_BEHIND.takeIf {
                    behind(MuscleRegion.SIDE_DELTS, MuscleRegion.FRONT_DELTS) ||
                        behind(MuscleRegion.REAR_DELTS, MuscleRegion.FRONT_DELTS)
                }
            MuscleGroup.TRICEPS ->
                RegionTip.TRICEPS_LONG_BEHIND.takeIf { behind(MuscleRegion.TRICEPS_LONG, MuscleRegion.TRICEPS_LATERAL, MuscleRegion.TRICEPS_MEDIAL) }
            MuscleGroup.BICEPS ->
                RegionTip.BICEPS_BRACHIALIS_BEHIND.takeIf { behind(MuscleRegion.BRACHIALIS, MuscleRegion.BICEPS_LONG, MuscleRegion.BICEPS_SHORT) }
            MuscleGroup.HAMSTRINGS ->
                RegionTip.HAMSTRINGS_INNER_BEHIND.takeIf { behind(MuscleRegion.SEMITENDINOSUS, MuscleRegion.BICEPS_FEMORIS) }
            else -> null
        }
    }

    private companion object {
        const val GAP = 2
    }
}