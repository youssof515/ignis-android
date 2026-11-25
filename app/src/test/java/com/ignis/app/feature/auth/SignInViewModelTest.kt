package com.ignis.app.feature.auth

import com.ignis.app.FakeAuthRepository
import com.ignis.app.domain.model.AuthError
import com.ignis.app.domain.model.AuthException
import com.ignis.app.domain.usecase.SignInUseCase
import com.ignis.app.feature.auth.signin.SignInViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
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
class SignInViewModelTest {

    private val repo = FakeAuthRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = SignInViewModel(SignInUseCase(repo)).apply {
        onEmailChange("alex@ignis.app")
        onPasswordChange("Strong123")
    }

    @Test
    fun isLoading_whileSigningIn() = runTest {
        val gate = CompletableDeferred<Result<Unit>>()
        repo.signInResult = { gate.await() }
        val vm = viewModel()

        vm.onSignInClick()
        assertTrue(vm.uiState.value.isLoading)

        gate.complete(Result.success(Unit))
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun wrongCredentials_showsFriendlyMessage() = runTest {
        repo.signInResult = { Result.failure(AuthException(AuthError.InvalidCredentials)) }
        val vm = viewModel()

        vm.onSignInClick()

        assertEquals("Wrong email or password", vm.uiState.value.generalError)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test
    fun network_showsOfflineMessage() = runTest {
        repo.signInResult = { Result.failure(AuthException(AuthError.Network)) }
        val vm = viewModel()

        vm.onSignInClick()
        advanceUntilIdle() // the use case retries 3 times with backoff before giving up

        assertEquals("No connection, try again", vm.uiState.value.generalError)
    }

    @Test
    fun success_clearsErrors() = runTest {
        repo.signInResult = { Result.failure(AuthException(AuthError.InvalidCredentials)) }
        val vm = viewModel()
        vm.onSignInClick()
        assertEquals("Wrong email or password", vm.uiState.value.generalError)

        repo.signInResult = { Result.success(Unit) }
        vm.onSignInClick()

        assertNull(vm.uiState.value.generalError)
        assertFalse(vm.uiState.value.isLoading)
    }
}