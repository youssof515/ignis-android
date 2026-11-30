package com.ignis.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ignis.app.core.common.safeWarn
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.repository.WorkoutDraftStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

/**
 * The in-progress workout as JSON in DataStore, one key per user id. DataStore writes are atomic, so killing the app
 * or restarting the phone keeps the last saved draft. A draft that can't be read (app update changed the format)
 * is dropped instead of crashing.
 */
@Singleton
class DataStoreWorkoutDraftStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : WorkoutDraftStore {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun key(userId: String) = stringPreferencesKey("workout_draft_$userId")

    override suspend fun load(userId: String): WorkoutDraft? {
        val text = dataStore.data.first()[key(userId)] ?: return null
        return runCatching { json.decodeFromString(WorkoutDraft.serializer(), text) }
            .onFailure { safeWarn("workout draft unreadable, dropped", it) }
            .getOrNull()
    }

    override suspend fun save(draft: WorkoutDraft) {
        val text = json.encodeToString(WorkoutDraft.serializer(), draft)
        dataStore.edit { it[key(draft.userId)] = text }
    }

    override suspend fun clear(userId: String) {
        dataStore.edit { it.remove(key(userId)) }
    }
}
