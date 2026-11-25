package com.ignis.app.feature.athlete

import com.ignis.app.FakeAuthRepository
import com.ignis.app.core.designsystem.firemap.FireBodyView
import com.ignis.app.data.sample.SampleTrainingDataSource
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.volume.FireLevel
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.MuscleRegion
import com.ignis.app.domain.volume.RegionTip
import com.ignis.app.feature.athlete.progress.FireMapViewModel
import com.ignis.app.feature.athlete.progress.sentence
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FireMapViewModelTest {

    private val auth = FakeAuthRepository().apply {
        state.value = AuthState.SignedIn(UserProfile("9", UserRole.ATHLETE, "Sam"))
    }
    private val clock = Clock.fixed(Instant.parse("2026-11-18T10:00:00Z"), ZoneOffset.UTC) // a Wednesday

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = FireMapViewModel(ObserveAuthStateUseCase(auth), SampleTrainingDataSource(), clock)

    @Test
    fun defaultsToChestOnTheFront() = runTest {
        val vm = viewModel()
        assertEquals(MuscleGroup.CHEST, vm.uiState.value.selectedGroup)
        assertEquals(FireBodyView.FRONT, vm.uiState.value.view)
        assertTrue(vm.uiState.value.isLoading)

        vm.onScreenShown()

        val s = vm.uiState.value
        assertFalse(s.isLoading)
        assertEquals(2, s.regionLevels[MuscleRegion.CHEST_UPPER])
        assertEquals(4, s.regionLevels[MuscleRegion.CHEST_MID])
        assertEquals(RegionTip.CHEST_UPPER_BEHIND, s.tip) // upper 2 vs mid 4
        assertEquals("THIS WEEK \u00B7 16\u201322 NOV", s.weekLabel)
    }

    @Test
    fun selectingAGroup_updatesTheDetail() = runTest {
        val vm = viewModel()
        vm.onScreenShown()

        vm.onGroupSelected("shoulders")

        val s = vm.uiState.value
        assertEquals(MuscleGroup.SHOULDERS, s.selectedGroup)
        assertEquals(RegionTip.DELTS_SIDE_REAR_BEHIND, s.tip)
        assertEquals(8.0, s.selectedWeek.done, 1e-9)   // front 6 + side 1 + rear 1
        assertEquals(20.0, s.selectedWeek.planned, 1e-9)
    }

    @Test
    fun unknownGroupId_isIgnored() = runTest {
        val vm = viewModel()
        vm.onScreenShown()
        vm.onGroupSelected("elbow")
        assertEquals(MuscleGroup.CHEST, vm.uiState.value.selectedGroup)
    }

    @Test
    fun togglingTheView_keepsAVisibleMuscle_andFixesAnInvisibleOne() = runTest {
        val vm = viewModel()
        vm.onScreenShown()

        vm.onViewToggled(FireBodyView.BACK)
        assertEquals(FireBodyView.BACK, vm.uiState.value.view)
        assertEquals(MuscleGroup.BACK, vm.uiState.value.selectedGroup) // chest is not on the back

        vm.onGroupSelected("triceps")
        vm.onViewToggled(FireBodyView.FRONT)
        assertEquals(MuscleGroup.TRICEPS, vm.uiState.value.selectedGroup) // triceps shows on both sides

        vm.onViewToggled(FireBodyView.BACK)
        vm.onViewToggled(FireBodyView.FRONT)
        assertEquals(FireBodyView.FRONT, vm.uiState.value.view)
    }

    @Test
    fun sentencesUseWholeNumbersOnly() = runTest {
        val vm = viewModel()
        vm.onScreenShown()
        // chest 9 of 12 -> 3 to go, level burning
        assertEquals("3 sets to go. Almost there!", vm.uiState.value.sentence())

        vm.onGroupSelected("triceps") // 11 of 12 -> 1 to go
        assertEquals("1 set to go. Almost there!", vm.uiState.value.sentence())

        vm.onGroupSelected("abs") // nothing done
        assertEquals(FireLevel.ASH, vm.uiState.value.groupLevel)
        assertEquals("Still ash. Not trained yet this week.", vm.uiState.value.sentence())

        vm.onGroupSelected("traps") // 1 of 6 -> embers
        assertEquals("5 sets to go. Keep building.", vm.uiState.value.sentence())
    }

    @Test
    fun targetReached_hasItsOwnSentence() = runTest {
        val vm = viewModel()
        vm.onScreenShown()
        vm.onViewToggled(FireBodyView.FRONT)
        vm.onGroupSelected("shoulders")
        val s = vm.uiState.value.copy(selectedWeek = vm.uiState.value.selectedWeek.copy(done = 20.0))
        assertEquals("Target reached. Keep it burning!", s.sentence())
    }

    @Test
    fun noTipWhenRegionsAreEven() = runTest {
        val vm = viewModel()
        vm.onScreenShown()
        vm.onGroupSelected("quads") // 2, 3, 3: gap 1
        assertNull(vm.uiState.value.tip)
    }
}