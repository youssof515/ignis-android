package com.ignis.app

import com.ignis.app.domain.nutrition.CustomFoodDraft
import com.ignis.app.domain.nutrition.Food
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.LogBook
import com.ignis.app.domain.nutrition.NutritionError
import com.ignis.app.domain.nutrition.NutritionException
import com.ignis.app.domain.nutrition.NutritionTargets
import com.ignis.app.domain.repository.FoodLogStore
import com.ignis.app.domain.repository.FoodLogUploadScheduler
import com.ignis.app.domain.repository.NutritionRepository
import java.time.LocalDate

fun nutritionFailure(e: NutritionError) = NutritionException(e)

class FakeNutritionRepository : NutritionRepository {
    var searchResult: Result<List<Food>> = Result.success(emptyList())
    val searches = mutableListOf<String>()
    var byIds: Result<List<Food>> = Result.success(emptyList())
    var targetsResult: Result<NutritionTargets?> = Result.success(null)
    var setTargetsResult: Result<Unit> = Result.success(Unit)
    val setTargetsCalls = mutableListOf<Triple<String, NutritionTargets, Boolean>>()
    var logsResult: Result<List<FoodLog>> = Result.success(emptyList())
    var upsertResult: (FoodLog) -> Result<Unit> = { Result.success(Unit) }
    var deleteResult: (String) -> Result<Unit> = { Result.success(Unit) }
    val upserts = mutableListOf<FoodLog>()
    val deletes = mutableListOf<String>()
    var createFoodResult: Result<Food>? = null

    override suspend fun searchFoods(query: String, limit: Int): Result<List<Food>> {
        searches += query
        return searchResult
    }

    override suspend fun foodsByIds(ids: List<String>) = byIds
    override suspend fun createCustomFood(userId: String, draft: CustomFoodDraft): Result<Food> =
        createFoodResult ?: Result.failure(nutritionFailure(NutritionError.UNKNOWN))

    override suspend fun targets(athleteId: String) = targetsResult
    override suspend fun setTargets(athleteId: String, targets: NutritionTargets, auto: Boolean): Result<Unit> {
        setTargetsCalls += Triple(athleteId, targets, auto)
        return setTargetsResult
    }

    override suspend fun logs(athleteId: String, from: LocalDate, to: LocalDate) = logsResult
    var upsertDelayMs = 0L

    override suspend fun upsertLog(userId: String, log: FoodLog): Result<Unit> {
        if (upsertDelayMs > 0) kotlinx.coroutines.delay(upsertDelayMs)
        upserts += log
        return upsertResult(log)
    }

    override suspend fun deleteLog(clientId: String): Result<Unit> {
        deletes += clientId
        return deleteResult(clientId)
    }
}

class FakeFoodLogStore : FoodLogStore {
    private val books = mutableMapOf<String, LogBook>()
    override suspend fun load(userId: String) = books[userId] ?: LogBook()
    override suspend fun update(userId: String, transform: (LogBook) -> LogBook): LogBook =
        transform(load(userId)).also { books[userId] = it }
}

class FakeFoodLogScheduler : FoodLogUploadScheduler {
    val scheduled = mutableListOf<Pair<String, String>>()
    override fun schedule(userId: String, clientId: String) {
        scheduled += userId to clientId
    }
}
