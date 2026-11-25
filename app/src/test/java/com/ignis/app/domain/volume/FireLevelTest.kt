package com.ignis.app.domain.volume

import org.junit.Assert.assertEquals
import org.junit.Test

class FireLevelTest {

    private fun level(percent: Int) = FireLevel.of(done = percent.toDouble(), target = 100.0).level

    @Test
    fun thresholds() {
        assertEquals(0, level(0))
        assertEquals(1, level(1))
        assertEquals(1, level(34))
        assertEquals(2, level(35))
        assertEquals(2, level(69))
        assertEquals(3, level(70))
        assertEquals(3, level(99))
        assertEquals(4, level(100))
        assertEquals(4, level(150))
    }

    @Test
    fun noTarget_isAsh() {
        assertEquals(FireLevel.ASH, FireLevel.of(10.0, null))
        assertEquals(FireLevel.ASH, FireLevel.of(10.0, 0.0))
        assertEquals(FireLevel.ASH, FireLevel.of(10.0, -3.0))
    }

    @Test
    fun nothingDone_isAsh() {
        assertEquals(FireLevel.ASH, FireLevel.of(0.0, 12.0))
        assertEquals(FireLevel.ASH, FireLevel.of(-1.0, 12.0))
    }

    @Test
    fun names() {
        assertEquals(listOf("Ash", "Embers", "Warming", "Burning", "On fire"), FireLevel.entries.map { it.displayName })
    }

    @Test
    fun realisticSetCounts() {
        // target 10 sets: 3 -> 30% embers, 6 -> 60% warming, 9 -> 90% burning, 10 -> on fire
        assertEquals(FireLevel.EMBERS, FireLevel.of(3.0, 10.0))
        assertEquals(FireLevel.WARMING, FireLevel.of(6.0, 10.0))
        assertEquals(FireLevel.BURNING, FireLevel.of(9.0, 10.0))
        assertEquals(FireLevel.ON_FIRE, FireLevel.of(10.0, 10.0))
    }

    @Test
    fun regionLevel_usesTheRegionsShareOfTheMuscleTarget() {
        // chest has 3 regions: target 12 -> each region's share is 4.
        assertEquals(FireLevel.ON_FIRE, FireLevel.ofRegion(MuscleRegion.CHEST_MID, 4.0, 12.0))
        assertEquals(FireLevel.WARMING, FireLevel.ofRegion(MuscleRegion.CHEST_UPPER, 2.0, 12.0))
        // front delts are a region of themselves: the share is the whole target
        assertEquals(FireLevel.EMBERS, FireLevel.ofRegion(MuscleRegion.FRONT_DELTS, 3.0, 12.0))
        assertEquals(FireLevel.ASH, FireLevel.ofRegion(MuscleRegion.CHEST_UPPER, 5.0, null))
    }

    @Test
    fun fromLevel_clamps() {
        assertEquals(FireLevel.ASH, FireLevel.fromLevel(-3))
        assertEquals(FireLevel.ON_FIRE, FireLevel.fromLevel(9))
        assertEquals(FireLevel.BURNING, FireLevel.fromLevel(3))
    }
}