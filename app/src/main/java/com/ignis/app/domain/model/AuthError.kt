package com.ignis.app.domain.model

sealed class AuthError {
    data object InvalidCredentials : AuthError()
    data object EmailAlreadyUsed : AuthError()
    data object WeakPassword : AuthError()
    data object Network : AuthError()
    data class Unknown(val message: String?) : AuthError()
}

class AuthException(val error: AuthError, cause: Throwable? = null) : Exception(error.toString(), cause)