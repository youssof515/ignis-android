package com.ignis.app.domain.usecase

import java.time.LocalDate
import com.ignis.app.domain.repository.AthleteProfileRepository
import javax.inject.Inject

class LogWeightUseCase @Inject constructor(private val repository: AthleteProfileRepository) {
    suspend operator fun invoke(date: LocalDate, kg: Double, waistCm: Double? = null): Result<Unit> = repository.logWeight(date, kg, waistCm)
}
