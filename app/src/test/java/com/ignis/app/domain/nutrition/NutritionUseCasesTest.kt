package com.ignis.app.domain.nutrition

import com.ignis.app.FakeAthleteProfileRepository
import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeFoodLogScheduler
import com.ignis.app.FakeFoodLogStore
import com.ignis.app.FakeNutritionRepository
import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.Sex
import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.domain.repository.SessionCheck
import com.ignis.app.domain.usecase.CalculateTargetsUseCase
import com.ignis.app.domain.usecase.CopyMealUseCase
import com.ignis.app.domain.usecase.DeleteFoodLogUseCase
import com.ignis.app.domain.usecase.EditFoodLogUseCase
import com.ignis.app.domain.usecase.FoodLogUploader
import com.ignis.app.domain.usecase.LoadFoodLogsUseCase
import com.ignis.app.domain.usecase.LogFoodUseCase
import com.ignis.app.domain.usecase.MatchFoodUseCase
import com.ignis.app.domain.usecase.SearchFoodsUseCase
import com.ignis.app.domain.usecase.SetNutritionTargetsUseCase
import com.ignis.app.domain.usecase.TargetsCalculation
import com.ignis.app.domain.usecase.UploadOutcome
import com.ignis.app.nutritionFailure
import java.time.LocalDate
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NutritionUseCasesTest {
    private val auth = FakeAuthRepository()
    private val repo = FakeNutritionRepository()
    private val store = FakeFoodLogStore()
    private val scheduler = FakeFoodLogScheduler()
    private val uploader = FoodLogUploader(auth, repo, store, testClock)
    private var ids = 0
    private val logFood = LogFoodUseCase(store, uploader, scheduler, testClock) { "id${++ids}" }
    private val u = "user1"

    // --- logging + upload

    @Test fun logWhenOnlineUploadsOnceAndStaysSynced() = runTest {
        val logs = logFood(u, TODAY, MealType.BREAKFAST, listOf(LogItem.OfFood(food("f1", "Labneh", 150.0, 6.0, 4.0, 10.0), 50.0)))
        assertEquals(1, logs.size)
        assertEquals(1, repo.upserts.size)
        assertEquals(75.0, repo.upserts[0].macros.kcal, 1e-9)
        val book = store.load(u)
        assertTrue(book.queue.isEmpty())
        assertEquals(SyncState.SYNCED, book.visible().single().sync)
        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test fun logOfflineStaysPendingAndSchedulesWorker() = runTest {
        repo.upsertResult = { Result.failure(nutritionFailure(NutritionError.NETWORK)) }
        logFood(u, TODAY, MealType.LUNCH, listOf(LogItem.OfFood(food(), 100.0)))
        val book = store.load(u)
        assertEquals(SyncState.PENDING, book.visible().single().sync)
        assertEquals(1, scheduler.scheduled.size)
        // network is back: the worker runs the uploader and the same client id goes up, once
        repo.upsertResult = { Result.success(Unit) }
        assertEquals(UploadOutcome.Uploaded, uploader(u))
        assertEquals(listOf("id1", "id1"), repo.upserts.map { it.clientId })
        assertTrue(store.load(u).queue.isEmpty())
        assertEquals(1, store.load(u).visible().size)
    }

    @Test fun slowConnectionDoesNotFreezeAddAndWorkerFinishesIt() = runTest {
        repo.upsertDelayMs = 60_000
        val logs = logFood(u, TODAY, MealType.LUNCH, listOf(LogItem.OfFood(food(), 100.0)))
        assertEquals(1, logs.size)
        assertTrue("returned after the wait, not after the request", currentTime in 3_000L..10_000L)
        assertEquals(SyncState.PENDING, store.load(u).visible().single().sync)
        assertEquals(1, scheduler.scheduled.size)
        // later the worker uploads the same client id
        repo.upsertDelayMs = 0
        assertEquals(UploadOutcome.Uploaded, uploader(u))
        assertEquals(SyncState.SYNCED, store.load(u).visible().single().sync)
    }

    @Test fun serverErrorAndSignedOutRetryLater() = runTest {
        repo.upsertResult = { Result.failure(nutritionFailure(NutritionError.SERVER)) }
        logFood(u, TODAY, MealType.LUNCH, listOf(LogItem.OfFood(food(), 100.0)))
        assertEquals(UploadOutcome.RetryLater, uploader(u))
        repo.upsertResult = { Result.success(Unit) }
        auth.sessionCheck = SessionCheck.SIGNED_OUT
        assertEquals(UploadOutcome.RetryLater, uploader(u))
        assertTrue(store.load(u).hasPending())
    }

    @Test fun rejectedOlderThanSevenDaysIsKeptWithReasonAndCanBeDeleted() = runTest {
        // a log made on day 7 offline, uploaded after the window moved: the server answers 4xx
        val old = log("x", TODAY.minusDays(8), sync = SyncState.PENDING)
        store.update(u) { it.enqueue(PendingOp(old)) }
        repo.upsertResult = { Result.failure(nutritionFailure(NutritionError.REJECTED)) }
        assertEquals(UploadOutcome.Rejected, uploader(u))
        val shown = store.load(u).visible().single()
        assertEquals(SyncState.REJECTED, shown.sync)
        assertEquals(RejectReason.OLDER_THAN_7_DAYS, shown.rejection)
        // never silently dropped, and not retried again
        repo.upserts.clear()
        assertEquals(UploadOutcome.Uploaded, uploader(u))
        assertTrue(repo.upserts.isEmpty())
        // the athlete deletes it
        DeleteFoodLogUseCase(store, uploader, scheduler)(u, shown)
        assertTrue(store.load(u).visible().isEmpty())
        assertTrue(repo.deletes.isEmpty())
    }

    @Test fun otherRejectionHasOtherReason() = runTest {
        store.update(u) { it.enqueue(PendingOp(log("x", TODAY, sync = SyncState.PENDING))) }
        repo.upsertResult = { Result.failure(nutritionFailure(NutritionError.REJECTED)) }
        uploader(u)
        assertEquals(RejectReason.OTHER, store.load(u).visible().single().rejection)
    }

    @Test fun editedWhileUploadingKeepsTheNewerChange() = runTest {
        val first = log("x", TODAY, grams = 100.0, sync = SyncState.PENDING)
        store.update(u) { it.enqueue(PendingOp(first)) }
        repo.upsertResult = {
            // the athlete edits while the request is in flight
            kotlinx.coroutines.runBlocking { store.update(u) { b -> b.enqueue(PendingOp(first.copy(grams = 200.0))) } }
            Result.success(Unit)
        }
        uploader(u)
        val q = store.load(u).queue.single()
        assertEquals(200.0, q.log.grams!!, 0.0)
    }

    @Test fun logOutsideWindowOrWithBadGramsIsSkipped() = runTest {
        assertTrue(logFood(u, TODAY.minusDays(8), MealType.LUNCH, listOf(LogItem.OfFood(food(), 100.0))).isEmpty())
        assertTrue(logFood(u, TODAY.plusDays(1), MealType.LUNCH, listOf(LogItem.OfFood(food(), 100.0))).isEmpty())
        assertTrue(logFood(u, TODAY, MealType.LUNCH, listOf(LogItem.OfFood(food(), 0.0), LogItem.OfFood(food(), 5000.0))).isEmpty())
        assertTrue(repo.upserts.isEmpty())
    }

    @Test fun listOfItemsInOneCall() = runTest {
        val logs = logFood(u, TODAY, MealType.DINNER, listOf(LogItem.OfFood(food("a"), 100.0), LogItem.OfFood(food("b"), 50.0)), LogSource.SCAN)
        assertEquals(listOf("id1", "id2"), logs.map { it.clientId })
        assertTrue(logs.all { it.source == LogSource.SCAN })
        assertEquals(2, repo.upserts.size)
    }

    @Test fun quickAddHasNoFoodIdNoGramsAndMacrosAsTyped() = runTest {
        val logs = logFood(u, TODAY, MealType.SNACK, listOf(LogItem.Quick("  ", Macros(300.0, 10.0, 40.0, 8.0))))
        val l = logs.single()
        assertNull(l.foodId)
        assertNull(l.grams)
        assertTrue(l.isQuickAdd)
        assertEquals("Quick add", l.foodName)
        assertEquals(300.0, repo.upserts.single().macros.kcal, 0.0)
        assertTrue(logFood(u, TODAY, MealType.SNACK, listOf(LogItem.Quick("x", Macros(6000.0, 0.0, 0.0, 0.0)))).isEmpty())
    }

    // --- edit / delete

    @Test fun editGramsScalesMacrosAndUploads() = runTest {
        val l = logFood(u, TODAY, MealType.LUNCH, listOf(LogItem.OfFood(food(), 100.0))).single()
        val ok = EditFoodLogUseCase(store, uploader, scheduler, testClock)(u, l, grams = 150.0)
        assertTrue(ok)
        assertEquals(300.0, store.load(u).visible().single().macros.kcal, 1e-9)
        assertEquals(150.0, repo.upserts.last().grams!!, 0.0)
    }

    @Test fun cannotEditOlderThanSevenDaysOrQuickGrams() = runTest {
        val edit = EditFoodLogUseCase(store, uploader, scheduler, testClock)
        assertFalse(edit(u, log("old", TODAY.minusDays(8)), grams = 50.0))
        val quick = logFood(u, TODAY, MealType.SNACK, listOf(LogItem.Quick("Bar", Macros(200.0, 5.0, 20.0, 8.0)))).single()
        edit(u, quick, grams = 500.0)
        assertNull(store.load(u).visible().single().grams)
        assertEquals(200.0, store.load(u).visible().single().macros.kcal, 0.0)
    }

    @Test fun deleteOfSyncedLogCallsServerOnce() = runTest {
        val l = logFood(u, TODAY, MealType.LUNCH, listOf(LogItem.OfFood(food(), 100.0))).single()
        DeleteFoodLogUseCase(store, uploader, scheduler)(u, l)
        assertEquals(listOf(l.clientId), repo.deletes)
        assertTrue(store.load(u).visible().isEmpty())
    }

    @Test fun deleteOfNeverUploadedLogDoesNotTouchServer() = runTest {
        repo.upsertResult = { Result.failure(nutritionFailure(NutritionError.NETWORK)) }
        val l = logFood(u, TODAY, MealType.LUNCH, listOf(LogItem.OfFood(food(), 100.0))).single()
        DeleteFoodLogUseCase(store, uploader, scheduler)(u, l)
        assertTrue(repo.deletes.isEmpty())
        assertTrue(store.load(u).visible().isEmpty())
    }

    // --- copy meal

    @Test fun copyYesterdaysMealMakesNewIdsForToday() = runTest {
        store.update(u) { it.copy(synced = listOf(
            log("y1", TODAY.minusDays(1), MealType.LUNCH), log("y2", TODAY.minusDays(1), MealType.LUNCH),
            log("y3", TODAY.minusDays(1), MealType.DINNER), log("t1", TODAY, MealType.LUNCH),
        )) }
        val n = CopyMealUseCase(store, logFood, testClock)(u, TODAY.minusDays(1), MealType.LUNCH)
        assertEquals(2, n)
        val today = store.load(u).logsOn(TODAY).filter { it.meal == MealType.LUNCH }
        assertEquals(3, today.size)
        assertTrue("t1" in today.map { it.clientId })
        assertTrue(repo.upserts.none { it.clientId == "y1" || it.clientId == "y2" })
        assertEquals(2, repo.upserts.size)
    }

    // --- load + search + match + targets

    @Test fun loadReplacesRangeAndKeepsQueue() = runTest {
        store.update(u) { it.enqueue(PendingOp(log("q", TODAY, sync = SyncState.PENDING))) }
        repo.logsResult = Result.success(listOf(log("s1", TODAY.minusDays(1))))
        val r = LoadFoodLogsUseCase(repo, store, testClock)(u, TODAY.minusDays(7), TODAY)
        assertNull(r.error)
        assertEquals(setOf("s1", "q"), r.book.visible().map { it.clientId }.toSet())
    }

    @Test fun loadOfflineReturnsSavedCopyAndError() = runTest {
        store.update(u) { it.copy(synced = listOf(log("s1"))) }
        repo.logsResult = Result.failure(nutritionFailure(NutritionError.NETWORK))
        val r = LoadFoodLogsUseCase(repo, store, testClock)(u, TODAY.minusDays(7), TODAY)
        assertEquals(1, r.book.visible().size)
        assertEquals(NutritionError.NETWORK, (r.error as NutritionException).error)
    }

    @Test fun searchPutsUsualFoodsFirstAndEmptyQueryShowsOnlyUsual() = runTest {
        store.update(u) { it.copy(synced = listOf(log("1", foodId = "c"))) }
        repo.searchResult = Result.success(listOf(food("a"), food("b"), food("c")))
        repo.byIds = Result.success(listOf(food("c")))
        val search = SearchFoodsUseCase(repo, store, testClock)
        assertEquals(listOf("c", "a", "b"), search(u, "chi").getOrThrow().map { it.id })
        assertEquals(listOf("c"), search(u, "").getOrThrow().map { it.id })
        assertEquals(listOf("chi"), repo.searches)
    }

    @Test fun matchFoodUsesSearchAndMatcher() = runTest {
        repo.searchResult = Result.success(listOf(food("1", "Rice"), food("2", "Chicken shawarma")))
        assertEquals("2", MatchFoodUseCase(repo)("chicken shawarma").getOrThrow()?.id)
    }

    @Test fun setTargetsValidatesRangeAndPassesAutoFlag() = runTest {
        val set = SetNutritionTargetsUseCase(repo)
        assertTrue(set("a", NutritionTargets(700, 100, 100, 50)).isFailure)
        assertTrue(set("a", NutritionTargets(2000, 150, 200, 60, auto = true)).isSuccess)
        assertTrue(repo.setTargetsCalls.single().third)
    }

    private val profile = AthleteProfile("a", LocalDate.of(1998, 12, 6), Sex.MALE, 175.0, Experience.INTERMEDIATE, ActivityLevel.MODERATE, 4, Goal.MAINTENANCE)

    @Test fun calculateNeedsWeightThenUsesOverrideOrLatest() = runTest {
        val profiles = FakeAthleteProfileRepository().apply { this.profile = Result.success(this@NutritionUseCasesTest.profile) }
        val calc = CalculateTargetsUseCase(profiles, testClock)
        assertEquals(TargetsCalculation.NeedsWeight, calc("a"))
        val withOverride = calc("a", 75.0) as TargetsCalculation.Ready
        assertEquals(28, withOverride.calculation.inputs.ageYears)
        assertEquals(2650, withOverride.calculation.targets.kcal)
        profiles.history = Result.success(listOf(WeightEntry(TODAY.minusDays(30), 90.0), WeightEntry(TODAY.minusDays(2), 75.0)))
        assertEquals(75.0, (calc("a") as TargetsCalculation.Ready).calculation.inputs.weightKg, 0.0)
    }

    @Test fun calculateWithoutProfileNeedsProfile() = runTest {
        assertEquals(TargetsCalculation.NeedsProfile, CalculateTargetsUseCase(FakeAthleteProfileRepository(), testClock)("a", 70.0))
    }
}
