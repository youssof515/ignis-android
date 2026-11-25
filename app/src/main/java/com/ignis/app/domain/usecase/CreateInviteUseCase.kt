package com.ignis.app.domain.usecase

import com.ignis.app.domain.repository.CoachingRepository
import javax.inject.Inject

class CreateInviteUseCase @Inject constructor(private val repository: CoachingRepository) {
    suspend operator fun invoke(): Result<String> = repository.createInvite()
}
