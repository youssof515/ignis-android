package com.ignis.app.feature.coach.training

import com.ignis.app.domain.model.ProgramError
import com.ignis.app.domain.model.ProgramException
import com.ignis.app.domain.usecase.ProgramValidationException

fun Throwable.toProgramMessage(): String = when (this) {
    is ProgramValidationException -> "Fix the highlighted fields"
    is ProgramException -> when (val e = error) {
        ProgramError.NotAllowed -> "Not allowed"
        ProgramError.Network -> "No connection, try again"
        ProgramError.NotFound -> "This program no longer exists"
        is ProgramError.Unknown -> "Something went wrong, try again"
    }
    else -> "Something went wrong, try again"
}
