package com.ignis.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.repository.RoleRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class DataStoreRoleRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : RoleRepository {

    override val selectedRole: Flow<UserRole?> = dataStore.data.map { prefs ->
        prefs[KEY_ROLE]?.let { name -> UserRole.entries.firstOrNull { it.name == name } }
    }

    override suspend fun selectRole(role: UserRole) {
        dataStore.edit { it[KEY_ROLE] = role.name }
    }

    override suspend fun clearRole() {
        dataStore.edit { it.remove(KEY_ROLE) }
    }

    private companion object {
        val KEY_ROLE = stringPreferencesKey("user_role")
    }
}