package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.repository.AthleteProfileRepository
import javax.inject.Inject

class GetAthleteProfileUseCase @Inject constructor(private val repository: AthleteProfileRepository) {
    suspend operator fun invoke(athleteId: String): Result<AthleteProfile?> = repository.athleteProfile(athleteId)
}
