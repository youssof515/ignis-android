package com.ignis.app.domain.usecase

import com.ignis.app.domain.repository.RoleRepository
import javax.inject.Inject

class ClearRoleUseCase @Inject constructor(
    private val repository: RoleRepository,
) {
    suspend operator fun invoke() = repository.clearRole()
}