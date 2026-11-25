package com.ignis.app

import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeAuthRepository : AuthRepository {
    val state = MutableStateFlow<AuthState>(AuthState.Loading)
    override val authState: Flow<AuthState> = state

    var signInResult: suspend () -> Result<Unit> = { Result.success(Unit) }
    var signUpResult: suspend () -> Result<Unit> = { Result.success(Unit) }
    var signUpCalls = 0
    var lastSignUp: List<Any>? = null

    override suspend fun signUp(fullName: String, email: String, password: String, role: UserRole, gender: Gender): Result<Unit> {
        signUpCalls++
        lastSignUp = listOf(fullName, email, password, role, gender)
        return signUpResult()
    }

    override suspend fun signIn(email: String, password: String): Result<Unit> = signInResult()

    var setGenderResult: suspend () -> Result<Unit> = { Result.success(Unit) }
    val setGenderCalls = mutableListOf<Gender>()

    override suspend fun setGender(gender: Gender): Result<Unit> {
        setGenderCalls += gender
        val result = setGenderResult()
        val current = state.value
        if (result.isSuccess && current is AuthState.SignedIn) {
            state.value = AuthState.SignedIn(current.profile.copy(gender = gender))
        }
        return result
    }

    var refreshCalls = 0

    override suspend fun refreshProfile() {
        refreshCalls++
    }

    override suspend fun signOut() {
        state.value = AuthState.SignedOut
    }
}