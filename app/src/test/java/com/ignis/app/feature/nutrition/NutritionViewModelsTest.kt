package com.ignis.app.feature.nutrition

import androidx.lifecycle.SavedStateHandle
import com.ignis.app.FakeAthleteProfileRepository
import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeFoodLogScheduler
import com.ignis.app.FakeFoodLogStore
import com.ignis.app.FakeNutritionRepository
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.nutrition.NutritionTargets
import com.ignis.app.domain.nutrition.TODAY
import com.ignis.app.domain.nutrition.food
import com.ignis.app.domain.nutrition.log
import com.ignis.app.domain.nutrition.testClock
import com.ignis.app.domain.usecase.CalculateTargetsUseCase
import com.ignis.app.domain.usecase.CreateCustomFoodUseCase
import com.ignis.app.domain.usecase.FoodLogUploader
import com.ignis.app.domain.usecase.GetAthleteLogsUseCase
import com.ignis.app.domain.usecase.GetNutritionTargetsUseCase
import com.ignis.app.domain.usecase.LogFoodUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.SearchFoodsUseCase
import com.ignis.app.domain.usecase.SetNutritionTargetsUseCase
import com.ignis.app.feature.athlete.nutrition.AddFoodViewModel
import com.ignis.app.feature.coach.nutrition.CoachNutritionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NutritionViewModelsTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repo = FakeNutritionRepository()
    private val auth = FakeAuthRepository()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun coachVm() = CoachNutritionViewModel(
        SavedStateHandle(mapOf("athleteId" to "ath1")),
        GetNutritionTargetsUseCase(repo), SetNutritionTargetsUseCase(repo),
        CalculateTargetsUseCase(FakeAthleteProfileRepository(), testClock), GetAthleteLogsUseCase(repo), testClock,
    )

    @Test fun coachSeesTargetsAdherenceAndTodayLogReadOnly() {
        repo.targetsResult = Result.success(NutritionTargets(2000, 150, 200, 60))
        repo.logsResult = Result.success(listOf(log("a", TODAY, p = 140.0), log("b", TODAY.minusDays(2), p = 10.0)))
        val vm = coachVm()
        vm.load()
        val s = vm.uiState.value
        assertEquals("2000", s.kcal)
        assertEquals(listOf("a"), s.todayLogs.map { it.clientId })
        assertEquals(1, s.adherence!!.proteinHitDays)
        assertEquals(2, s.adherence!!.loggedDays)
        assertEquals(7, s.bars!!.bars.size)
        assertNotNull(s.bars!!.targetLine)
        // the coach screen can't change a log: nothing was sent to the server
        assertTrue(repo.upserts.isEmpty() && repo.deletes.isEmpty())
    }

    @Test fun coachSavesEditedTargetsAndAutoFlagOnlyWhenUnchanged() {
        val vm = coachVm()
        vm.load()
        vm.onFieldChange(kcal = "2200", protein = "160", carbs = "250", fat = "70")
        vm.onSave()
        val (id, t, auto) = repo.setTargetsCalls.single()
        assertEquals("ath1", id)
        assertEquals(NutritionTargets(2200, 160, 250, 70, false), t)
        assertEquals(false, auto)
        assertEquals("Saved", vm.uiState.value.saveMessage)
    }

    @Test fun coachRejectsBadNumbersWithoutCallingServer() {
        val vm = coachVm()
        vm.load()
        vm.onFieldChange(kcal = "100", protein = "1", carbs = "1", fat = "1")
        vm.onSave()
        assertTrue(repo.setTargetsCalls.isEmpty())
        assertNotNull(vm.uiState.value.saveMessage)
    }

    @Test fun coachAutoCalculateWithoutProfileShowsMessage() {
        val vm = coachVm()
        vm.onAutoCalculate()
        assertNotNull(vm.uiState.value.calcMessage)
        assertNull(vm.uiState.value.calculation)
    }

    private fun addVm(): AddFoodViewModel {
        auth.state.value = AuthState.SignedIn(UserProfile("u1", UserRole.ATHLETE, "Sam", Gender.FEMALE))
        val store = FakeFoodLogStore()
        val uploader = FoodLogUploader(auth, repo, store, testClock)
        return AddFoodViewModel(
            SavedStateHandle(mapOf("date" to TODAY.toString(), "meal" to "lunch")),
            ObserveAuthStateUseCase(auth), SearchFoodsUseCase(repo, store, testClock),
            LogFoodUseCase(store, uploader, FakeFoodLogScheduler(), testClock), CreateCustomFoodUseCase(repo),
        )
    }

    @Test fun searchIsDebouncedAndOnlyLastQueryRuns() {
        repo.searchResult = Result.success(listOf(food("a", "Chicken shawarma")))
        val vm = addVm()
        dispatcher.scheduler.runCurrent()
        vm.onQueryChange("ch")
        dispatcher.scheduler.advanceTimeBy(100)
        vm.onQueryChange("chi")
        dispatcher.scheduler.advanceTimeBy(200)
        assertTrue(repo.searches.isEmpty())
        dispatcher.scheduler.advanceTimeBy(150)
        dispatcher.scheduler.runCurrent()
        assertEquals(listOf("chi"), repo.searches)
        assertEquals(listOf("a"), vm.uiState.value.results.map { it.id })
    }

    @Test fun addingAFoodLogsItAndFinishes() {
        val vm = addVm()
        dispatcher.scheduler.runCurrent()
        vm.onPick(food("a", "Rice", kcal = 130.0))
        vm.onAmountChange("200")
        vm.onAdd()
        assertTrue(vm.uiState.value.done)
        assertEquals(260.0, repo.upserts.single().macros.kcal, 1e-9)
    }

    @Test fun quickAddSendsNoFoodId() {
        val vm = addVm()
        dispatcher.scheduler.runCurrent()
        vm.onOpenQuick()
        vm.onQuickChange(name = "Bar", kcal = "250", protein = "10")
        vm.onAdd()
        val sent = repo.upserts.single()
        assertNull(sent.foodId)
        assertNull(sent.grams)
        assertEquals(250.0, sent.macros.kcal, 0.0)
    }
}
