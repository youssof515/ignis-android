package com.ignis.app.domain.model

sealed class LinkError {
    data object InvalidCode : LinkError()
    data object CodeUsed : LinkError()
    data object CodeExpired : LinkError()
    data object AlreadyHasCoach : LinkError()
    data object NotAllowed : LinkError()
    data object Network : LinkError()
    data class Unknown(val message: String?) : LinkError()
}

class LinkException(val error: LinkError) : Exception(error.toString())