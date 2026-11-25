package com.ignis.app.navigation

import com.ignis.app.domain.model.UserRole

sealed interface RootUiState {
    data object Loading : RootUiState

    /** Signed in, but the profile is unavailable or the role is unknown: a retry screen, never athlete onboarding. */
    data object ProfileError : RootUiState

    /**
     * [needsGender]: signed in, but the account has no gender yet (old accounts).
     * [needsOnboarding]: a signed-in athlete with a gender who has not saved a profile yet.
     */
    data class Ready(val role: UserRole?, val needsOnboarding: Boolean = false, val needsGender: Boolean = false) : RootUiState
}