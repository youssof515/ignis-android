package com.ignis.app.feature.athlete

import com.ignis.app.FakeAthleteProfileRepository
import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeCoachingRepository
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.LinkError
import com.ignis.app.domain.model.LinkException
import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.usecase.AcceptInviteUseCase
import com.ignis.app.domain.usecase.GetMyCoachUseCase
import com.ignis.app.domain.usecase.GetWeightHistoryUseCase
import com.ignis.app.domain.usecase.LogWeightUseCase
import com.ignis.app.domain.usecase.SevenDayAverageUseCase
import com.ignis.app.domain.usecase.ValidateAthleteProfileUseCase
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import com.ignis.app.domain.usecase.NormalizeInviteCodeUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.SignOutUseCase
import com.ignis.app.feature.athlete.today.AthleteTodayViewModel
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AthleteTodayViewModelTest {

    private val auth = FakeAuthRepository().apply {
        state.value = AuthState.SignedIn(UserProfile("9", UserRole.ATHLETE, "Sam Athlete"))
    }
    private val coaching = FakeCoachingRepository()
    private val profiles = FakeAthleteProfileRepository()
    private val clock = Clock.fixed(Instant.parse("2026-11-17T10:00:00Z"), ZoneOffset.UTC)
    private val alex = LinkedPerson("1", "Alex Coach", "2026-11-17T09:12:03+00:00")

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): AthleteTodayViewModel {
        val vm = AthleteTodayViewModel(
            ObserveAuthStateUseCase(auth),
            SignOutUseCase(auth),
            GetMyCoachUseCase(coaching),
            AcceptInviteUseCase(coaching),
            NormalizeInviteCodeUseCase(),
            GetWeightHistoryUseCase(profiles),
            LogWeightUseCase(profiles),
            SevenDayAverageUseCase(),
            ValidateAthleteProfileUseCase(),
            clock,
        )
        backgroundScope.launch { vm.uiState.collect { } }
        runCurrent()
        return vm
    }

    @Test
    fun noCoach_showsJoinState_andWelcomeName() = runTest {
        val vm = viewModel()
        vm.onScreenShown()
        runCurrent()

        assertNull(vm.uiState.value.coach)
        assertEquals(false, vm.uiState.value.isCoachLoading)
        assertEquals("Welcome, Sam Athlete", vm.uiState.value.welcome)
    }

    @Test
    fun codeInput_isUppercased_filtered_andLimitedToSix() = runTest {
        val vm = viewModel()
        vm.onCodeChange("a7-f2k9zz")
        runCurrent()
        assertEquals("A7F2K9", vm.uiState.value.code)
    }

    @Test
    fun joinWithInvalidCode_showsDoesntExistMessage() = runTest {
        coaching.acceptResult = { Result.failure(LinkException(LinkError.InvalidCode)) }
        val vm = viewModel()
        vm.onCodeChange("ZZZZZZ")
        vm.onJoinClick()
        runCurrent()

        assertEquals("This code doesn't exist", vm.uiState.value.joinError)
        assertNull(vm.uiState.value.coach)
    }

    @Test
    fun joinMessages_matchEachError() = runTest {
        val expected = mapOf(
            LinkError.CodeUsed to "This code was already used",
            LinkError.CodeExpired to "This code has expired, ask your coach for a new one",
            LinkError.AlreadyHasCoach to "You already have a coach",
            LinkError.Network to "No connection, try again",
        )
        expected.forEach { (error, message) ->
            coaching.acceptResult = { Result.failure(LinkException(error)) }
            val vm = viewModel()
            vm.onCodeChange("A7F2K9")
            vm.onJoinClick()
            runCurrent()
            assertEquals(message, vm.uiState.value.joinError)
        }
    }

    @Test
    fun shortCode_isRejectedWithoutCallingRepository() = runTest {
        val vm = viewModel()
        vm.onCodeChange("A7F")
        vm.onJoinClick()
        runCurrent()

        assertEquals("This code doesn't exist", vm.uiState.value.joinError)
        assertEquals(emptyList<String>(), coaching.acceptedCodes)
    }

    @Test
    fun successfulJoin_showsCoachCard() = runTest {
        coaching.acceptResult = {
            coaching.coach = Result.success(alex)
            Result.success(Unit)
        }
        val vm = viewModel()
        vm.onCodeChange("A7F2K9")
        vm.onJoinClick()
        runCurrent()

        assertEquals(alex, vm.uiState.value.coach)
        assertNull(vm.uiState.value.joinError)
        assertEquals(listOf("A7F2K9"), coaching.acceptedCodes)
    }

    @Test
    fun loggingWeight_showsValueAndSevenDayAverage() = runTest {
        val vm = viewModel()
        vm.onScreenShown()
        runCurrent()
        assertEquals(true, vm.uiState.value.showWeightField)

        vm.onWeightChange("82,4")
        vm.onSaveWeightClick()
        runCurrent()

        assertEquals(82.4, vm.uiState.value.todayWeightKg!!, 0.0001)
        assertEquals(82.4, vm.uiState.value.sevenDayAverageKg!!, 0.0001)
        assertEquals(false, vm.uiState.value.showWeightField)
        assertEquals(listOf(LocalDate.of(2026, 11, 17) to 82.4), profiles.loggedWeights)
    }

    @Test
    fun loggingAgainTheSameDay_replacesTheValue() = runTest {
        val vm = viewModel()
        vm.onScreenShown()
        vm.onWeightChange("82.4"); vm.onSaveWeightClick(); runCurrent()

        vm.onEditWeightClick()
        assertEquals("82.4", vm.uiState.value.weightText)
        vm.onWeightChange("81.0"); vm.onSaveWeightClick(); runCurrent()

        assertEquals(81.0, vm.uiState.value.todayWeightKg!!, 0.0001)
        assertEquals(1, profiles.history.getOrThrow().size) // still one entry for the day
    }

    @Test
    fun invalidWeight_showsMessage_andDoesNotSave() = runTest {
        val vm = viewModel()
        vm.onWeightChange("10")
        vm.onSaveWeightClick()
        runCurrent()

        assertEquals("Weight must be between 25 and 350 kg", vm.uiState.value.weightError)
        assertEquals(emptyList<Pair<LocalDate, Double>>(), profiles.loggedWeights)
    }
}