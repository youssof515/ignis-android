package com.ignis.app.domain.nutrition

import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.Sex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionMathTest {
    private fun inputs(sex: Sex, goal: Goal, activity: ActivityLevel = ActivityLevel.MODERATE, w: Double = 75.0, h: Double = 175.0, age: Int = 28) =
        TargetInputs(w, h, age, sex, activity, goal)

    @Test fun maleBmrAndTdee() {
        val c = TargetCalculator.calculate(inputs(Sex.MALE, Goal.MAINTENANCE))
        assertEquals(1708.75, c.bmr, 1e-9)
        assertEquals(2648.5625, c.tdee, 1e-9)
    }

    @Test fun femaleBmrIs166LowerThanMale() {
        val m = TargetCalculator.bmr(inputs(Sex.MALE, Goal.MAINTENANCE))
        val f = TargetCalculator.bmr(inputs(Sex.FEMALE, Goal.MAINTENANCE))
        assertEquals(166.0, m - f, 1e-9)
    }

    @Test fun maleMuscleGain() {
        val t = TargetCalculator.calculate(inputs(Sex.MALE, Goal.MUSCLE_GAIN)).targets
        assertEquals(2910, t.kcal)
        assertEquals(150, t.proteinG)
        assertEquals(81, t.fatG)
        assertEquals(396, t.carbsG)
        assertTrue(t.auto)
    }

    @Test fun femaleMaintenance() {
        val t = TargetCalculator.calculate(inputs(Sex.FEMALE, Goal.MAINTENANCE)).targets
        assertEquals(2390, t.kcal)
        assertEquals(150, t.proteinG)
        assertEquals(66, t.fatG)
        assertEquals(298, t.carbsG)
    }

    @Test fun fatLossUsesMinus20PercentAnd22gPerKg() {
        val t = TargetCalculator.calculate(inputs(Sex.MALE, Goal.FAT_LOSS, ActivityLevel.SEDENTARY)).targets
        assertEquals(1640, t.kcal)
        assertEquals(165, t.proteinG)
        assertEquals(46, t.fatG)
        assertTrue(t.carbsG in 142..143)
    }

    @Test fun activityFactors() {
        val f = ActivityLevel.entries.map { TargetCalculator.activityFactor(it) }
        assertEquals(listOf(1.2, 1.375, 1.55, 1.725, 1.9), f)
    }

    @Test fun kcalIsRoundedToTen() {
        for (g in Goal.entries) for (a in ActivityLevel.entries) for (s in Sex.entries) {
            assertEquals(0, TargetCalculator.calculate(inputs(s, g, a, w = 67.3, h = 171.0, age = 33)).targets.kcal % 10)
        }
    }

    @Test fun carbsNeverNegative() {
        val c = TargetCalculator.calculate(inputs(Sex.FEMALE, Goal.FAT_LOSS, ActivityLevel.SEDENTARY, w = 200.0, h = 144.0, age = 80))
        assertEquals(0, c.targets.carbsG)
    }

    // --- DaySummary

    @Test fun daySummarySumsAndFractions() {
        val targets = NutritionTargets(2000, 150, 200, 70)
        val s = DaySummary.of(listOf(log("a", kcal = 500.0, p = 30.0), log("b", kcal = 700.0, p = 45.0)), targets)
        assertEquals(1200.0, s.consumed.kcal, 1e-9)
        assertEquals(800, s.kcalLeft)
        assertEquals(0.6f, s.kcalFraction(), 1e-6f)
        assertEquals(0.5f, s.proteinFraction(), 1e-6f)
    }

    @Test fun daySummaryOverTargetClampsFractionAndKcalLeftNegative() {
        val s = DaySummary.of(listOf(log("a", kcal = 2500.0)), NutritionTargets(2000, 150, 200, 70))
        assertEquals(1f, s.kcalFraction(), 0f)
        assertEquals(-500, s.kcalLeft)
    }

    @Test fun daySummaryWithoutTargets() {
        val s = DaySummary.of(listOf(log("a")), null)
        assertNull(s.kcalLeft)
        assertEquals(0f, s.kcalFraction(), 0f)
    }

    // --- adherence

    @Test fun adherenceCountsProteinHitsAtNinetyPercent() {
        val targets = NutritionTargets(2000, 100, 200, 70)
        val logs = listOf(
            log("a", TODAY, p = 90.0, kcal = 1800.0), // exactly 90 % = hit
            log("b", TODAY.minusDays(1), p = 89.0, kcal = 2200.0), // just under
            log("c", TODAY.minusDays(7), p = 200.0), // outside the 7 days
        )
        val a = AdherenceMath.of(logs, targets, TODAY)
        assertEquals(7, a.days.size)
        assertEquals(TODAY.minusDays(6), a.days.first().date)
        assertEquals(TODAY, a.days.last().date)
        assertEquals(1, a.proteinHitDays)
        assertEquals(2, a.loggedDays)
        assertEquals(2000, a.averageKcal)
    }

    @Test fun adherenceWithNothingLogged() {
        val a = AdherenceMath.of(emptyList(), NutritionTargets(2000, 100, 200, 70), TODAY)
        assertEquals(0, a.loggedDays)
        assertNull(a.averageKcal)
        assertEquals(0, a.proteinHitDays)
    }

    @Test fun adherenceWithoutTargetsHasNoHits() {
        val a = AdherenceMath.of(listOf(log("a", p = 500.0)), null, TODAY)
        assertEquals(0, a.proteinHitDays)
        assertEquals(1, a.loggedDays)
    }

    // --- search ordering

    @Test fun rankedFoodIdsFrequentThenRecent() {
        val logs = listOf(
            log("1", TODAY, foodId = "rice"), log("2", TODAY.minusDays(1), foodId = "rice"), log("3", TODAY.minusDays(2), foodId = "rice"),
            log("4", TODAY, foodId = "egg"),
            log("5", TODAY.minusDays(40), foodId = "old"), // too old
            log("6", TODAY, foodId = null), // quick add
        )
        assertEquals(listOf("rice", "egg"), FoodHistory.rankedFoodIds(logs, TODAY))
    }

    @Test fun recentFirstKeepsServerOrderInsideGroups() {
        val results = listOf(food("a", "A"), food("b", "B"), food("c", "C"), food("d", "D"))
        val ordered = FoodHistory.recentFirst(results, listOf("c", "b")).map { it.id }
        assertEquals(listOf("c", "b", "a", "d"), ordered)
    }

    // --- MatchFood

    @Test fun matcherPicksBestOverlap() {
        val foods = listOf(food("1", "Chicken breast, roasted"), food("2", "Chicken shawarma sandwich"), food("3", "Rice"))
        assertEquals("2", FoodMatcher.best("chicken shawarma", foods)?.id)
    }

    @Test fun matcherReturnsNullWithoutCommonWord() {
        assertNull(FoodMatcher.best("labneh", listOf(food("1", "Rice"))))
    }

    @Test fun matcherPrefersExactName() {
        val foods = listOf(food("1", "Bread, white, toasted"), food("2", "Bread"))
        assertEquals("2", FoodMatcher.best("bread", foods)?.id)
    }
}
