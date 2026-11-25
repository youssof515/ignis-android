package com.ignis.app.domain.usecase

import com.ignis.app.domain.repository.AuthRepository
import javax.inject.Inject

class RefreshProfileUseCase @Inject constructor(private val repository: AuthRepository) {
    suspend operator fun invoke() = repository.refreshProfile()
}