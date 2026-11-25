package com.ignis.app.domain.model

enum class SignUpError {
    NameRequired,
    EmailInvalid,
    PasswordTooShort,
    PasswordNeedsLetterAndDigit,
    PasswordsDoNotMatch,
}

data class SignUpValidation(
    val nameError: SignUpError? = null,
    val emailError: SignUpError? = null,
    val passwordError: SignUpError? = null,
    val confirmError: SignUpError? = null,
) {
    val isValid: Boolean
        get() = nameError == null && emailError == null && passwordError == null && confirmError == null
}