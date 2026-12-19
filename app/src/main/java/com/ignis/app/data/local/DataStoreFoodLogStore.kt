package com.ignis.app.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ignis.app.core.common.safeWarn
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.LogBook
import com.ignis.app.domain.nutrition.LogSource
import com.ignis.app.domain.nutrition.Macros
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.domain.nutrition.PendingOp
import com.ignis.app.domain.nutrition.RejectReason
import com.ignis.app.domain.nutrition.SyncState
import com.ignis.app.domain.repository.FoodLogStore
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class StoredLog(
    val clientId: String,
    val eatenOn: String,
    val meal: String,
    val foodId: String? = null,
    val foodName: String,
    val grams: Double? = null,
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val source: String = "manual",
)

@Serializable
private data class StoredOp(
    val log: StoredLog,
    val delete: Boolean = false,
    val state: String = "PENDING",
    val reason: String? = null,
)

@Serializable
private data class StoredBook(val synced: List<StoredLog> = emptyList(), val queue: List<StoredOp> = emptyList())

private fun FoodLog.toStored() = StoredLog(clientId, eatenOn.toString(), meal.serverValue, foodId, foodName, grams, macros.kcal, macros.proteinG, macros.carbsG, macros.fatG, source.serverValue)

private fun StoredLog.toDomain(sync: SyncState = SyncState.SYNCED, rejection: RejectReason? = null): FoodLog? {
    val m = MealType.fromServer(meal) ?: return null
    val date = runCatching { LocalDate.parse(eatenOn) }.getOrNull() ?: return null
    return FoodLog(clientId, date, m, foodId, foodName, grams, Macros(kcal, proteinG, carbsG, fatG), LogSource.fromServer(source), sync, rejection)
}

private fun LogBook.toStored() = StoredBook(
    synced = synced.map { it.toStored() },
    queue = queue.map { StoredOp(it.log.toStored(), it.delete, it.state.name, it.reason?.name) },
)

private fun StoredBook.toDomain() = LogBook(
    synced = synced.mapNotNull { it.toDomain() },
    queue = queue.mapNotNull { op ->
        val state = SyncState.entries.firstOrNull { it.name == op.state } ?: SyncState.PENDING
        val reason = RejectReason.entries.firstOrNull { it.name == op.reason }
        op.log.toDomain(state, reason)?.let { PendingOp(it, op.delete, state, reason) }
    },
)

/**
 * The food logs of each user as JSON in DataStore (one key per user id). The edit block is atomic, so the screen and the
 * background worker can both change the book without overwriting each other. A book that can't be read is dropped
 * instead of crashing (the server copy is read again on the next load).
 */
@Singleton
class DataStoreFoodLogStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : FoodLogStore {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun key(userId: String) = stringPreferencesKey("food_book_$userId")

    private fun decode(text: String?): LogBook =
        if (text == null) LogBook()
        else runCatching { json.decodeFromString(StoredBook.serializer(), text).toDomain() }
            .onFailure { safeWarn("food book unreadable, dropped", it) }
            .getOrDefault(LogBook())

    override suspend fun load(userId: String): LogBook = decode(dataStore.data.first()[key(userId)])

    override suspend fun update(userId: String, transform: (LogBook) -> LogBook): LogBook {
        var result = LogBook()
        dataStore.edit { prefs ->
            result = transform(decode(prefs[key(userId)]))
            prefs[key(userId)] = json.encodeToString(StoredBook.serializer(), result.toStored())
        }
        return result
    }
}
