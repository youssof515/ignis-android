package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.repository.RoleRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class ObserveRoleUseCase @Inject constructor(
    private val repository: RoleRepository,
) {
    operator fun invoke(): Flow<UserRole?> = repository.selectedRole
}