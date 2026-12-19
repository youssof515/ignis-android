package com.ignis.app.data.remote

import com.ignis.app.core.common.safeWarn
import com.ignis.app.domain.nutrition.CustomFoodDraft
import com.ignis.app.domain.nutrition.Food
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.FoodSource
import com.ignis.app.domain.nutrition.LogSource
import com.ignis.app.domain.nutrition.Macros
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.domain.nutrition.NutritionError
import com.ignis.app.domain.nutrition.NutritionException
import com.ignis.app.domain.nutrition.NutritionTargets
import com.ignis.app.domain.repository.NutritionRepository
import com.ignis.app.domain.usecase.isNetworkError
import com.ignis.app.domain.usecase.retryOnNetwork
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class FoodDto(
    val id: String,
    val name: String,
    val brand: String? = null,
    val source: String,
    @SerialName("kcal_100g") val kcal100g: Double,
    @SerialName("protein_100g") val protein100g: Double,
    @SerialName("carbs_100g") val carbs100g: Double,
    @SerialName("fat_100g") val fat100g: Double,
    @SerialName("serving_g") val servingG: Double? = null,
    @SerialName("serving_name") val servingName: String? = null,
) {
    fun toDomain() = Food(id, name, brand, FoodSource.fromServer(source), kcal100g, protein100g, carbs100g, fat100g, servingG, servingName)
}

@Serializable
private data class TargetsDto(
    val kcal: Int,
    @SerialName("protein_g") val proteinG: Int,
    @SerialName("carbs_g") val carbsG: Int,
    @SerialName("fat_g") val fatG: Int,
    val auto: Boolean = false,
)

@Serializable
private data class LogDto(
    @SerialName("client_id") val clientId: String,
    @SerialName("eaten_on") val eatenOn: String,
    val meal: String,
    @SerialName("food_id") val foodId: String? = null,
    @SerialName("food_name") val foodName: String,
    val grams: Double? = null,
    val kcal: Double,
    @SerialName("protein_g") val proteinG: Double,
    @SerialName("carbs_g") val carbsG: Double,
    @SerialName("fat_g") val fatG: Double,
    val source: String = "manual",
)

private const val FOOD_COLUMNS = "id, name, brand, source, kcal_100g, protein_100g, carbs_100g, fat_100g, serving_g, serving_name"
private const val LOG_COLUMNS = "client_id, eaten_on, meal, food_id, food_name, grams, kcal, protein_g, carbs_g, fat_g, source"

/**
 * Nutrition on Supabase (docs/sql/mission_13a_nutrition.sql). RLS decides what each role may read or write; targets are
 * written only through set_nutrition_targets; the macros of a log are computed by a trigger from the food (or kept for
 * a quick add). This class only maps.
 */
@Singleton
class SupabaseNutritionRepository @Inject constructor(
    private val client: SupabaseClient,
) : NutritionRepository {

    override suspend fun searchFoods(query: String, limit: Int): Result<List<Food>> = call("searchFoods") {
        net {
            client.postgrest.rpc("search_foods", buildJsonObject { put("p_q", query); put("p_limit", limit) }).decodeList<FoodDto>()
        }.map { it.toDomain() }
    }

    override suspend fun foodsByIds(ids: List<String>): Result<List<Food>> = call("foodsByIds") {
        if (ids.isEmpty()) return@call emptyList()
        net {
            client.from("foods").select(Columns.raw(FOOD_COLUMNS)) { filter { isIn("id", ids) } }.decodeList<FoodDto>()
        }.map { it.toDomain() }
    }

    override suspend fun createCustomFood(userId: String, draft: CustomFoodDraft): Result<Food> = call("createCustomFood") {
        val row = buildJsonObject {
            put("name", draft.name)
            put("source", "custom")
            put("created_by", userId)
            put("kcal_100g", draft.kcal100g)
            put("protein_100g", draft.protein100g)
            put("carbs_100g", draft.carbs100g)
            put("fat_100g", draft.fat100g)
            if (draft.servingG != null) put("serving_g", draft.servingG) else put("serving_g", JsonNull)
            if (draft.servingName != null) put("serving_name", draft.servingName) else put("serving_name", JsonNull)
        }
        net { client.from("foods").insert(row) { select(Columns.raw(FOOD_COLUMNS)) }.decodeSingle<FoodDto>() }.toDomain()
    }

    override suspend fun targets(athleteId: String): Result<NutritionTargets?> = call("targets") {
        net {
            client.from("nutrition_targets").select(Columns.raw("kcal, protein_g, carbs_g, fat_g, auto")) {
                filter { eq("athlete_id", athleteId) }
            }.decodeList<TargetsDto>()
        }.firstOrNull()?.let { NutritionTargets(it.kcal, it.proteinG, it.carbsG, it.fatG, it.auto) }
    }

    override suspend fun setTargets(athleteId: String, targets: NutritionTargets, auto: Boolean): Result<Unit> = call("setTargets") {
        net {
            client.postgrest.rpc(
                "set_nutrition_targets",
                buildJsonObject {
                    put("p_athlete", athleteId)
                    put("p_kcal", targets.kcal)
                    put("p_protein", targets.proteinG)
                    put("p_carbs", targets.carbsG)
                    put("p_fat", targets.fatG)
                    put("p_auto", auto)
                },
            )
        }
        Unit
    }

    override suspend fun logs(athleteId: String, from: LocalDate, to: LocalDate): Result<List<FoodLog>> = call("logs") {
        net {
            client.from("food_logs").select(Columns.raw(LOG_COLUMNS)) {
                filter {
                    eq("athlete_id", athleteId)
                    gte("eaten_on", from.toString())
                    lte("eaten_on", to.toString())
                }
                order("created_at", Order.ASCENDING)
            }.decodeList<LogDto>()
        }.mapNotNull { it.toDomain() }
    }

    override suspend fun upsertLog(userId: String, log: FoodLog): Result<Unit> = call("upsertLog") {
        val row = buildJsonObject {
            put("athlete_id", userId)
            put("client_id", log.clientId)
            put("eaten_on", log.eatenOn.toString())
            put("meal", log.meal.serverValue)
            if (log.foodId != null) put("food_id", log.foodId) else put("food_id", JsonNull)
            if (log.grams != null) put("grams", log.grams) else put("grams", JsonNull)
            // the trigger overwrites these for a food log and keeps (after validating) the client's for a quick add
            put("food_name", log.foodName)
            put("kcal", log.macros.kcal)
            put("protein_g", log.macros.proteinG)
            put("carbs_g", log.macros.carbsG)
            put("fat_g", log.macros.fatG)
            put("source", log.source.serverValue)
        }
        net { client.from("food_logs").upsert(row) { onConflict = "client_id" } }
        Unit
    }

    override suspend fun deleteLog(clientId: String): Result<Unit> = call("deleteLog") {
        net { client.from("food_logs").delete { filter { eq("client_id", clientId) } } }
        Unit
    }

    // ------------------------------------------------------------------ helpers

    private fun LogDto.toDomain(): FoodLog? {
        val mealType = MealType.fromServer(meal) ?: return null
        return FoodLog(
            clientId = clientId,
            eatenOn = LocalDate.parse(eatenOn),
            meal = mealType,
            foodId = foodId,
            foodName = foodName,
            grams = grams,
            macros = Macros(kcal, proteinG, carbsG, fatG),
            source = LogSource.fromServer(source),
        )
    }

    private suspend fun <T> net(block: suspend () -> T): T =
        retryOnNetwork(isRetryable = { it.isNetworkError() || it.isTransport() }, block = block)

    private fun Throwable.isTransport(): Boolean =
        this is io.github.jan.supabase.exceptions.HttpRequestException || this is io.ktor.client.plugins.HttpRequestTimeoutException

    private suspend fun <T> call(name: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: NutritionException) {
        Result.failure(e)
    } catch (e: Exception) {
        safeWarn("$name failed", e)
        Result.failure(NutritionException(e.toNutritionError(), e))
    }

    private fun Throwable.toNutritionError(): NutritionError {
        val text = (message ?: "").lowercase()
        val status = (this as? io.github.jan.supabase.exceptions.RestException)?.statusCode
        return when {
            isNetworkError() || isTransport() -> NutritionError.NETWORK
            status != null && status >= 500 -> NutritionError.SERVER
            "42501" in text || "not_allowed" in text || "row-level security" in text || "permission denied" in text -> NutritionError.NOT_ALLOWED
            status != null && status in 400..499 -> NutritionError.REJECTED
            else -> NutritionError.UNKNOWN
        }
    }
}
