package com.ignis.app.domain.repository

import com.ignis.app.domain.nutrition.CustomFoodDraft
import com.ignis.app.domain.nutrition.Food
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.LogBook
import com.ignis.app.domain.nutrition.NutritionTargets
import java.time.LocalDate

/** Failures are `Result.failure(NutritionException(error))`. Row-level security on the server decides who sees / writes what. */
interface NutritionRepository {
    /** The `search_foods` RPC (trigram search, library + visible custom foods). */
    suspend fun searchFoods(query: String, limit: Int = 30): Result<List<Food>>

    suspend fun foodsByIds(ids: List<String>): Result<List<Food>>

    suspend fun createCustomFood(userId: String, draft: CustomFoodDraft): Result<Food>

    /** null = nobody set targets for this athlete yet. A linked coach can read it. */
    suspend fun targets(athleteId: String): Result<NutritionTargets?>

    /** `set_nutrition_targets`: the athlete's linked coach, or an athlete without a coach. */
    suspend fun setTargets(athleteId: String, targets: NutritionTargets, auto: Boolean): Result<Unit>

    /** Logs from [from] to [to] (both included). The athlete's own, or a linked athlete's for a coach (read-only). */
    suspend fun logs(athleteId: String, from: LocalDate, to: LocalDate): Result<List<FoodLog>>

    /** Upsert on client_id: sending the same log again never doubles it. */
    suspend fun upsertLog(userId: String, log: FoodLog): Result<Unit>

    suspend fun deleteLog(clientId: String): Result<Unit>
}

/** The athlete's food logs on the phone (server copy + changes waiting for upload), one book per user id. */
interface FoodLogStore {
    suspend fun load(userId: String): LogBook

    /** Atomic read-modify-write: the screen and the background worker never overwrite each other. */
    suspend fun update(userId: String, transform: (LogBook) -> LogBook): LogBook
}

/** Asks the system to upload waiting food logs as soon as there is a network (WorkManager). One job per [clientId]. */
fun interface FoodLogUploadScheduler {
    fun schedule(userId: String, clientId: String)
}
