package com.ignis.app.data.remote

import android.util.Log
import com.ignis.app.core.common.LOG_TAG
import com.ignis.app.domain.model.AthleteSummary
import com.ignis.app.domain.repository.DashboardRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import java.time.LocalDate
import java.time.OffsetDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
private data class DashboardRowDto(
    @SerialName("athlete_id") val athleteId: String,
    @SerialName("full_name") val fullName: String = "",
    @SerialName("linked_at") val linkedAt: String,
    @SerialName("profile_complete") val profileComplete: Boolean = false,
    @SerialName("last_weigh_in") val lastWeighIn: String? = null,
    @SerialName("latest_weight_kg") val latestWeightKg: Double? = null,
    @SerialName("weigh_ins_7d") val weighIns7d: Int = 0,
)

@Singleton
class SupabaseDashboardRepository @Inject constructor(
    private val client: SupabaseClient,
) : DashboardRepository {

    override suspend fun coachDashboard(): Result<List<AthleteSummary>> = try {
        val rows = client.postgrest.rpc("coach_dashboard").decodeList<DashboardRowDto>()
        Result.success(
            rows.map {
                AthleteSummary(
                    id = it.athleteId,
                    fullName = it.fullName,
                    linkedAt = OffsetDateTime.parse(it.linkedAt).toInstant(),
                    profileComplete = it.profileComplete,
                    lastWeighIn = it.lastWeighIn?.let(LocalDate::parse),
                    latestWeightKg = it.latestWeightKg,
                    weighIns7d = it.weighIns7d,
                )
            },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        com.ignis.app.core.common.safeWarn("coachDashboard failed", e)
        Result.failure(e)
    }
}