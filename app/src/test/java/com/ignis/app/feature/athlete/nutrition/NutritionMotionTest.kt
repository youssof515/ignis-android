package com.ignis.app.feature.athlete.nutrition

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.geometry.Offset
import com.ignis.app.domain.nutrition.DaySummary
import com.ignis.app.domain.nutrition.Macros
import com.ignis.app.domain.nutrition.NutritionTargets
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionMotionTest {

    private val day = LocalDate.of(2026, 12, 22)
    private val targets = NutritionTargets(kcal = 2000, proteinG = 150, carbsG = 200, fatG = 60)

    private fun assertNear(expected: Offset, actual: Offset?) {
        requireNotNull(actual)
        assertEquals(expected.x, actual.x, 0.01f)
        assertEquals(expected.y, actual.y, 0.01f)
    }

    // ------------------------------------------------------------------ targets

    @Test
    fun ringFractionIsClampedAndFullOverTarget() {
        assertEquals(0f, NutritionMotion.ringFraction(0f, 2000), 0f)
        assertEquals(0.5f, NutritionMotion.ringFraction(1000f, 2000), 0.0001f)
        assertEquals(1f, NutritionMotion.ringFraction(2000f, 2000), 0f)
        assertEquals(1f, NutritionMotion.ringFraction(2600f, 2000), 0f)
        assertEquals(0f, NutritionMotion.ringFraction(-50f, 2000), 0f)
    }

    @Test
    fun noTargetMeansAnEmptyRing() {
        assertEquals(0f, NutritionMotion.ringFraction(800f, null), 0f)
        assertEquals(0f, NutritionMotion.ringFraction(800f, 0), 0f)
    }

    @Test
    fun frameFractionsAreClampedAndOverTargetIsFull() {
        val over = DaySummary(Macros(kcal = 2500.0, proteinG = 180.0, carbsG = 100.0, fatG = 90.0), targets)
        val f = NutritionFrame.of(day, over)
        assertEquals(2500f, f.consumedKcal, 0f)
        assertEquals(1f, NutritionMotion.ringFraction(f.consumedKcal, f.targetKcal), 0f)
        assertEquals(1f, f.protein, 0f)
        assertEquals(0.5f, f.carbs, 0.0001f)
        assertEquals(1f, f.fat, 0f)
    }

    // ------------------------------------------------------------------ leading dot

    @Test
    fun dotIsHiddenOnAnEmptyRing() {
        assertNull(NutritionMotion.dotPosition(0f, Offset(100f, 100f), 50f))
    }

    @Test
    fun dotRidesTheTipClockwiseFromTheTop() {
        val c = Offset(100f, 100f)
        assertNear(Offset(150f, 100f), NutritionMotion.dotPosition(0.25f, c, 50f))
        assertNear(Offset(100f, 150f), NutritionMotion.dotPosition(0.5f, c, 50f))
        assertNear(Offset(100f, 50f), NutritionMotion.dotPosition(1f, c, 50f))
    }

    @Test
    fun overTargetTheDotSitsAtTheTop() {
        assertNear(Offset(100f, 50f), NutritionMotion.dotPosition(1.3f, Offset(100f, 100f), 50f))
    }

    // ------------------------------------------------------------------ centre number

    @Test
    fun centreCountsKcalLeftThenOverAndEatenWithoutTarget() {
        assertEquals(NutritionMotion.Center(2000, NutritionMotion.CenterLabel.LEFT), NutritionMotion.center(0f, 2000))
        assertEquals(NutritionMotion.Center(507, NutritionMotion.CenterLabel.LEFT), NutritionMotion.center(1493.4f, 2000))
        assertEquals(NutritionMotion.Center(0, NutritionMotion.CenterLabel.LEFT), NutritionMotion.center(2000f, 2000))
        assertEquals(NutritionMotion.Center(210, NutritionMotion.CenterLabel.OVER), NutritionMotion.center(2210f, 2000))
        assertEquals(NutritionMotion.Center(800, NutritionMotion.CenterLabel.EATEN), NutritionMotion.center(800f, null))
    }

    @Test
    fun whenTheTargetFirstAppearsTheRingFillsFromZero() {
        val noTarget = NutritionFrame(day, 1200f, null, 0f, 0f, 0f)
        val withTarget = NutritionFrame(day, 1200f, 2000, 0.3f, 0.4f, 0.5f)
        assertEquals(0f, NutritionMotion.startConsumed(noTarget, 1200f, withTarget), 0f)
        assertEquals(0f, NutritionMotion.startConsumed(NutritionFrame.EMPTY, 0f, withTarget), 0f)
        // A log on the same day goes on from what is on screen.
        assertEquals(1200f, NutritionMotion.startConsumed(withTarget, 1200f, withTarget.copy(consumedKcal = 1500f)), 0f)
    }

    @Test
    fun theFirstOpenWaitsForTheTargetsButNotWhenOffline() {
        assertTrue(NutritionMotion.waitForData(isLoading = true, targetsKnown = false, loadFailed = false))
        assertTrue(NutritionMotion.waitForData(isLoading = false, targetsKnown = false, loadFailed = false))
        assertFalse(NutritionMotion.waitForData(isLoading = false, targetsKnown = true, loadFailed = false))
        // Offline: the logs failed to load, the targets will not come either.
        assertFalse(NutritionMotion.waitForData(isLoading = false, targetsKnown = false, loadFailed = true))
    }

    @Test
    fun theCentreIsBlankUntilTheFirstChangeStarts() = runTest {
        val anim = NutritionAnimation(NutritionFrame.EMPTY)
        assertFalse(anim.started)
        anim.goTo(NutritionFrame(day, 1500f, 2000, 0.4f, 0.6f, 1f), animate = false)
        assertTrue(anim.started)
        // A screen restored after Add food / Scan shows its number at once.
        assertTrue(NutritionAnimation(NutritionFrame(day, 1500f, 2000, 0.4f, 0.6f, 1f)).started)
    }

    // ------------------------------------------------------------------ timing

    @Test
    fun sameDayChangesAreFullAndSwitchingDaysIsQuick() {
        assertEquals(NutritionMotion.Style.FULL, NutritionMotion.style(null, day))
        assertEquals(NutritionMotion.Style.FULL, NutritionMotion.style(day, day))
        assertEquals(NutritionMotion.Style.DAY_SWITCH, NutritionMotion.style(day, day.minusDays(1)))
    }

    @Test
    fun barsStartHalfWayThroughTheRingStaggeredProteinCarbsFat() {
        val full = NutritionMotion.Style.FULL
        assertEquals(375, NutritionMotion.barDelayMs(full, 0))
        assertEquals(505, NutritionMotion.barDelayMs(full, 1))
        assertEquals(635, NutritionMotion.barDelayMs(full, 2))
        assertEquals(750, NutritionMotion.ringMs(full))
        assertEquals(750, NutritionMotion.barMs(full))
        assertTrue(NutritionMotion.pops(full))
    }

    @Test
    fun switchingDaysHasNoStaggerAndNoPop() {
        val quick = NutritionMotion.Style.DAY_SWITCH
        assertEquals(listOf(0, 0, 0), (0..2).map { NutritionMotion.barDelayMs(quick, it) })
        assertEquals(350, NutritionMotion.ringMs(quick))
        assertEquals(350, NutritionMotion.barMs(quick))
        assertFalse(NutritionMotion.pops(quick))
    }

    // ------------------------------------------------------------------ "Remove animations"

    @Test
    fun removeAnimationsMeansJumpToTheEnd() {
        assertFalse(NutritionMotion.shouldAnimate(0f))
        assertTrue(NutritionMotion.shouldAnimate(0.5f))
        assertTrue(NutritionMotion.shouldAnimate(1f))
    }

    @Test
    fun withoutAnimationTheValuesAreFinalAtOnce() = runTest {
        val anim = NutritionAnimation(NutritionFrame.EMPTY)
        val to = NutritionFrame(day, 1500f, 2000, 0.4f, 0.6f, 1f)
        anim.goTo(to, animate = false)
        assertEquals(1500f, anim.consumed.value, 0f)
        assertEquals(2000, anim.target)
        assertEquals(0.4f, anim.protein.value, 0f)
        assertEquals(0.6f, anim.carbs.value, 0f)
        assertEquals(1f, anim.fat.value, 0f)
        assertEquals(1f, anim.pop.value, 0f)
        assertEquals(to, anim.shown)
    }

    // ------------------------------------------------------------------ back from Add food / Scan

    @Test
    fun aRestoredScreenStartsFromTheValuesLastShown() = runTest {
        val anim = NutritionAnimation(NutritionFrame.EMPTY)
        val shown = NutritionFrame(day, 1500f, 2000, 0.4f, 0.6f, 1f)
        anim.goTo(shown, animate = false)
        val saved = with(NutritionAnimation.Saver) { SaverScope { true }.save(anim) }!!
        val restored = NutritionAnimation.Saver.restore(saved)!!
        assertEquals(shown, restored.shown)
        assertEquals(1500f, restored.consumed.value, 0f)
        assertEquals(2000, restored.target)
        assertEquals(0.6f, restored.carbs.value, 0f)
    }

    @Test
    fun theFirstOpenStartsEmpty() {
        val restored = NutritionAnimation.Saver.restore(with(NutritionAnimation.Saver) { SaverScope { true }.save(NutritionAnimation(NutritionFrame.EMPTY)) }!!)!!
        assertNull(restored.shown.date)
        assertNull(restored.target)
        assertEquals(0f, restored.consumed.value, 0f)
    }
}
