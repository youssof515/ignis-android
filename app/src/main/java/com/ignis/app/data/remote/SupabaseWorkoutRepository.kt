package com.ignis.app.data.remote

import com.ignis.app.core.common.safeWarn
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.LastPerformance
import com.ignis.app.domain.model.LoggedSet
import com.ignis.app.domain.model.RestMath
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.model.WorkoutError
import com.ignis.app.domain.model.WorkoutException
import com.ignis.app.domain.model.WorkoutSession
import com.ignis.app.domain.repository.AuthRepository
import com.ignis.app.domain.repository.WorkoutRepository
import com.ignis.app.domain.usecase.isNetworkError
import com.ignis.app.domain.usecase.retryOnNetwork
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

@Serializable
private data class SessionDto(
    val id: String,
    @SerialName("athlete_id") val athleteId: String,
    @SerialName("program_day_id") val programDayId: String? = null,
    @SerialName("started_at") val startedAt: String,
    @SerialName("finished_at") val finishedAt: String,
    @SerialName("program_days") val day: DayTitleDto? = null,
    @SerialName("workout_sets") val sets: List<SetDto> = emptyList(),
)

@Serializable
private data class DayTitleDto(
    val title: String = "",
    @SerialName("day_index") val dayIndex: Int = 0,
    @SerialName("program_exercises") val exercises: List<PlannedRestDto> = emptyList(),
)

@Serializable
private data class PlannedRestDto(
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("rest_seconds") val restSeconds: Int = 0,
)

@Serializable
private data class SetDto(
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("set_index") val setIndex: Int,
    @SerialName("weight_kg") val weightKg: Double,
    val reps: Int,
    val rpe: Double? = null,
    val failed: Boolean = false,
    @SerialName("rest_seconds") val restSeconds: Int? = null,
    @SerialName("planned_rest_seconds") val plannedRestSeconds: Int? = null,
)

private const val SESSION_COLUMNS = "id, athlete_id, program_day_id, started_at, finished_at, " +
    "program_days(title, day_index), " +
    "workout_sets(exercise_id, set_index, weight_kg, reps, rpe, failed, rest_seconds, planned_rest_seconds)"

/** One set of the finish_workout payload. rest_seconds is null for the first set / long pauses (older servers ignore it). */
internal fun setPayload(s: LoggedSet): JsonObject = buildJsonObject {
    put("exercise_id", s.exerciseId)
    put("set_index", s.setIndex)
    put("weight_kg", s.weightKg)
    put("reps", s.reps)
    if (s.rpe != null) put("rpe", s.rpe) else put("rpe", JsonNull)
    put("failed", s.failed)
    if (s.restSeconds != null) put("rest_seconds", s.restSeconds) else put("rest_seconds", JsonNull)
    if (s.plannedRestSeconds != null) put("planned_rest_seconds", s.plannedRestSeconds) else put("planned_rest_seconds", JsonNull)
}

/**
 * Workouts on Supabase (docs/sql/mission_11b_workouts.sql). Writes go ONLY through finish_workout / delete_workout;
 * reads are limited by RLS to the athlete and their linked coach. This class only maps.
 */
@Singleton
class SupabaseWorkoutRepository @Inject constructor(
    private val client: SupabaseClient,
) : WorkoutRepository {

    private fun me(): String = client.auth.currentUserOrNull()?.id ?: throw WorkoutException(WorkoutError.NotAllowed)

    /** Safe to retry on any network error: the client_id makes the server return the same session. */
    override suspend fun finishWorkout(draft: WorkoutDraft): Result<String> = call("finishWorkout") {
        me()
        val finished = draft.finishedAtMs ?: error("draft not finished")
        val payload = buildJsonObject {
            put("client_id", draft.clientId)
            put("assignment_id", draft.assignmentId)
            put("program_day_id", draft.programDayId)
            put("started_at", Instant.ofEpochMilli(draft.startedAtMs).toString())
            put("finished_at", Instant.ofEpochMilli(finished).toString())
            put("notes", draft.notes.trim().ifBlank { null })
            putJsonArray("sets") {
                RestMath.loggedSets(draft).forEach { s -> add(setPayload(s)) }
            }
        }
        net { client.postgrest.rpc("finish_workout", buildJsonObject { put("p", payload) }).decodeAs<String>() }
    }

    override suspend fun deleteWorkout(id: String): Result<Unit> = call("deleteWorkout") {
        net { client.postgrest.rpc("delete_workout", buildJsonObject { put("p_session_id", id) }) }
        Unit
    }

    override suspend fun mySessions(from: Instant, to: Instant): Result<List<WorkoutSession>> = call("mySessions") {
        sessionsOf(me(), from, to)
    }

    override suspend fun athleteSessions(athleteId: String, from: Instant, to: Instant): Result<List<WorkoutSession>> =
        call("athleteSessions") { sessionsOf(athleteId, from, to) }

    private suspend fun sessionsOf(athleteId: String, from: Instant, to: Instant): List<WorkoutSession> = net {
        client.from("workout_sessions").select(Columns.raw(SESSION_COLUMNS)) {
            filter {
                eq("athlete_id", athleteId)
                gte("started_at", from.toString())
                lt("started_at", to.toString())
            }
            order("started_at", Order.DESCENDING)
        }.decodeList<SessionDto>()
    }.map { it.toDomain() }

    override suspend fun sessionDetail(id: String): Result<WorkoutSession> = call("sessionDetail") {
        net {
            client.from("workout_sessions").select(Columns.raw(SESSION_COLUMNS)) { filter { eq("id", id) } }.decodeList<SessionDto>()
        }.firstOrNull()?.toDomain() ?: throw WorkoutException(WorkoutError.Unknown("not found"))
    }

    override suspend fun lastPerformances(exerciseId: String, count: Int): Result<List<LastPerformance>> = call("lastPerformances") {
        val me = me()
        net {
            // !inner keeps only sessions that include this exercise, with only that exercise's sets.
            client.from("workout_sessions").select(
                Columns.raw("id, athlete_id, started_at, finished_at, workout_sets!inner(exercise_id, set_index, weight_kg, reps, rpe, failed)"),
            ) {
                filter {
                    eq("athlete_id", me)
                    eq("workout_sets.exercise_id", exerciseId)
                }
                order("started_at", Order.DESCENDING)
                limit(count.toLong())
            }.decodeList<SessionDto>()
        }.map { s ->
            LastPerformance(
                exerciseId = exerciseId,
                date = parseTimestamp(s.startedAt).atZone(ZoneId.systemDefault()).toLocalDate(),
                sets = s.sets.sortedBy { it.setIndex }.map { it.toDomain() },
            )
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun SessionDto.toDomain() = WorkoutSession(
        id = id,
        athleteId = athleteId,
        title = day?.let { d -> if (d.title.isBlank()) "Day ${d.dayIndex}" else d.title } ?: "Workout",
        startedAt = parseTimestamp(startedAt),
        finishedAt = parseTimestamp(finishedAt),
        programDayId = programDayId,
        sets = sets.sortedWith(compareBy({ it.exerciseId }, { it.setIndex })).map { it.toDomain() },
    )

    private fun SetDto.toDomain() = LoggedSet(exerciseId, setIndex, weightKg, reps, rpe, failed, restSeconds, plannedRestSeconds)

    private suspend fun <T> net(block: suspend () -> T): T =
        retryOnNetwork(isRetryable = { it.isNetworkError() || it.isTransport() }, block = block)

    private fun Throwable.isTransport(): Boolean =
        this is io.github.jan.supabase.exceptions.HttpRequestException || this is io.ktor.client.plugins.HttpRequestTimeoutException

    private suspend fun <T> call(name: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: WorkoutException) {
        Result.failure(e)
    } catch (e: Exception) {
        safeWarn("$name failed", e)
        Result.failure(WorkoutException(e.toWorkoutError(), e))
    }

    private fun Throwable.toWorkoutError(): WorkoutError {
        val text = (message ?: "").lowercase()
        return when {
            isNetworkError() || isTransport() -> WorkoutError.Network
            (this as? io.github.jan.supabase.exceptions.RestException)?.statusCode?.let { it >= 500 } == true -> WorkoutError.Server
            "older than 24 hours" in text -> WorkoutError.TooOld
            "42501" in text || "not_allowed" in text || "row-level security" in text || "permission denied" in text -> WorkoutError.NotAllowed
            else -> WorkoutError.Unknown(message)
        }
    }
}

/**
 * The app-side half of "only athletes log workouts" (the server checks my_role() in finish_workout).
 * finish/delete return Not allowed without a network call for anyone who isn't an athlete.
 */
class RoleGuardedWorkoutRepository(
    private val inner: WorkoutRepository,
    private val currentRole: suspend () -> UserRole?,
) : WorkoutRepository by inner {

    @Inject
    constructor(inner: SupabaseWorkoutRepository, auth: AuthRepository) : this(inner as WorkoutRepository, {
        withTimeoutOrNull(5_000) { auth.authState.first { it !is AuthState.Loading } }
            .let { (it as? AuthState.SignedIn)?.profile?.role }
    })

    // No role yet (profile not loaded, offline, signed out) is "can't tell now", never a refusal: the upload stays pending.
    private suspend fun <T> athleteOnly(block: suspend () -> Result<T>): Result<T> =
        when (currentRole()) {
            UserRole.ATHLETE -> block()
            null -> Result.failure(WorkoutException(WorkoutError.Network))
            else -> Result.failure(WorkoutException(WorkoutError.NotAllowed))
        }

    override suspend fun finishWorkout(draft: WorkoutDraft) = athleteOnly { inner.finishWorkout(draft) }
    override suspend fun deleteWorkout(id: String) = athleteOnly { inner.deleteWorkout(id) }
}

/** Postgres sends "2026-12-03T17:09:54.489+00:00" (an offset, not "Z"): Instant.parse refuses it on Android. Accepts both. */
internal fun parseTimestamp(text: String): Instant = java.time.OffsetDateTime.parse(text).toInstant()
