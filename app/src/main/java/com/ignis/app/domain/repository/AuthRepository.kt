package com.ignis.app.domain.repository

import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserRole
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val authState: Flow<AuthState>

    /** Failures are `Result.failure(AuthException(authError))`. */
    suspend fun signUp(fullName: String, email: String, password: String, role: UserRole, gender: Gender): Result<Unit>
    suspend fun signIn(email: String, password: String): Result<Unit>
    suspend fun signOut()

    /** Loads the profile again (after AuthState.ProfileError). */
    suspend fun refreshProfile()

    /** Only works while the account has no gender yet (the server refuses to change it later). */
    suspend fun setGender(gender: Gender): Result<Unit>
}