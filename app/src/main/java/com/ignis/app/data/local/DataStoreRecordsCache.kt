package com.ignis.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ignis.app.core.common.safeWarn
import com.ignis.app.domain.progress.CachedRecord
import com.ignis.app.domain.repository.RecordsCache
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@Serializable
private data class RecordJson(val id: String, val w: Double? = null, val e: Double? = null)

/** Records as JSON in DataStore, one key per user id. An unreadable copy counts as "no cache". */
@Singleton
class DataStoreRecordsCache @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : RecordsCache {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(RecordJson.serializer())
    private fun key(userId: String) = stringPreferencesKey("records_$userId")

    override suspend fun load(userId: String): Map<String, CachedRecord>? {
        val text = dataStore.data.first()[key(userId)] ?: return null
        return runCatching { json.decodeFromString(serializer, text) }
            .onFailure { safeWarn("records cache unreadable, dropped", it) }
            .getOrNull()
            ?.associate { it.id to CachedRecord(it.id, it.w, it.e) }
    }

    override suspend fun save(userId: String, records: Map<String, CachedRecord>) {
        val text = json.encodeToString(serializer, records.values.map { RecordJson(it.exerciseId, it.bestWeightKg, it.bestE1rmKg) })
        dataStore.edit { it[key(userId)] = text }
    }
}
