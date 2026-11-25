package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.SignUpError
import com.ignis.app.domain.model.SignUpValidation
import javax.inject.Inject

/** Pure validation, no I/O. */
class ValidateSignUpUseCase @Inject constructor() {

    operator fun invoke(
        fullName: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): SignUpValidation = SignUpValidation(
        nameError = if (fullName.isBlank()) SignUpError.NameRequired else null,
        emailError = if (!EMAIL_REGEX.matches(email.trim())) SignUpError.EmailInvalid else null,
        passwordError = passwordError(password),
        confirmError = if (confirmPassword != password) SignUpError.PasswordsDoNotMatch else null,
    )

    private fun passwordError(password: String): SignUpError? = when {
        password.length < MIN_PASSWORD_LENGTH -> SignUpError.PasswordTooShort
        !password.any { it.isLetter() } || !password.any { it.isDigit() } ->
            SignUpError.PasswordNeedsLetterAndDigit
        else -> null
    }

    private companion object {
        const val MIN_PASSWORD_LENGTH = 8
        val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    }
}