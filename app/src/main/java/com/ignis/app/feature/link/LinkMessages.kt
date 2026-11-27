package com.ignis.app.feature.link

import com.ignis.app.domain.model.LinkError
import com.ignis.app.domain.model.LinkException

fun LinkError.toMessage(): String = when (this) {
    LinkError.InvalidCode -> "This code doesn't exist"
    LinkError.CodeUsed -> "This code was already used"
    LinkError.CodeExpired -> "This code has expired, ask your coach for a new one"
    LinkError.AlreadyHasCoach -> "You already have a coach"
    LinkError.NotAllowed -> com.ignis.app.feature.common.UiErrorMessages.NOT_ALLOWED
    LinkError.Network -> com.ignis.app.feature.common.UiErrorMessages.NO_CONNECTION
    is LinkError.Unknown -> com.ignis.app.feature.common.UiErrorMessages.GENERIC
}

fun Throwable.toLinkMessage(): String =
    (this as? LinkException)?.error?.toMessage() ?: com.ignis.app.feature.common.UiErrorMessages.of(this)