package com.ignis.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ignis.app.domain.repository.ThemeCache
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

@Singleton
class DataStoreThemeCache @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ThemeCache {

    override fun readBlocking(): String? = runBlocking { dataStore.data.first()[KEY] }

    override suspend fun write(variantName: String, userId: String?) {
        dataStore.edit {
            it[KEY] = variantName
            if (userId != null) it[KEY_USER] = userId else it.remove(KEY_USER)
        }
    }

    override suspend fun clear() {
        dataStore.edit {
            it.remove(KEY)
            it.remove(KEY_USER)
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("theme_variant")
        val KEY_USER = stringPreferencesKey("theme_variant_user")
    }
}