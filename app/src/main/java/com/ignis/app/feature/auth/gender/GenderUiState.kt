package com.ignis.app.feature.auth.gender

import com.ignis.app.domain.model.Gender

data class GenderUiState(
    val gender: Gender? = null,
    val isSaving: Boolean = false,
    val error: String? = null,
)