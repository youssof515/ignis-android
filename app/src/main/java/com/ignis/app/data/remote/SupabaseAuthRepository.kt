package com.ignis.app.data.remote

import android.util.Log
import com.ignis.app.core.common.LOG_TAG
import com.ignis.app.core.common.debugLog
import com.ignis.app.core.common.safeWarn
import com.ignis.app.domain.usecase.isNetworkError
import com.ignis.app.domain.usecase.retryOnNetwork
import com.ignis.app.domain.model.AuthError
import com.ignis.app.domain.model.AuthException
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.repository.AuthRepository
import com.ignis.app.domain.repository.SessionCheck
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.exception.AuthSessionMissingException
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class ProfileDto(
    val id: String,
    val role: String,
    @SerialName("full_name") val fullName: String = "",
    val gender: String? = null,
)

@Singleton
class SupabaseAuthRepository @Inject constructor(
    private val client: SupabaseClient,
) : AuthRepository {

    // One shared collection for the whole app: every collector reuses the last state instead of
    // repeating the profile request. It stays active for 5 s after the last collector leaves.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Bumped after the profile changed on the server (for example the gender), so the state reloads it. */
    private val profileRefresh = MutableStateFlow(0)

    // While the profile of a signed-in user is loading the state is Loading, so the app shows its splash and never guesses a screen.
    @OptIn(ExperimentalCoroutinesApi::class)
    /** The last state sent, so a token refresh for the SAME user never resets the app (navigation, workout screen). */
    @Volatile private var lastSent: AuthState? = null

    override val authState: Flow<AuthState> = combine(client.auth.sessionStatus, profileRefresh) { status, _ -> status }
        .transformLatest { status ->
            val last = lastSent
            debugLog { "auth status ${status::class.simpleName} (last ${last?.let { it::class.simpleName }})" }
            val state: AuthState? = when (status) {
                // supabase-kt reports Initializing again when the app comes back after a few seconds away (seen on the
                // A12: back from the camera app or the home screen). For a user already signed in, keep the screen: the
                // next status decides (same user = quiet reload, no session = signed out). Turning it into Loading
                // rebuilt the whole navigation and dropped the athlete on Today, e.g. in the middle of a food scan.
                is SessionStatus.Initializing -> if (last is AuthState.SignedIn) null else AuthState.Loading
                is SessionStatus.NotAuthenticated -> AuthState.SignedOut
                // A failed token refresh (offline): the session is kept and retried by supabase-kt. Keep the current
                // screen; signing the user out here would throw an offline athlete out of a running workout.
                is SessionStatus.RefreshFailure -> if (last is AuthState.SignedIn) null else AuthState.SignedOut
                is SessionStatus.Authenticated -> {
                    val userId = status.session.user?.id
                    val sameUser = last is AuthState.SignedIn && last.profile.id == userId
                    if (sameUser) {
                        // Token refresh / profile refresh for the same user: reload quietly, keep the screen.
                        // If the quiet reload fails (offline), keep the profile we already have.
                        loadProfile(userId).takeIf { it is AuthState.SignedIn } ?: last
                    } else {
                        // New sign-in or another account: show the splash until its profile is loaded.
                        lastSent = AuthState.Loading
                        emit(AuthState.Loading)
                        loadProfile(userId)
                    }
                }
            }
            // Only real changes go out: the same signed-in profile again changes nothing on screen.
            if (state != null && state != lastSent) {
                lastSent = state
                emit(state)
            }
            // The access token keeps working for data calls until it expires (up to an hour), even when the session was
            // revoked on the server ("sign out everywhere", removed in the dashboard). So ask the auth server, after the
            // screen is already shown (nothing waits on this). Only its explicit "session not found" signs this phone out;
            // offline or a server error changes nothing (an offline athlete keeps the running workout, Mission 11).
            if (status is SessionStatus.Authenticated && lastSent is AuthState.SignedIn && sessionRevokedOnServer()) {
                emit(AuthState.SignedOut)
                lastSent = AuthState.SignedOut
            }
        }
        .shareIn(appScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /**
     * True only when the auth server answers that this session no longer exists. supabase-kt then clears the stored
     * session itself (3.0.2: AuthImpl.checkErrorCodes on "session_not_found"), so NotAuthenticated follows.
     * updateSession = false: updating would emit Authenticated again and start this check over and over.
     */
    private suspend fun sessionRevokedOnServer(): Boolean = try {
        client.auth.retrieveUserForCurrentSession(updateSession = false)
        false
    } catch (e: CancellationException) {
        throw e
    } catch (e: AuthSessionMissingException) {
        debugLog { "session no longer exists on the server: signed out on this phone" }
        true
    } catch (e: Exception) {
        false
    }

    override suspend fun awaitSession(userId: String): SessionCheck {
        val status = try {
            kotlinx.coroutines.withTimeoutOrNull(SESSION_WAIT_MS) { client.auth.sessionStatus.first { it !is SessionStatus.Initializing } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return when (status) {
            null -> SessionCheck.UNAVAILABLE
            is SessionStatus.Authenticated -> if (status.session.user?.id == userId) SessionCheck.READY else SessionCheck.SIGNED_OUT
            is SessionStatus.RefreshFailure -> SessionCheck.UNAVAILABLE
            else -> SessionCheck.SIGNED_OUT
        }
    }

    private suspend fun loadProfile(userId: String?): AuthState {
        if (userId == null) return AuthState.SignedOut
        return try {
            // Retried on network errors only (the first request after install often fails to resolve the host).
            val dto = retryOnNetwork(isRetryable = { it.isNetworkError() || it.isTransportError() }) {
                client.from("profiles")
                    .select { filter { eq("id", userId) } }
                    .decodeSingle<ProfileDto>()
            }
            debugLog { "profile loaded: rawRole='${dto.role}' gender='${dto.gender}'" }
            val role = UserRole.fromServer(dto.role)
                ?: error("Unknown role '${dto.role}'")
            AuthState.SignedIn(UserProfile(id = dto.id, role = role, fullName = dto.fullName, gender = Gender.fromServer(dto.gender)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            safeWarn("Could not load the profile", e)
            AuthState.ProfileError
        }
    }

    override suspend fun signUp(
        fullName: String,
        email: String,
        password: String,
        role: UserRole,
        gender: Gender,
    ): Result<Unit> = runAuth {
        // Exactly: {"full_name": "...", "role": "athlete"|"coach", "gender": "male"|"female"} (lowercase values).
        val metadata = buildJsonObject {
            put("full_name", fullName)
            put("role", role.name.lowercase())
            put("gender", gender.serverValue)
        }
        debugLog { "signUp data = $metadata" }
        client.auth.signUpWith(Email) {
            this.email = email
            this.password = password
            data = metadata
        }
    }

    override suspend fun signIn(email: String, password: String): Result<Unit> = runAuth {
        client.auth.signInWith(Email) {
            this.email = email
            this.password = password
        }
    }

    override suspend fun signOut() {
        try {
            client.auth.signOut()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(LOG_TAG, "Sign out failed", e)
        }
    }

    override suspend fun refreshProfile() {
        profileRefresh.value += 1
    }

    override suspend fun setGender(gender: Gender): Result<Unit> {
        val result = runAuth {
            client.postgrest.rpc("set_my_gender", buildJsonObject { put("p_gender", gender.serverValue) })
        }
        if (result.isSuccess) profileRefresh.value += 1
        return result
    }

    private suspend fun runAuth(block: suspend () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        safeWarn("Auth call failed", e)
        Result.failure(AuthException(e.toAuthError(), e))
    }
}

/** Ktor/Supabase transport failures (no response from the server at all). */
private fun Throwable.isTransportError(): Boolean =
    this is io.github.jan.supabase.exceptions.HttpRequestException || this is io.ktor.client.plugins.HttpRequestTimeoutException

internal fun Throwable.toAuthError(): AuthError {
    val text = (message ?: "").lowercase()
    return when {
        this is java.io.IOException ||
            this is io.github.jan.supabase.exceptions.HttpRequestException ||
            this is io.ktor.client.plugins.HttpRequestTimeoutException -> AuthError.Network
        "invalid login credentials" in text || "invalid_credentials" in text -> AuthError.InvalidCredentials
        "already registered" in text || "user_already_exists" in text || "email_exists" in text ->
            AuthError.EmailAlreadyUsed
        "weak_password" in text || "password should be" in text || "weak password" in text ->
            AuthError.WeakPassword
        else -> AuthError.Unknown(message)
    }
}
/** How long a background job waits for the stored session to load (it may refresh the token over the network). */
private const val SESSION_WAIT_MS = 30_000L
