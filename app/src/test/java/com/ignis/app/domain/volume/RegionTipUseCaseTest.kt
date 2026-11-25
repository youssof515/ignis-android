package com.ignis.app.domain.volume

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RegionTipUseCaseTest {

    private val tip = RegionTipUseCase()

    @Test
    fun upperChest2VsMid4_isBehind() {
        val levels = mapOf(MuscleRegion.CHEST_UPPER to 2, MuscleRegion.CHEST_MID to 4, MuscleRegion.CHEST_LOWER to 3)
        assertEquals(RegionTip.CHEST_UPPER_BEHIND, tip(MuscleGroup.CHEST, levels))
    }

    @Test
    fun oneLevelGap_isNotEnough() {
        val levels = mapOf(MuscleRegion.CHEST_UPPER to 3, MuscleRegion.CHEST_MID to 4, MuscleRegion.CHEST_LOWER to 3)
        assertNull(tip(MuscleGroup.CHEST, levels))
    }

    @Test
    fun evenChest_hasNoTip() {
        val levels = MuscleRegion.entries.filter { it.parent == Muscle.CHEST }.associateWith { 3 }
        assertNull(tip(MuscleGroup.CHEST, levels))
    }

    @Test
    fun sideAndRearDeltsBehindFront() {
        val levels = mapOf(MuscleRegion.FRONT_DELTS to 4, MuscleRegion.SIDE_DELTS to 1, MuscleRegion.REAR_DELTS to 1)
        assertEquals(RegionTip.DELTS_SIDE_REAR_BEHIND, tip(MuscleGroup.SHOULDERS, levels))
    }

    @Test
    fun rearDeltsAloneBehind() {
        val levels = mapOf(MuscleRegion.FRONT_DELTS to 4, MuscleRegion.SIDE_DELTS to 3, MuscleRegion.REAR_DELTS to 1)
        assertEquals(RegionTip.DELTS_SIDE_REAR_BEHIND, tip(MuscleGroup.SHOULDERS, levels))
    }

    @Test
    fun tricepsLongHead() {
        val levels = mapOf(MuscleRegion.TRICEPS_LONG to 2, MuscleRegion.TRICEPS_LATERAL to 4, MuscleRegion.TRICEPS_MEDIAL to 4)
        assertEquals(RegionTip.TRICEPS_LONG_BEHIND, tip(MuscleGroup.TRICEPS, levels))
    }

    @Test
    fun bicepsBrachialis() {
        val levels = mapOf(MuscleRegion.BICEPS_LONG to 3, MuscleRegion.BICEPS_SHORT to 3, MuscleRegion.BRACHIALIS to 1)
        assertEquals(RegionTip.BICEPS_BRACHIALIS_BEHIND, tip(MuscleGroup.BICEPS, levels))
    }

    @Test
    fun hamstringsInner() {
        val levels = mapOf(MuscleRegion.BICEPS_FEMORIS to 3, MuscleRegion.SEMITENDINOSUS to 1)
        assertEquals(RegionTip.HAMSTRINGS_INNER_BEHIND, tip(MuscleGroup.HAMSTRINGS, levels))
    }

    @Test
    fun missingRegionsCountAsLevelZero() {
        assertEquals(RegionTip.CHEST_UPPER_BEHIND, tip(MuscleGroup.CHEST, mapOf(MuscleRegion.CHEST_MID to 2)))
        assertNull(tip(MuscleGroup.CHEST, emptyMap()))
    }

    @Test
    fun groupsWithoutRules_haveNoTip() {
        assertNull(tip(MuscleGroup.CALVES, mapOf(MuscleRegion.GASTROCNEMIUS to 4, MuscleRegion.SOLEUS to 0)))
    }
}