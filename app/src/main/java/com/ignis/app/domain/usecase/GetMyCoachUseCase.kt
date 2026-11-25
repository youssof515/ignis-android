package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.repository.CoachingRepository
import javax.inject.Inject

class GetMyCoachUseCase @Inject constructor(private val repository: CoachingRepository) {
    suspend operator fun invoke(): Result<LinkedPerson?> = repository.myCoach()
}
