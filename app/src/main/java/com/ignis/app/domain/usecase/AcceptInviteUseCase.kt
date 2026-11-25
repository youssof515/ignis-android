package com.ignis.app.domain.usecase

import com.ignis.app.domain.repository.CoachingRepository
import javax.inject.Inject

class AcceptInviteUseCase @Inject constructor(private val repository: CoachingRepository) {
    suspend operator fun invoke(code: String): Result<Unit> = repository.acceptInvite(code)
}
