package com.ignis.app.feature.athlete

import com.ignis.app.FakeAthleteProfileRepository
import com.ignis.app.FakeAuthRepository
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.usecase.LogWeightUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.SaveMyProfileUseCase
import com.ignis.app.domain.usecase.ValidateAthleteProfileUseCase
import com.ignis.app.feature.athlete.onboarding.OnboardingViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    private val auth = FakeAuthRepository().apply {
        state.value = AuthState.SignedIn(UserProfile("9", UserRole.ATHLETE, "Sam", Gender.MALE))
    }
    private val repo = FakeAthleteProfileRepository()
    private val clock = Clock.fixed(Instant.parse("2026-11-17T10:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = OnboardingViewModel(
        ValidateAthleteProfileUseCase(),
        SaveMyProfileUseCase(repo),
        LogWeightUseCase(repo),
        ObserveAuthStateUseCase(auth),
        clock,
    )

    private fun OnboardingViewModel.fillStep1() {
        onBirthDateSelected(LocalDate.of(1998, 4, 2))
    }

    private fun OnboardingViewModel.fillStep2() {
        onHeightChange("178")
        onWeightChange("82,4")
    }

    private fun OnboardingViewModel.fillStep3() {
        onExperienceSelected(Experience.INTERMEDIATE)
        onActivitySelected(ActivityLevel.MODERATE)
        onTrainingDaysSelected(4)
    }

    @Test
    fun cannotAdvance_whenStepIsInvalid() = runTest {
        val vm = viewModel()
        assertFalse(vm.uiState.value.canAdvance)

        vm.onNext()
        assertEquals(0, vm.uiState.value.step)

        vm.onNext()
        assertEquals(0, vm.uiState.value.step)
    }

    @Test
    fun cannotAdvance_withOutOfRangeValues_andShowsMessage() = runTest {
        val vm = viewModel()
        vm.fillStep1()
        vm.onNext()
        assertEquals(1, vm.uiState.value.step)

        vm.onHeightChange("50")
        vm.onWeightChange("82")
        assertFalse(vm.uiState.value.canAdvance)
        assertNotNull(vm.uiState.value.errors.height)

        vm.onNext()
        assertEquals(1, vm.uiState.value.step)
    }

    @Test
    fun advancesThroughValidSteps_andBackKeepsValues() = runTest {
        val vm = viewModel()
        vm.fillStep1()
        vm.onNext()
        vm.fillStep2()
        vm.onNext()
        assertEquals(2, vm.uiState.value.step)

        vm.onBack()
        assertEquals(1, vm.uiState.value.step)
        assertEquals("178", vm.uiState.value.form.heightText)
        assertTrue(vm.uiState.value.canAdvance)
    }

    @Test
    fun finish_savesProfileAndWeightExactlyOnce() = runTest {
        val vm = viewModel()
        vm.fillStep1(); vm.onNext()
        vm.fillStep2(); vm.onNext()
        vm.fillStep3(); vm.onNext()
        vm.onGoalSelected(Goal.MUSCLE_GAIN)
        assertTrue(vm.uiState.value.isLastStep)

        vm.onNext()
        vm.onNext() // a second tap must not save again

        assertEquals(1, repo.savedProfiles.size)
        assertEquals(1, repo.loggedWeights.size)
        assertEquals(LocalDate.of(2026, 11, 17) to 82.4, repo.loggedWeights.single())
        val saved = repo.savedProfiles.single()
        assertEquals("9", saved.athleteId)
        assertEquals(Goal.MUSCLE_GAIN, saved.goal)
        assertEquals(178.0, saved.heightCm, 0.0001)
        assertTrue(vm.uiState.value.finished)
    }

    @Test
    fun finish_failure_showsErrorAndDoesNotFinish() = runTest {
        repo.saveResult = Result.failure(RuntimeException("offline"))
        val vm = viewModel()
        vm.fillStep1(); vm.onNext()
        vm.fillStep2(); vm.onNext()
        vm.fillStep3(); vm.onNext()
        vm.onGoalSelected(Goal.FAT_LOSS)

        vm.onNext()

        assertFalse(vm.uiState.value.finished)
        assertFalse(vm.uiState.value.isSaving)
        assertNotNull(vm.uiState.value.saveError)
    }
}