package com.ignis.app.feature.link

import com.ignis.app.domain.model.LinkError
import com.ignis.app.domain.model.LinkException

fun LinkError.toMessage(): String = when (this) {
    LinkError.InvalidCode -> "This code doesn't exist"
    LinkError.CodeUsed -> "This code was already used"
    LinkError.CodeExpired -> "This code has expired, ask your coach for a new one"
    LinkError.AlreadyHasCoach -> "You already have a coach"
    LinkError.NotAllowed -> "This account can't do that"
    LinkError.Network -> "No internet connection"
    is LinkError.Unknown -> "Something went wrong, try again"
}

fun Throwable.toLinkMessage(): String =
    (this as? LinkException)?.error?.toMessage() ?: "Something went wrong, try again"