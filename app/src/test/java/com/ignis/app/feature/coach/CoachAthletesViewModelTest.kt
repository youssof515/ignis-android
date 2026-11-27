package com.ignis.app.feature.coach

import com.ignis.app.FakeCoachingRepository
import com.ignis.app.domain.model.LinkError
import com.ignis.app.domain.model.LinkException
import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.usecase.CreateInviteUseCase
import com.ignis.app.domain.usecase.GetMyAthletesUseCase
import com.ignis.app.domain.usecase.RemoveLinkUseCase
import com.ignis.app.feature.coach.athletes.CoachAthletesViewModel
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
class CoachAthletesViewModelTest {

    private val repo = FakeCoachingRepository()
    private val sam = LinkedPerson("2", "Sam Athlete", "2026-11-17T09:12:03+00:00")

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = CoachAthletesViewModel(
        GetMyAthletesUseCase(repo),
        CreateInviteUseCase(repo),
        RemoveLinkUseCase(repo),
    )

    @Test
    fun startsLoading_thenShowsList() = runTest {
        repo.athletes = Result.success(listOf(sam))
        val vm = viewModel()
        assertTrue(vm.uiState.value.isLoading)

        vm.onScreenShown()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals(listOf(sam), vm.uiState.value.athletes)
        assertFalse(vm.uiState.value.isEmpty)
    }

    @Test
    fun noAthletes_showsEmptyState() = runTest {
        val vm = viewModel()
        vm.onScreenShown()
        assertTrue(vm.uiState.value.isEmpty)
    }

    @Test
    fun loadFailure_showsErrorState_andRetryRecovers() = runTest {
        repo.athletes = Result.failure(LinkException(LinkError.Network))
        val vm = viewModel()
        vm.onScreenShown()
        assertEquals("No connection, try again", vm.uiState.value.errorMessage)

        repo.athletes = Result.success(listOf(sam))
        vm.onRetry()

        assertNull(vm.uiState.value.errorMessage)
        assertEquals(listOf(sam), vm.uiState.value.athletes)
    }

    @Test
    fun createInvite_showsCodeInState_andDismissClearsIt() = runTest {
        val vm = viewModel()
        vm.onScreenShown()

        vm.onInviteClick()
        assertEquals("A7F2K9", vm.uiState.value.inviteCode)
        assertFalse(vm.uiState.value.isCreatingInvite)

        vm.onDismissInvite()
        assertNull(vm.uiState.value.inviteCode)
    }

    @Test
    fun confirmedRemoval_removesAthlete() = runTest {
        repo.athletes = Result.success(listOf(sam))
        val vm = viewModel()
        vm.onScreenShown()

        vm.onRemoveRequested(sam)
        assertEquals(sam, vm.uiState.value.athletePendingRemoval)
        vm.onRemoveConfirmed()

        assertEquals(listOf("2"), repo.removedIds)
        assertTrue(vm.uiState.value.athletes.isEmpty())
        assertNull(vm.uiState.value.athletePendingRemoval)
    }
}