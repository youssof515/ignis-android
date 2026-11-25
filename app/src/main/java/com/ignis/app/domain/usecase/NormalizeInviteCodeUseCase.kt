package com.ignis.app.domain.usecase

import javax.inject.Inject

/** Trims, uppercases, and accepts exactly 6 characters from [A-Z0-9]. Returns null when invalid. */
class NormalizeInviteCodeUseCase @Inject constructor() {
    operator fun invoke(input: String): String? {
        val code = input.trim().uppercase()
        return code.takeIf { CODE_REGEX.matches(it) }
    }

    private companion object {
        val CODE_REGEX = Regex("^[A-Z0-9]{6}$")
    }
}