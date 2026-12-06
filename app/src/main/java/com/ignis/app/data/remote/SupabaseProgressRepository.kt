package com.ignis.app.data.remote

import com.ignis.app.core.common.safeWarn
import com.ignis.app.domain.progress.ExercisePr
import com.ignis.app.domain.progress.ExerciseSessionPoint
import com.ignis.app.domain.progress.WeekVolume
import com.ignis.app.domain.repository.ProgressRepository
import com.ignis.app.domain.usecase.retryOnNetwork
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class PrDto(
    @SerialName("exercise_id") val exerciseId: String,
    @SerialName("best_weight_kg") val bestWeightKg: Double? = null,
    @SerialName("best_weight_reps") val bestWeightReps: Int? = null,
    @SerialName("best_weight_on") val bestWeightOn: String? = null,
    @SerialName("best_e1rm_kg") val bestE1rmKg: Double? = null,
    @SerialName("best_e1rm_on") val bestE1rmOn: String? = null,
    @SerialName("best_set_volume_kg") val bestSetVolumeKg: Double = 0.0,
    @SerialName("best_reps") val bestReps: Int? = null,
    val sessions: Int = 0,
    @SerialName("last_done_on") val lastDoneOn: String,
)

@Serializable
private data class PointDto(
    @SerialName("session_id") val sessionId: String,
    @SerialName("performed_on") val performedOn: String,
    @SerialName("top_weight_kg") val topWeightKg: Double? = null,
    @SerialName("top_weight_reps") val topWeightReps: Int? = null,
    @SerialName("best_e1rm_kg") val bestE1rmKg: Double? = null,
    @SerialName("total_volume_kg") val totalVolumeKg: Double = 0.0,
    val sets: Int = 0,
    @SerialName("failed_sets") val failedSets: Int = 0,
)

@Serializable
private data class WeekDto(
    @SerialName("week_start") val weekStart: String,
    val sessions: Int = 0,
    val sets: Int = 0,
    @SerialName("volume_kg") val volumeKg: Double = 0.0,
)

/** Calls the read-only progress RPCs (docs/sql/mission_12_progress.sql). Nothing is written. */
@Singleton
class SupabaseProgressRepository @Inject constructor(
    private val client: SupabaseClient,
) : ProgressRepository {

    override suspend fun exercisePrs(athleteId: String?): Result<List<ExercisePr>> = call("exercisePrs") {
        val rows = retryOnNetwork {
            client.postgrest.rpc("exercise_prs", buildJsonObject { put("p_athlete", athleteId) }).decodeList<PrDto>()
        }
        rows.map {
            ExercisePr(
                exerciseId = it.exerciseId,
                bestWeightKg = it.bestWeightKg,
                bestWeightReps = it.bestWeightReps,
                bestWeightOn = it.bestWeightOn?.let(::parseTimestamp),
                bestE1rmKg = it.bestE1rmKg,
                bestE1rmOn = it.bestE1rmOn?.let(::parseTimestamp),
                bestSetVolumeKg = it.bestSetVolumeKg,
                bestReps = it.bestReps,
                sessions = it.sessions,
                lastDoneOn = parseTimestamp(it.lastDoneOn),
            )
        }
    }

    override suspend fun exerciseProgress(exerciseId: String, athleteId: String?, from: Instant?): Result<List<ExerciseSessionPoint>> =
        call("exerciseProgress") {
            val rows = retryOnNetwork {
                client.postgrest.rpc(
                    "exercise_progress",
                    buildJsonObject {
                        put("p_exercise", exerciseId)
                        put("p_athlete", athleteId)
                        if (from != null) put("p_from", from.toString()) else put("p_from", JsonNull)
                    },
                ).decodeList<PointDto>()
            }
            rows.map {
                ExerciseSessionPoint(
                    sessionId = it.sessionId,
                    performedOn = parseTimestamp(it.performedOn),
                    topWeightKg = it.topWeightKg,
                    topWeightReps = it.topWeightReps,
                    bestE1rmKg = it.bestE1rmKg,
                    totalVolumeKg = it.totalVolumeKg,
                    sets = it.sets,
                    failedSets = it.failedSets,
                )
            }
        }

    override suspend fun weeklyVolume(weeks: Int, zone: ZoneId, athleteId: String?): Result<List<WeekVolume>> = call("weeklyVolume") {
        val rows = retryOnNetwork {
            client.postgrest.rpc(
                "weekly_volume",
                buildJsonObject {
                    put("p_athlete", athleteId)
                    put("p_weeks", weeks)
                    put("p_tz", zone.id)
                },
            ).decodeList<WeekDto>()
        }
        rows.map { WeekVolume(LocalDate.parse(it.weekStart), it.sessions, it.sets, it.volumeKg) }
    }

    private suspend fun <T> call(name: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        safeWarn("$name failed", e)
        Result.failure(e)
    }
}
