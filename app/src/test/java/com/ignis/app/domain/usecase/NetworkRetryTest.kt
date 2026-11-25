package com.ignis.app.domain.usecase

import com.ignis.app.FakeAuthRepository
import com.ignis.app.domain.model.AuthError
import com.ignis.app.domain.model.AuthException
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserRole
import java.net.UnknownHostException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NetworkRetryTest {

    private fun noHost() = Result.failure<Unit>(AuthException(AuthError.Network, UnknownHostException("Unable to resolve host")))

    @Test
    fun signIn_failsTwiceWithUnknownHost_thenSucceeds() = runTest {
        val repo = FakeAuthRepository()
        var calls = 0
        repo.signInResult = { if (++calls <= 2) noHost() else Result.success(Unit) }

        val result = SignInUseCase(repo)("a@b.co", "secret123")

        assertTrue(result.isSuccess)
        assertEquals(3, calls)
        assertEquals("waited 0.5 s + 1 s", 1_500L, currentTime)
    }

    @Test
    fun signIn_wrongCredentials_isNeverRetried() = runTest {
        val repo = FakeAuthRepository()
        var calls = 0
        repo.signInResult = { calls++; Result.failure(AuthException(AuthError.InvalidCredentials)) }

        val result = SignInUseCase(repo)("a@b.co", "wrong")

        assertEquals(1, calls)
        assertEquals(AuthError.InvalidCredentials, (result.exceptionOrNull() as AuthException).error)
    }

    @Test
    fun signIn_allTriesFail_endsAsNetworkError_notWrongPassword() = runTest {
        val repo = FakeAuthRepository()
        var calls = 0
        repo.signInResult = { calls++; noHost() }

        val result = SignInUseCase(repo)("a@b.co", "secret123")

        assertEquals("first try + 3 retries", 4, calls)
        assertEquals(3_500L, currentTime)
        assertEquals(AuthError.Network, (result.exceptionOrNull() as AuthException).error)
    }

    @Test
    fun signUp_isRetriedOnNetworkErrors_only() = runTest {
        val repo = FakeAuthRepository()
        var calls = 0
        repo.signUpResult = { if (++calls == 1) noHost() else Result.failure(AuthException(AuthError.EmailAlreadyUsed)) }

        val result = SignUpUseCase(repo)("Sam", "a@b.co", "secret123", UserRole.ATHLETE, Gender.FEMALE)

        assertEquals(2, calls)
        assertEquals(AuthError.EmailAlreadyUsed, (result.exceptionOrNull() as AuthException).error)
    }

    @Test
    fun retryOnNetwork_throwingVariant_retriesUnknownHost_andRethrowsOthers() = runTest {
        var calls = 0
        val value = retryOnNetwork { if (++calls < 3) throw UnknownHostException("x") else 42 }
        assertEquals(42, value)
        assertEquals(3, calls)

        var other = 0
        val error = runCatching { retryOnNetwork<Int> { other++; throw IllegalStateException("bad data") } }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertEquals(1, other)
    }
}