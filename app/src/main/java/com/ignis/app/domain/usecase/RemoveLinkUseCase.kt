package com.ignis.app.domain.usecase

import com.ignis.app.domain.repository.CoachingRepository
import javax.inject.Inject

class RemoveLinkUseCase @Inject constructor(private val repository: CoachingRepository) {
    suspend operator fun invoke(otherId: String): Result<Unit> = repository.removeLink(otherId)
}
