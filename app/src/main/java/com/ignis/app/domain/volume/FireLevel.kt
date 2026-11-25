package com.ignis.app.domain.volume

/**
 * How "on fire" a muscle or region is this week, from done / target:
 * no target or nothing done = 0, below 35% = 1, below 70% = 2, below 100% = 3, 100% and more = 4.
 */
enum class FireLevel(val level: Int, val displayName: String) {
    ASH(0, "Ash"),
    EMBERS(1, "Embers"),
    WARMING(2, "Warming"),
    BURNING(3, "Burning"),
    ON_FIRE(4, "On fire");

    companion object {
        fun of(done: Double, target: Double?): FireLevel = when {
            target == null || target <= 0.0 || done <= 0.0 -> ASH
            done * 100 < target * 35 -> EMBERS
            done * 100 < target * 70 -> WARMING
            done < target -> BURNING
            else -> ON_FIRE
        }

        /**
         * A region's level compares its volume with its share of the muscle target: the muscle target
         * divided by the number of regions of that muscle.
         */
        fun ofRegion(region: MuscleRegion, regionVolume: Double, muscleTarget: Double?): FireLevel {
            val share = muscleTarget?.let { it / region.parent.regions.size }
            return of(regionVolume, share)
        }

        fun fromLevel(level: Int): FireLevel = entries[level.coerceIn(0, entries.size - 1)]
    }
}