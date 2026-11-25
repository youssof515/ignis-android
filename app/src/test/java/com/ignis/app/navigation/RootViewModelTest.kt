package com.ignis.app.navigation

import com.ignis.app.FakeAthleteProfileRepository
import com.ignis.app.FakeAuthRepository
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.Sex
import com.ignis.app.domain.usecase.GetMyProfileUseCase
import java.time.LocalDate
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RootViewModelTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun profileError_isNotOnboarding_andNotWelcome() = runTest {
        val repo = FakeAuthRepository()
        val vm = RootViewModel(ObserveAuthStateUseCase(repo), GetMyProfileUseCase(FakeAthleteProfileRepository()))
        backgroundScope.launch { vm.uiState.collect { } }
        repo.state.value = AuthState.ProfileError
        runCurrent()
        assertEquals(RootUiState.ProfileError, vm.uiState.value)
    }

    @Test
    fun followsAuthState() = runTest {
        val repo = FakeAuthRepository()
        val vm = RootViewModel(ObserveAuthStateUseCase(repo), GetMyProfileUseCase(FakeAthleteProfileRepository()))
        backgroundScope.launch { vm.uiState.collect { } }
        runCurrent()

        assertEquals(RootUiState.Loading, vm.uiState.value)

        repo.state.value = AuthState.SignedOut
        runCurrent()
        assertEquals(RootUiState.Ready(null), vm.uiState.value)

        repo.state.value = AuthState.SignedIn(UserProfile("1", UserRole.COACH, "Alex", Gender.MALE))
        runCurrent()
        assertEquals(RootUiState.Ready(UserRole.COACH), vm.uiState.value)

        repo.state.value = AuthState.SignedIn(UserProfile("2", UserRole.ATHLETE, "Sam", Gender.FEMALE))
        runCurrent()
        // The fake has no athlete profile yet, so this athlete goes through onboarding.
        assertEquals(RootUiState.Ready(UserRole.ATHLETE, needsOnboarding = true), vm.uiState.value)

        repo.state.value = AuthState.SignedOut
        runCurrent()
        assertEquals(RootUiState.Ready(null), vm.uiState.value)
    }

    private val sam = UserProfile("2", UserRole.ATHLETE, "Sam", Gender.FEMALE)

    @Test
    fun athleteWithProfile_skipsOnboarding() = runTest {
        val auth = FakeAuthRepository()
        val profiles = FakeAthleteProfileRepository().apply {
            profile = Result.success(
                AthleteProfile("2", LocalDate.of(1998, 4, 2), Sex.MALE, 178.0, Experience.BEGINNER, ActivityLevel.LIGHT, 3, Goal.MAINTENANCE),
            )
        }
        val vm = RootViewModel(ObserveAuthStateUseCase(auth), GetMyProfileUseCase(profiles))
        backgroundScope.launch { vm.uiState.collect { } }
        auth.state.value = AuthState.SignedIn(sam)
        runCurrent()
        assertEquals(RootUiState.Ready(UserRole.ATHLETE, needsOnboarding = false), vm.uiState.value)
    }

    @Test
    fun coach_neverNeedsOnboarding() = runTest {
        val auth = FakeAuthRepository()
        val vm = RootViewModel(ObserveAuthStateUseCase(auth), GetMyProfileUseCase(FakeAthleteProfileRepository()))
        backgroundScope.launch { vm.uiState.collect { } }
        auth.state.value = AuthState.SignedIn(UserProfile("1", UserRole.COACH, "Alex", Gender.MALE))
        runCurrent()
        assertEquals(RootUiState.Ready(UserRole.COACH, needsOnboarding = false), vm.uiState.value)
    }

    @Test
    fun athlete_profileLookupFails_isNotSentToOnboarding() = runTest {
        val auth = FakeAuthRepository()
        val profiles = FakeAthleteProfileRepository().apply { profile = Result.failure(RuntimeException("offline")) }
        val vm = RootViewModel(ObserveAuthStateUseCase(auth), GetMyProfileUseCase(profiles))
        backgroundScope.launch { vm.uiState.collect { } }
        auth.state.value = AuthState.SignedIn(sam)
        runCurrent()
        assertEquals(RootUiState.Ready(UserRole.ATHLETE, needsOnboarding = false), vm.uiState.value)
    }

    @Test
    fun accountWithoutGender_isSentToTheGenderStep_first() = runTest {
        val auth = FakeAuthRepository()
        val profiles = FakeAthleteProfileRepository() // no athlete profile either
        val vm = RootViewModel(ObserveAuthStateUseCase(auth), GetMyProfileUseCase(profiles))
        backgroundScope.launch { vm.uiState.collect { } }
        auth.state.value = AuthState.SignedIn(UserProfile("2", UserRole.ATHLETE, "Sam", gender = null))
        runCurrent()
        // gender comes before onboarding, for athletes and coaches alike
        assertEquals(RootUiState.Ready(UserRole.ATHLETE, needsOnboarding = false, needsGender = true), vm.uiState.value)

        auth.state.value = AuthState.SignedIn(UserProfile("1", UserRole.COACH, "Alex", gender = null))
        runCurrent()
        assertEquals(RootUiState.Ready(UserRole.COACH, needsOnboarding = false, needsGender = true), vm.uiState.value)
    }
}
