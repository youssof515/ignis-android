package com.ignis.app.feature.coach

import androidx.lifecycle.SavedStateHandle
import com.ignis.app.FakeAthleteProfileRepository
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.Sex
import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.data.sample.SampleTrainingDataSource
import com.ignis.app.domain.usecase.CalculateAgeUseCase
import com.ignis.app.domain.usecase.GetAthleteGenderUseCase
import com.ignis.app.domain.volume.Muscle
import com.ignis.app.domain.volume.MuscleRegion
import com.ignis.app.feature.coach.athletedetail.VolumeStatus
import com.ignis.app.domain.usecase.GetAthleteProfileUseCase
import com.ignis.app.domain.usecase.GetWeightHistoryUseCase
import com.ignis.app.domain.usecase.SevenDayAverageUseCase
import com.ignis.app.feature.coach.athletedetail.CoachAthleteDetailViewModel
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CoachAthleteDetailViewModelTest {

    private val repo = FakeAthleteProfileRepository()
    private val clock = Clock.fixed(Instant.parse("2026-11-17T10:00:00Z"), ZoneOffset.UTC)
    private val today = LocalDate.of(2026, 11, 17)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = CoachAthleteDetailViewModel(
        SavedStateHandle(mapOf("athleteId" to "2", "name" to "Sam Athlete")),
        GetAthleteProfileUseCase(repo),
        GetWeightHistoryUseCase(repo),
        SampleTrainingDataSource(),
        GetAthleteGenderUseCase(repo),
        CalculateAgeUseCase(),
        SevenDayAverageUseCase(),
        clock,
    )

    private val profile = AthleteProfile(
        athleteId = "2",
        birthDate = LocalDate.of(1998, 11, 17), // 28 today
        sex = Sex.MALE,
        heightCm = 178.0,
        experience = Experience.INTERMEDIATE,
        activityLevel = ActivityLevel.MODERATE,
        trainingDaysPerWeek = 4,
        goal = Goal.MUSCLE_GAIN,
    )

    @Test
    fun mapsDataToUiState() = runTest {
        repo.profile = Result.success(profile)
        repo.history = Result.success(
            (0..11).map { WeightEntry(today.minusDays(it.toLong()), 80.0 + it) },
        )
        val vm = viewModel()
        assertTrue(vm.uiState.value.isLoading)
        assertEquals("Sam Athlete", vm.uiState.value.name)

        vm.onScreenShown()

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(profile, state.profile)
        assertEquals(28, state.age)
        assertEquals(80.0, state.latestWeightKg!!, 0.0001)
        // last 7 days: 80..86 -> mean 83.0
        assertEquals(83.0, state.sevenDayAverageKg!!, 0.0001)
        assertEquals(10, state.recentWeights.size)
        assertEquals(today, state.recentWeights.first().date) // newest first
        assertFalse(state.profileMissing)
    }

    @Test
    fun athleteWithoutProfile_showsNotCompleted() = runTest {
        repo.profile = Result.success(null)
        val vm = viewModel()

        vm.onScreenShown()

        assertTrue(vm.uiState.value.profileMissing)
        assertNull(vm.uiState.value.age)
        assertNull(vm.uiState.value.latestWeightKg)
        assertNull(vm.uiState.value.sevenDayAverageKg)
    }

    @Test
    fun failure_showsError_andRetryRecovers() = runTest {
        repo.profile = Result.failure(RuntimeException("offline"))
        val vm = viewModel()
        vm.onScreenShown()
        assertNotNull(vm.uiState.value.errorMessage)

        repo.profile = Result.success(profile)
        vm.onScreenShown()

        assertNull(vm.uiState.value.errorMessage)
        assertEquals(profile, vm.uiState.value.profile)
    }

    @Test
    fun neverWritesAnything() = runTest {
        repo.profile = Result.success(profile)
        val vm = viewModel()
        vm.onScreenShown()
        assertTrue(repo.savedProfiles.isEmpty())
        assertTrue(repo.loggedWeights.isEmpty())
    }

    @Test
    fun loadsTheFireMapAndTheWeeklyVolume() = runTest {
        repo.profile = Result.success(profile)
        val vm = viewModel()
        vm.onScreenShown()

        val state = vm.uiState.value
        assertEquals(4, state.fireLevels[MuscleRegion.CHEST_MID])
        assertEquals(14, state.weeklyVolume.size) // every sample muscle has a target

        val chest = state.weeklyVolume.first { it.muscle == Muscle.CHEST }
        assertEquals(9.0, chest.done, 1e-9)
        assertEquals(12.0, chest.planned, 1e-9)
        assertEquals(VolumeStatus.ON_TRACK, chest.status) // 75%: burning
        assertEquals(VolumeStatus.DONE, state.weeklyVolume.first { it.muscle == Muscle.FRONT_DELTS }.status) // 6 of 6
        assertEquals(VolumeStatus.LOW, state.weeklyVolume.first { it.muscle == Muscle.SIDE_DELTS }.status)  // 1 of 8
        assertEquals(VolumeStatus.LOW, state.weeklyVolume.first { it.muscle == Muscle.ABS }.status)        // untrained
        assertEquals(4.5, state.weeklyVolume.first { it.muscle == Muscle.TRICEPS }.indirect, 1e-9)
    }

    @Test
    fun fireMapShowsEvenWithoutAProfile() = runTest {
        repo.profile = Result.success(null)
        val vm = viewModel()
        vm.onScreenShown()
        assertTrue(vm.uiState.value.profileMissing)
        assertTrue(vm.uiState.value.fireLevels.isNotEmpty())
    }
}