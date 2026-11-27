package com.ignis.app.feature.coach.training

import com.ignis.app.domain.usecase.ProgramValidationException
import com.ignis.app.feature.common.UiErrorMessages

fun Throwable.toProgramMessage(): String = when (this) {
    is ProgramValidationException -> "Fix the highlighted fields"
    else -> UiErrorMessages.of(this)
}