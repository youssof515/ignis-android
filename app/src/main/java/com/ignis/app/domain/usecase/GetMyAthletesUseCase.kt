package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.repository.CoachingRepository
import javax.inject.Inject

class GetMyAthletesUseCase @Inject constructor(private val repository: CoachingRepository) {
    suspend operator fun invoke(): Result<List<LinkedPerson>> = repository.myAthletes()
}
