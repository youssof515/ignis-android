package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.repository.AuthRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class ObserveAuthStateUseCase @Inject constructor(private val repository: AuthRepository) {
    operator fun invoke(): Flow<AuthState> = repository.authState
}