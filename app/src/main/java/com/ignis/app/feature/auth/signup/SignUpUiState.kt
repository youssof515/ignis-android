package com.ignis.app.feature.auth.signup

import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserRole

data class SignUpUiState(
    val fullName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val role: UserRole = UserRole.ATHLETE,
    /** Required. Drives the live color preview of the screen. */
    val gender: Gender? = null,
    val genderError: String? = null,
    val isLoading: Boolean = false,
    val nameError: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmError: String? = null,
    val generalError: String? = null,
)