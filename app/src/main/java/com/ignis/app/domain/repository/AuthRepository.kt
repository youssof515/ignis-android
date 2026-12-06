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

    /**
     * For background work that may run in a cold process (WorkManager, hours later): waits until the stored session is loaded
     * (refreshing the token if needed) and says whether it belongs to [userId]. Never throws.
     */
    suspend fun awaitSession(userId: String): SessionCheck
}

enum class SessionCheck {
    /** Signed in as that user, token usable. */
    READY,

    /** Nobody (or another user) is signed in: the work stays pending until the right user signs in. */
    SIGNED_OUT,

    /** Not known yet or the token refresh failed (offline, server down): try again later. */
    UNAVAILABLE,
}