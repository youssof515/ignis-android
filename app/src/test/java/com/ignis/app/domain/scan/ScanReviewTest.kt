package com.ignis.app.domain.scan

import com.ignis.app.FakeNutritionRepository
import com.ignis.app.FakePhotoCompressor
import com.ignis.app.FakeScanRepository
import com.ignis.app.domain.nutrition.Macros
import com.ignis.app.domain.nutrition.NutritionError
import com.ignis.app.domain.nutrition.NutritionException
import com.ignis.app.domain.nutrition.food
import com.ignis.app.domain.usecase.MatchFoodUseCase
import com.ignis.app.domain.usecase.ScanFoodUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanReviewTest {
    private val hummus = food("h", "Hummus", kcal = 166.0, p = 8.0, c = 14.0, f = 10.0)
    private val pita = food("p", "Bread, pita, white", kcal = 275.0, p = 9.1, c = 55.7, f = 1.2)
    private val chicken = food("c", "Chicken, broiler", kcal = 215.0, p = 18.6, c = 0.0, f = 15.1)

    // ------------------------------------------------------------------ the "Check this" rule

    @Test fun checkThisRule() {
        assertEquals(ReviewChip.HIGH, ScanReviewRules.chip(AiConfidence.HIGH, hummus, 1.5))
        assertEquals(ReviewChip.MEDIUM, ScanReviewRules.chip(AiConfidence.MEDIUM, hummus, 0.9))
        assertEquals(ReviewChip.CHECK, ScanReviewRules.chip(AiConfidence.LOW, hummus, 1.5))
        assertEquals(ReviewChip.CHECK, ScanReviewRules.chip(AiConfidence.HIGH, null, 0.0))
        assertEquals(ReviewChip.CHECK, ScanReviewRules.chip(AiConfidence.HIGH, chicken, 0.4))
        assertEquals(ReviewChip.HIGH, ScanReviewRules.chip(AiConfidence.HIGH, pita, ScanReviewRules.WEAK_MATCH))
    }

    // ------------------------------------------------------------------ totals + Log rule

    private fun row(key: String, f: com.ignis.app.domain.nutrition.Food?, g: Double?) = ReviewItem(key, key, f, g, ReviewChip.HIGH)

    @Test fun totalsAddUpTheReadyRows() {
        val items = listOf(row("a", hummus, 150.0), row("b", pita, 60.0))
        // 166*1.5 = 249, 275*0.6 = 165 -> 414 kcal; protein 12 + 5.5 (5.46 rounded like the server)
        assertEquals(Macros(414.0, 17.5, 21.0 + 33.4, 15.0 + 0.7), ScanTotals.of(items))
        assertTrue(ScanTotals.canLog(items))
    }

    @Test fun rowsWithoutAFoodOrWithBadGramsDontCountAndBlockLogging() {
        val items = listOf(row("a", hummus, 100.0), row("b", null, 50.0), row("c", pita, 0.0), row("d", pita, null), row("e", pita, 3001.0))
        assertEquals(166.0, ScanTotals.of(items).kcal, 0.0)
        assertFalse(ScanTotals.canLog(items))
        assertFalse(ScanTotals.canLog(emptyList()))
        assertTrue(ScanTotals.canLog(items.take(1)))
    }

    // ------------------------------------------------------------------ ScanFood: compress -> scan -> MatchFood

    @Test fun scanMapsEveryItemToItsBestFoodAndFlagsWhatNeedsChecking() = runTest {
        val nutrition = FakeNutritionRepository().apply { searchResult = Result.success(listOf(chicken, hummus, pita)) }
        val scanRepo = FakeScanRepository().apply {
            scanResult = Result.success(
                ScanResult(
                    listOf(
                        ScannedItem("hummus", 150.0, AiConfidence.HIGH),
                        ScannedItem("pita bread", 60.0, AiConfidence.LOW),
                        ScannedItem("chicken shawarma sandwich", 250.0, AiConfidence.HIGH),
                        ScannedItem("labneh", 40.0, AiConfidence.HIGH),
                    ),
                    6,
                ),
            )
        }
        val compressor = FakePhotoCompressor()
        val outcome = ScanFoodUseCase(compressor, scanRepo, MatchFoodUseCase(nutrition))("content://photo/1").getOrThrow()

        assertEquals(listOf("content://photo/1"), compressor.uris)
        assertEquals(1, scanRepo.scans.size)
        assertEquals(6, outcome.scansLeft)
        val byName = outcome.items.associateBy { it.scannedName }
        assertEquals(hummus, byName["hummus"]!!.food)
        assertEquals(ReviewChip.HIGH, byName["hummus"]!!.chip)
        assertEquals(150.0, byName["hummus"]!!.grams!!, 0.0)
        // a good match, but the AI wasn't sure
        assertEquals(pita, byName["pita bread"]!!.food)
        assertEquals(ReviewChip.CHECK, byName["pita bread"]!!.chip)
        // only "chicken" in common: weak match
        assertEquals(chicken, byName["chicken shawarma sandwich"]!!.food)
        assertEquals(ReviewChip.CHECK, byName["chicken shawarma sandwich"]!!.chip)
        // nothing in common: no food, must be picked or removed
        assertNull(byName["labneh"]!!.food)
        assertEquals(ReviewChip.CHECK, byName["labneh"]!!.chip)
        assertEquals(listOf("scan-0", "scan-1", "scan-2", "scan-3"), outcome.items.map { it.key })
    }

    @Test fun aFailedMatchLeavesTheRowWithoutAFood() = runTest {
        val nutrition = FakeNutritionRepository().apply { searchResult = Result.failure(NutritionException(NutritionError.NETWORK)) }
        val scanRepo = FakeScanRepository().apply { scanResult = Result.success(ScanResult(listOf(ScannedItem("hummus", 150.0, AiConfidence.HIGH)), 5)) }
        val row = ScanFoodUseCase(FakePhotoCompressor(), scanRepo, MatchFoodUseCase(nutrition))("u").getOrThrow().items.single()
        assertNull(row.food)
        assertEquals(ReviewChip.CHECK, row.chip)
    }

    @Test fun aPhotoThatCantBeReadIsNeverSent() = runTest {
        val scanRepo = FakeScanRepository()
        val compressor = FakePhotoCompressor().apply { result = Result.failure(IllegalStateException("decode")) }
        val e = ScanFoodUseCase(compressor, scanRepo, MatchFoodUseCase(FakeNutritionRepository()))("u").exceptionOrNull() as ScanException
        assertEquals(ScanError.BAD_PHOTO, e.error)
        assertTrue(scanRepo.scans.isEmpty())
    }

    @Test fun serverErrorsPassThrough() = runTest {
        val scanRepo = FakeScanRepository().apply { scanResult = Result.failure(ScanException(ScanError.DAILY_LIMIT)) }
        val e = ScanFoodUseCase(FakePhotoCompressor(), scanRepo, MatchFoodUseCase(FakeNutritionRepository()))("u").exceptionOrNull() as ScanException
        assertEquals(ScanError.DAILY_LIMIT, e.error)
    }

    @Test fun discardPhotosDeletesTheCameraLeftovers() {
        val compressor = FakePhotoCompressor()
        ScanFoodUseCase(compressor, FakeScanRepository(), MatchFoodUseCase(FakeNutritionRepository())).discardPhotos()
        assertEquals(1, compressor.discarded)
    }
}
