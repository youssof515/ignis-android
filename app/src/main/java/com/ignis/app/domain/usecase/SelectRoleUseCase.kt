package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.repository.RoleRepository
import javax.inject.Inject

class SelectRoleUseCase @Inject constructor(
    private val repository: RoleRepository,
) {
    suspend operator fun invoke(role: UserRole) = repository.selectRole(role)
}