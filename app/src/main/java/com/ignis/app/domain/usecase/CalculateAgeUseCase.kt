package com.ignis.app.domain.usecase

import java.time.LocalDate
import java.time.Period
import javax.inject.Inject

class CalculateAgeUseCase @Inject constructor() {
    operator fun invoke(birthDate: LocalDate, today: LocalDate): Int =
        Period.between(birthDate, today).years
}