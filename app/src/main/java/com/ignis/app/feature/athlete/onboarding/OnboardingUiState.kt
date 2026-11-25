package com.ignis.app.feature.athlete.onboarding

import com.ignis.app.feature.profile.ProfileFormErrors
import com.ignis.app.feature.profile.ProfileFormState

data class OnboardingUiState(
    /** 0-based; shown to the user as step + 1 of [TOTAL_STEPS]. */
    val step: Int = 0,
    val form: ProfileFormState = ProfileFormState(),
    val errors: ProfileFormErrors = ProfileFormErrors(),
    val canAdvance: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val finished: Boolean = false,
) {
    val isLastStep: Boolean get() = step == TOTAL_STEPS - 1

    companion object {
        const val TOTAL_STEPS = 4
    }
}