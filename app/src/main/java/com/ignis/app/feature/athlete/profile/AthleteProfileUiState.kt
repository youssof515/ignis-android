package com.ignis.app.feature.athlete.profile

import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.feature.profile.ProfileFormErrors
import com.ignis.app.feature.profile.ProfileFormState

data class AthleteProfileUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val profile: AthleteProfile? = null,
    val age: Int? = null,
    val isEditing: Boolean = false,
    val form: ProfileFormState = ProfileFormState(),
    val errors: ProfileFormErrors = ProfileFormErrors(),
    val canSave: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: String? = null,
)