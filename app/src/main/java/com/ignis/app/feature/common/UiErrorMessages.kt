package com.ignis.app.feature.common

import com.ignis.app.domain.model.AuthError
import com.ignis.app.domain.model.AuthException
import com.ignis.app.domain.model.LinkError
import com.ignis.app.domain.model.LinkException
import com.ignis.app.domain.model.ProgramError
import com.ignis.app.domain.model.ProgramException
import com.ignis.app.domain.usecase.isNetworkError

/**
 * The one place that turns a failure into text for the screen. Never shows exception text, table names or codes.
 * Feature mappers (AuthMessages, LinkMessages, ProgramMessages) keep their specific friendly messages
 * ("Wrong email or password") and fall back to these three.
 */
object UiErrorMessages {
    const val NO_CONNECTION = "No connection, try again"
    const val NOT_ALLOWED = "You don't have access to this"
    const val GENERIC = "Couldn't load. Try again"

    fun of(e: Throwable): String = when {
        e.isNetworkError() -> NO_CONNECTION
        e is ProgramException && e.error == ProgramError.Network -> NO_CONNECTION
        e is LinkException && e.error == LinkError.Network -> NO_CONNECTION
        e is AuthException && e.error == AuthError.Network -> NO_CONNECTION
        e is ProgramException && e.error == ProgramError.NotAllowed -> NOT_ALLOWED
        e is LinkException && e.error == LinkError.NotAllowed -> NOT_ALLOWED
        e is com.ignis.app.domain.nutrition.NutritionException && e.error == com.ignis.app.domain.nutrition.NutritionError.NETWORK -> NO_CONNECTION
        e is com.ignis.app.domain.nutrition.NutritionException && e.error == com.ignis.app.domain.nutrition.NutritionError.NOT_ALLOWED -> NOT_ALLOWED
        else -> GENERIC
    }
}