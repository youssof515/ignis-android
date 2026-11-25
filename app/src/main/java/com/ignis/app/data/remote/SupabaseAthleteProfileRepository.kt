package com.ignis.app.data.remote

import android.util.Log
import com.ignis.app.core.common.LOG_TAG
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.Sex
import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.domain.repository.AthleteProfileRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class AthleteProfileDto(
    @SerialName("athlete_id") val athleteId: String,
    @SerialName("birth_date") val birthDate: String,
    val sex: String,
    @SerialName("height_cm") val heightCm: Double,
    val experience: String,
    @SerialName("activity_level") val activityLevel: String,
    @SerialName("training_days_per_week") val trainingDaysPerWeek: Int,
    val goal: String,
)

@Serializable
private data class GenderRowDto(val id: String, val gender: String? = null)

@Serializable
private data class MeasurementDto(
    @SerialName("athlete_id") val athleteId: String,
    @SerialName("weight_kg") val weightKg: Double,
    @SerialName("waist_cm") val waistCm: Double? = null,
    @SerialName("recorded_on") val recordedOn: String,
)

private fun AthleteProfileDto.toDomain(): AthleteProfile? {
    return AthleteProfile(
        athleteId = athleteId,
        birthDate = LocalDate.parse(birthDate),
        sex = Sex.fromServer(sex) ?: return null,
        heightCm = heightCm,
        experience = Experience.fromServer(experience) ?: return null,
        activityLevel = ActivityLevel.fromServer(activityLevel) ?: return null,
        trainingDaysPerWeek = trainingDaysPerWeek,
        goal = Goal.fromServer(goal) ?: return null,
    )
}

private fun AthleteProfile.toDto() = AthleteProfileDto(
    athleteId = athleteId,
    birthDate = birthDate.toString(),
    sex = sex.serverValue,
    heightCm = heightCm,
    experience = experience.serverValue,
    activityLevel = activityLevel.serverValue,
    trainingDaysPerWeek = trainingDaysPerWeek,
    goal = goal.serverValue,
)

@Singleton
class SupabaseAthleteProfileRepository @Inject constructor(
    private val client: SupabaseClient,
) : AthleteProfileRepository {

    private fun meOrThrow(): String =
        client.auth.currentUserOrNull()?.id ?: error("Not signed in")

    override suspend fun myProfile(): Result<AthleteProfile?> = call("myProfile") {
        loadProfile(meOrThrow())
    }

    override suspend fun athleteProfile(athleteId: String): Result<AthleteProfile?> = call("athleteProfile") {
        loadProfile(athleteId)
    }

    override suspend fun athleteGender(athleteId: String): Result<Gender?> = call("athleteGender") {
        client.from("profiles")
            .select(Columns.list("id", "gender")) { filter { eq("id", athleteId) } }
            .decodeList<GenderRowDto>()
            .firstOrNull()
            ?.let { Gender.fromServer(it.gender) }
    }

    private suspend fun loadProfile(athleteId: String): AthleteProfile? =
        client.from("athlete_profiles")
            .select { filter { eq("athlete_id", athleteId) } }
            .decodeList<AthleteProfileDto>()
            .firstOrNull()
            ?.toDomain()

    override suspend fun saveMyProfile(profile: AthleteProfile): Result<Unit> = call("saveMyProfile") {
        client.from("athlete_profiles").upsert(profile.copy(athleteId = meOrThrow()).toDto()) {
            onConflict = "athlete_id"
        }
        Unit
    }

    override suspend fun logWeight(date: LocalDate, kg: Double, waistCm: Double?): Result<Unit> = call("logWeight") {
        client.from("body_measurements").upsert(
            MeasurementDto(meOrThrow(), kg, waistCm, date.toString()),
        ) {
            onConflict = "athlete_id,recorded_on"
        }
        Unit
    }

    override suspend fun weightHistory(athleteId: String, days: Int): Result<List<WeightEntry>> = call("weightHistory") {
        val from = LocalDate.now().minusDays((days - 1).toLong()).toString()
        client.from("body_measurements")
            .select {
                filter {
                    eq("athlete_id", athleteId)
                    gte("recorded_on", from)
                }
                order("recorded_on", Order.DESCENDING)
            }
            .decodeList<MeasurementDto>()
            .map { WeightEntry(LocalDate.parse(it.recordedOn), it.weightKg, it.waistCm) }
    }

    private suspend fun <T> call(name: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        com.ignis.app.core.common.safeWarn("$name failed", e)
        Result.failure(e)
    }
}