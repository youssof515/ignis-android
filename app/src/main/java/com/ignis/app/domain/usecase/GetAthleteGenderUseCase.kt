package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.repository.AthleteProfileRepository
import javax.inject.Inject

class GetAthleteGenderUseCase @Inject constructor(private val repository: AthleteProfileRepository) {
    suspend operator fun invoke(athleteId: String): Result<Gender?> = repository.athleteGender(athleteId)
}