package com.ignis.app.feature.coach

import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeDashboardRepository
import com.ignis.app.domain.model.AthleteSummary
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.usecase.BuildCoachDashboardUseCase
import com.ignis.app.domain.usecase.GetCoachDashboardUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.SignOutUseCase
import com.ignis.app.feature.coach.home.CoachHomeContent
import com.ignis.app.feature.coach.home.CoachHomeViewModel
import com.ignis.app.feature.coach.home.relativeDay
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoachHomeViewModelTest {

    private val auth = FakeAuthRepository().apply {
        state.value = AuthState.SignedIn(UserProfile("1", UserRole.COACH, "Alex Coach"))
    }
    private val repo = FakeDashboardRepository()
    private val clock = Clock.fixed(Instant.parse("2026-11-17T19:30:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.of(2026, 11, 17)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): CoachHomeViewModel {
        val vm = CoachHomeViewModel(
            ObserveAuthStateUseCase(auth),
            SignOutUseCase(auth),
            GetCoachDashboardUseCase(repo),
            BuildCoachDashboardUseCase(),
            clock,
        )
        backgroundScope.launch { vm.uiState.collect { } }
        runCurrent()
        return vm
    }

    private val sam = AthleteSummary("2", "Sam Athlete", Instant.parse("2026-11-16T09:00:00Z"), true, today, 81.9, 1)

    @Test
    fun loading_thenContent() = runTest {
        repo.result = Result.success(listOf(sam))
        val vm = viewModel()
        assertEquals(CoachHomeContent.Loading, vm.uiState.value.content)

        vm.onScreenShown()
        runCurrent()

        val content = vm.uiState.value.content as CoachHomeContent.Content
        assertEquals(1, content.dashboard.activeAthletes)
        assertEquals("Alex Coach", content.coachName)
        assertEquals(listOf(sam), content.dashboard.recentWeighIns)
        assertEquals(today, vm.uiState.value.today)
        assertTrue(vm.uiState.value.playIntro)
    }

    @Test
    fun greeting_usesTimeOfDayAndFirstName() = runTest {
        val vm = viewModel()
        assertEquals("Good evening, Alex", vm.uiState.value.greeting) // 19:30 UTC
    }

    @Test
    fun introPlaysOnlyOnce() = runTest {
        repo.result = Result.success(listOf(sam))
        val vm = viewModel()
        vm.onScreenShown(); runCurrent()
        assertTrue(vm.uiState.value.playIntro)

        vm.onIntroPlayed(); runCurrent()
        vm.onScreenShown(); runCurrent()

        assertFalse(vm.uiState.value.playIntro)
    }

    @Test
    fun repositoryError_showsErrorState_andRetryRecovers() = runTest {
        repo.result = Result.failure(RuntimeException("offline"))
        val vm = viewModel()
        vm.onScreenShown(); runCurrent()
        assertTrue(vm.uiState.value.content is CoachHomeContent.Error)

        repo.result = Result.success(listOf(sam))
        vm.onRetry(); runCurrent()

        assertTrue(vm.uiState.value.content is CoachHomeContent.Content)
    }

    @Test
    fun emptyList_showsEmptyState() = runTest {
        repo.result = Result.success(emptyList())
        val vm = viewModel()
        vm.onScreenShown(); runCurrent()
        assertEquals(CoachHomeContent.Empty, vm.uiState.value.content)
        assertFalse(vm.uiState.value.playIntro)
    }

    @Test
    fun refreshFailure_keepsExistingContent() = runTest {
        repo.result = Result.success(listOf(sam))
        val vm = viewModel()
        vm.onScreenShown(); runCurrent()

        repo.result = Result.failure(RuntimeException("offline"))
        vm.onRefresh(); runCurrent()

        assertTrue(vm.uiState.value.content is CoachHomeContent.Content)
        assertFalse(vm.uiState.value.isRefreshing)
    }

    @Test
    fun relativeDay_text() {
        assertEquals("today", relativeDay(today, today))
        assertEquals("yesterday", relativeDay(today.minusDays(1), today))
        assertEquals("3 days ago", relativeDay(today.minusDays(3), today))
    }
}