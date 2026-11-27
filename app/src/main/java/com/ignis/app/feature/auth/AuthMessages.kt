package com.ignis.app.feature.auth

import com.ignis.app.domain.model.AuthError
import com.ignis.app.domain.model.AuthException
import com.ignis.app.domain.model.SignUpError

/** Shown after every automatic retry failed. The screen adds a Retry button next to it. */
const val NO_CONNECTION_MESSAGE = com.ignis.app.feature.common.UiErrorMessages.NO_CONNECTION

fun AuthError.toMessage(): String = when (this) {
    AuthError.InvalidCredentials -> "Wrong email or password"
    AuthError.EmailAlreadyUsed -> "This email already has an account"
    AuthError.WeakPassword -> "Password is too weak"
    AuthError.Network -> NO_CONNECTION_MESSAGE
    is AuthError.Unknown -> com.ignis.app.feature.common.UiErrorMessages.GENERIC
}

fun Throwable.toAuthMessage(): String =
    (this as? AuthException)?.error?.toMessage() ?: com.ignis.app.feature.common.UiErrorMessages.of(this)

fun SignUpError.toMessage(): String = when (this) {
    SignUpError.NameRequired -> "Enter your name"
    SignUpError.EmailInvalid -> "Enter a valid email"
    SignUpError.PasswordTooShort -> "Use at least 8 characters"
    SignUpError.PasswordNeedsLetterAndDigit -> "Use at least one letter and one number"
    SignUpError.PasswordsDoNotMatch -> "Passwords do not match"
}