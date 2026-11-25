package com.ignis.app.data.exercise

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** Where the library comes from. Fakes replace it in tests. */
interface ExerciseRemoteSource {
    suspend fun fetchAll(): List<ExerciseDto>
}

class CachedExercises(val json: String, val savedAtMillis: Long)

/** Keeps the last library on the device so it works offline. */
interface ExerciseCache {
    suspend fun read(): CachedExercises?
    suspend fun write(json: String, savedAtMillis: Long)
}

/** One query: the library rows (slug is not null) with their regions embedded. */
@Singleton
class SupabaseExerciseRemoteSource @Inject constructor(
    private val client: SupabaseClient,
) : ExerciseRemoteSource {
    override suspend fun fetchAll(): List<ExerciseDto> =
        client.from("exercises")
            .select(Columns.raw("*, exercise_regions(region, level)")) {
                filter { filterNot("slug", FilterOperator.IS, null) }
            }
            .decodeList<ExerciseDto>()
}

@Singleton
class DataStoreExerciseCache @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ExerciseCache {

    override suspend fun read(): CachedExercises? {
        val prefs = dataStore.data.first()
        val json = prefs[KEY_JSON] ?: return null
        return CachedExercises(json, prefs[KEY_AT] ?: 0L)
    }

    override suspend fun write(json: String, savedAtMillis: Long) {
        dataStore.edit {
            it[KEY_JSON] = json
            it[KEY_AT] = savedAtMillis
        }
    }

    private companion object {
        val KEY_JSON = stringPreferencesKey("exercise_library_json")
        val KEY_AT = longPreferencesKey("exercise_library_saved_at")
    }
}