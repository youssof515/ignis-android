package com.ignis.app.data.remote

import android.util.Log
import com.ignis.app.core.common.LOG_TAG
import com.ignis.app.domain.model.LinkError
import com.ignis.app.domain.model.LinkException
import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.repository.CoachingRepository
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class LinkRow(
    @SerialName("coach_id") val coachId: String,
    @SerialName("athlete_id") val athleteId: String,
    @SerialName("created_at") val createdAt: String = "",
)

@Serializable
private data class NameRow(
    val id: String,
    @SerialName("full_name") val fullName: String = "",
)

@Singleton
class SupabaseCoachingRepository @Inject constructor(
    private val client: SupabaseClient,
) : CoachingRepository {

    private fun meOrThrow(): String =
        client.auth.currentUserOrNull()?.id ?: throw LinkException(LinkError.NotAllowed)

    override suspend fun myAthletes(): Result<List<LinkedPerson>> = call("myAthletes") {
        val me = meOrThrow()
        val links = client.from("coach_athletes")
            .select { filter { eq("coach_id", me) } }
            .decodeList<LinkRow>()
        if (links.isEmpty()) return@call emptyList()
        val names = loadNames(links.map { it.athleteId })
        links.map { LinkedPerson(it.athleteId, names[it.athleteId].orEmpty(), it.createdAt) }
            .sortedBy { it.fullName.lowercase() }
    }

    override suspend fun myCoach(): Result<LinkedPerson?> = call("myCoach") {
        val me = meOrThrow()
        val link = client.from("coach_athletes")
            .select { filter { eq("athlete_id", me) } }
            .decodeList<LinkRow>()
            .firstOrNull() ?: return@call null
        val names = loadNames(listOf(link.coachId))
        LinkedPerson(link.coachId, names[link.coachId].orEmpty(), link.createdAt)
    }

    override suspend fun createInvite(): Result<String> = call("createInvite") {
        client.postgrest.rpc("create_invite").decodeAs<String>()
    }

    override suspend fun acceptInvite(code: String): Result<Unit> = call("acceptInvite") {
        client.postgrest.rpc("accept_invite", buildJsonObject { put("p_code", code) })
        Unit
    }

    override suspend fun removeLink(otherId: String): Result<Unit> = call("removeLink") {
        client.postgrest.rpc("remove_link", buildJsonObject { put("p_other", otherId) })
        Unit
    }

    /** Loads profile names for [ids] in a single `in` query. */
    private suspend fun loadNames(ids: List<String>): Map<String, String> =
        client.from("profiles")
            .select(Columns.list("id", "full_name")) { filter { isIn("id", ids) } }
            .decodeList<NameRow>()
            .associate { it.id to it.fullName }

    private suspend fun <T> call(name: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: LinkException) {
        Result.failure(e)
    } catch (e: Exception) {
        com.ignis.app.core.common.safeWarn("$name failed", e)
        Result.failure(LinkException(e.toLinkError()))
    }
}

internal fun Throwable.toLinkError(): LinkError {
    val text = (message ?: "").lowercase()
    return when {
        this is java.io.IOException ||
            this is io.github.jan.supabase.exceptions.HttpRequestException ||
            this is io.ktor.client.plugins.HttpRequestTimeoutException -> LinkError.Network
        "invalid_code" in text -> LinkError.InvalidCode
        "code_already_used" in text -> LinkError.CodeUsed
        "code_expired" in text -> LinkError.CodeExpired
        "already_has_coach" in text -> LinkError.AlreadyHasCoach
        "only_coaches_can_invite" in text || "only_athletes_can_join" in text -> LinkError.NotAllowed
        else -> LinkError.Unknown(message)
    }
}