package com.ignis.app.domain.model

sealed interface AuthState {
    /** The session or the profile is still being loaded. */
    data object Loading : AuthState
    data object SignedOut : AuthState

    /** Signed in, but the profile could not be loaded or has an unknown role. Never guessed: the user can retry. */
    data object ProfileError : AuthState
    data class SignedIn(val profile: UserProfile) : AuthState
}