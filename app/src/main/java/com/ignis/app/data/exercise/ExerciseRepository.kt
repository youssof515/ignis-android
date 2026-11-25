package com.ignis.app.data.exercise

import android.util.Log
import com.ignis.app.core.common.LOG_TAG
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.ExerciseGroup
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The exercise library (read-only for the app).
 *
 * [all] returns the in-memory copy if there is one; otherwise the device copy while it is younger than 24 hours;
 * otherwise it loads from the server and stores the result. When the server cannot be reached an old device copy
 * is used, so the library works offline. It only throws when there is no copy at all.
 */
@Singleton
class ExerciseRepository @Inject constructor(
    private val remote: ExerciseRemoteSource,
    private val cache: ExerciseCache,
    private val clock: Clock,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ExerciseDto.serializer())
    private val lock = Mutex()
    private var memory: List<Exercise>? = null

    suspend fun all(forceRefresh: Boolean = false): List<Exercise> = lock.withLock {
        memory?.takeIf { !forceRefresh }?.let { return it }

        val now = clock.millis()
        val cached = runCatching { cache.read() }.getOrNull()
        val fresh = cached != null && now - cached.savedAtMillis in 0 until MAX_AGE_MS
        if (!forceRefresh && fresh) {
            decode(cached!!.json)?.let { return it.also { list -> memory = list } }
        }

        try {
            val dtos = remote.fetchAll()
            runCatching { cache.write(json.encodeToString(serializer, dtos), now) }
            sorted(dtos).also { memory = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // (Log is not available in plain unit tests, so a failure to log must never break loading.)
            runCatching { Log.w(LOG_TAG, "Exercise library: server unavailable (${e::class.simpleName}), using the device copy") }
            // Offline: any device copy is better than nothing, however old.
            cached?.let { decode(it.json) }?.also { memory = it } ?: throw e
        }
    }

    /** The exercises of a group, best first. Call [all] first; before that the list is empty. */
    fun byGroup(group: ExerciseGroup): List<Exercise> =
        memory.orEmpty().filter { it.group == group }.sortedBy { it.rank }

    fun bySlug(slug: String): Exercise? = memory.orEmpty().firstOrNull { it.slug == slug }

    /** Same group, not the exercise itself, best first. */
    fun alternatives(exercise: Exercise): List<Exercise> =
        byGroup(exercise.group).filter { it.id != exercise.id }

    private fun decode(text: String): List<Exercise>? =
        runCatching { sorted(json.decodeFromString(serializer, text)) }.getOrNull()

    private fun sorted(dtos: List<ExerciseDto>): List<Exercise> =
        dtos.mapNotNull { it.toDomain() }.sortedWith(compareBy({ it.group.ordinal }, { it.rank }, { it.name }))

    private companion object {
        const val MAX_AGE_MS = 24L * 60 * 60 * 1000
    }
}