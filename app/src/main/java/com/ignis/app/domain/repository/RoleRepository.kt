package com.ignis.app.domain.repository

import com.ignis.app.domain.model.UserRole
import kotlinx.coroutines.flow.Flow

interface RoleRepository {
    val selectedRole: Flow<UserRole?>
    suspend fun selectRole(role: UserRole)
    suspend fun clearRole()
}