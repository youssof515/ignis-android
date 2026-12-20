package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.nutrition.AdherenceMath
import com.ignis.app.domain.nutrition.CustomFoodDraft
import com.ignis.app.domain.nutrition.Food
import com.ignis.app.domain.nutrition.FoodHistory
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.FoodMatch
import com.ignis.app.domain.nutrition.FoodMatcher
import com.ignis.app.domain.nutrition.LogBook
import com.ignis.app.domain.nutrition.LogItem
import com.ignis.app.domain.nutrition.LogSource
import com.ignis.app.domain.nutrition.Macros
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.domain.nutrition.NutritionError
import com.ignis.app.domain.nutrition.NutritionException
import com.ignis.app.domain.nutrition.NutritionTargets
import com.ignis.app.domain.nutrition.PendingOp
import com.ignis.app.domain.nutrition.RejectReason
import com.ignis.app.domain.nutrition.SyncState
import com.ignis.app.domain.nutrition.TargetCalculation
import com.ignis.app.domain.nutrition.TargetCalculator
import com.ignis.app.domain.nutrition.TargetInputs
import com.ignis.app.domain.nutrition.round1
import com.ignis.app.domain.repository.AthleteProfileRepository
import com.ignis.app.domain.repository.AuthRepository
import com.ignis.app.domain.repository.FoodLogStore
import com.ignis.app.domain.repository.FoodLogUploadScheduler
import com.ignis.app.domain.repository.NutritionRepository
import com.ignis.app.domain.repository.SessionCheck
import java.time.Clock
import java.time.LocalDate
import java.time.Period
import java.util.UUID
import javax.inject.Inject

/** Rules that the database also enforces (docs/sql/mission_13a_nutrition.sql): logs can only be changed for the last 7 days. */
object FoodLogRules {
    const val EDIT_DAYS = 7
    const val MAX_GRAMS = 3000.0

    fun canEdit(date: LocalDate, today: LocalDate): Boolean = !date.isBefore(today.minusDays(EDIT_DAYS.toLong())) && !date.isAfter(today)

    fun validGrams(g: Double): Boolean = g in 1.0..MAX_GRAMS

    fun validQuick(m: Macros): Boolean = m.kcal in 0.0..5000.0 && listOf(m.proteinG, m.carbsG, m.fatG).all { it in 0.0..500.0 }
}

/**
 * One background / foreground attempt to upload what is waiting in the book. The same client_id every time, so a retry
 * after a dropped connection never doubles a log. Network, 5xx, signed out or a failed refresh = try again later (the
 * change stays in the queue); a real 4xx (e.g. the day left the 7-day window) marks that change "rejected" and it stays
 * visible with a Delete option. Plain Kotlin: unit-tested without WorkManager.
 */
class FoodLogUploader @Inject constructor(
    private val auth: AuthRepository,
    private val repository: NutritionRepository,
    private val store: FoodLogStore,
    private val clock: Clock,
) {
    suspend operator fun invoke(userId: String): UploadOutcome {
        if (auth.awaitSession(userId) != SessionCheck.READY) return UploadOutcome.RetryLater
        val today = LocalDate.now(clock)
        var rejectedNow = false
        for (op in store.load(userId).queue.filter { it.state == SyncState.PENDING }) {
            val result = if (op.delete) repository.deleteLog(op.log.clientId) else repository.upsertLog(userId, op.log)
            val error = result.exceptionOrNull()
            when {
                error == null -> store.update(userId) { b -> confirmed(b, op) }
                error.isRetryable() -> return UploadOutcome.RetryLater
                else -> {
                    rejectedNow = true
                    val reason = if (FoodLogRules.canEdit(op.log.eatenOn, today)) RejectReason.OTHER else RejectReason.OLDER_THAN_7_DAYS
                    store.update(userId) { b -> rejected(b, op, reason) }
                }
            }
        }
        return when {
            store.load(userId).hasPending() -> UploadOutcome.RetryLater
            rejectedNow -> UploadOutcome.Rejected
            else -> UploadOutcome.Uploaded
        }
    }

    private fun Throwable.isRetryable(): Boolean =
        (this as? NutritionException)?.error.let { it == null || it == NutritionError.NETWORK || it == NutritionError.SERVER }

    /** Only if the queued change is still the one we sent (the athlete may have edited it meanwhile). */
    private fun confirmed(b: LogBook, sent: PendingOp): LogBook {
        val id = sent.log.clientId
        if (b.queue.firstOrNull { it.log.clientId == id } != sent) return b
        val without = b.dropOp(id)
        val synced = without.synced.filter { it.clientId != id }
        return if (sent.delete) without.copy(synced = synced) else without.copy(synced = synced + sent.log.copy(sync = SyncState.SYNCED, rejection = null))
    }

    private fun rejected(b: LogBook, sent: PendingOp, reason: RejectReason): LogBook {
        val id = sent.log.clientId
        if (b.queue.firstOrNull { it.log.clientId == id } != sent) return b
        return b.enqueue(sent.copy(state = SyncState.REJECTED, reason = reason))
    }
}

/** How long the screen waits for the first upload attempt before it moves on (a weak connection must never freeze "Add"). */
const val UPLOAD_WAIT_MS = 3_000L

/**
 * Try to upload right away, but give up waiting after [UPLOAD_WAIT_MS]: the change is already saved on the phone, and a
 * WorkManager job finishes it later. Cancelling a request that already reached the server is safe (same client id on retry).
 */
internal suspend fun uploadNow(uploader: FoodLogUploader, scheduler: FoodLogUploadScheduler, userId: String, clientId: String) {
    val outcome = kotlinx.coroutines.withTimeoutOrNull(UPLOAD_WAIT_MS) { uploader(userId) }
    if (outcome == null || outcome == UploadOutcome.RetryLater) scheduler.schedule(userId, clientId)
}

/** Saves new logs on the phone FIRST, then tries to upload; when offline a WorkManager job finishes it later. */
class LogFoodUseCase(
    private val store: FoodLogStore,
    private val uploader: FoodLogUploader,
    private val scheduler: FoodLogUploadScheduler,
    private val clock: Clock,
    private val newId: () -> String,
) {
    @Inject
    constructor(store: FoodLogStore, uploader: FoodLogUploader, scheduler: FoodLogUploadScheduler, clock: Clock) :
        this(store, uploader, scheduler, clock, { UUID.randomUUID().toString() })

    /** One call for any number of items (the meal scanner logs a whole plate at once). Items that are out of range are skipped. */
    suspend operator fun invoke(
        userId: String,
        date: LocalDate,
        meal: MealType,
        items: List<LogItem>,
        source: LogSource = LogSource.MANUAL,
    ): List<FoodLog> {
        if (!FoodLogRules.canEdit(date, LocalDate.now(clock))) return emptyList()
        val logs = items.mapNotNull { item ->
            when (item) {
                is LogItem.OfFood -> if (FoodLogRules.validGrams(item.grams)) {
                    FoodLog(newId(), date, meal, item.food.id, item.food.name, item.grams, item.food.macrosFor(item.grams), source, SyncState.PENDING)
                } else null
                is LogItem.Quick -> if (FoodLogRules.validQuick(item.macros)) {
                    FoodLog(newId(), date, meal, null, item.name.trim().ifBlank { "Quick add" }.take(80), null, item.macros, source, SyncState.PENDING)
                } else null
            }
        }
        enqueue(userId, logs)
        return logs
    }

    /** Queue ready-made logs (copy meal) and try to upload them. */
    suspend fun enqueue(userId: String, logs: List<FoodLog>) {
        if (logs.isEmpty()) return
        store.update(userId) { book -> logs.fold(book) { b, l -> b.enqueue(PendingOp(l.copy(sync = SyncState.PENDING))) } }
        uploadNow(uploader, scheduler, userId, logs.first().clientId)
    }
}

/** Change grams, meal or day of a log. Macros are scaled locally for the screen; the server recomputes them from the food. */
class EditFoodLogUseCase @Inject constructor(
    private val store: FoodLogStore,
    private val uploader: FoodLogUploader,
    private val scheduler: FoodLogUploadScheduler,
    private val clock: Clock,
) {
    suspend operator fun invoke(userId: String, log: FoodLog, grams: Double? = null, meal: MealType? = null, date: LocalDate? = null): Boolean {
        val today = LocalDate.now(clock)
        val newDate = date ?: log.eatenOn
        if (!FoodLogRules.canEdit(log.eatenOn, today) || !FoodLogRules.canEdit(newDate, today)) return false
        // grams only change for a log that still has its food (a quick add or a deleted custom food keeps its snapshot)
        val newGrams = if (grams != null && log.foodId != null && log.grams != null && FoodLogRules.validGrams(grams)) grams else log.grams
        val macros = if (newGrams != null && log.grams != null && newGrams != log.grams) {
            val k = newGrams / log.grams
            Macros(round1(log.macros.kcal * k), round1(log.macros.proteinG * k), round1(log.macros.carbsG * k), round1(log.macros.fatG * k))
        } else log.macros
        val edited = log.copy(grams = newGrams, macros = macros, meal = meal ?: log.meal, eatenOn = newDate, sync = SyncState.PENDING, rejection = null)
        store.update(userId) { it.enqueue(PendingOp(edited)) }
        uploadNow(uploader, scheduler, userId, edited.clientId)
        return true
    }
}

/**
 * Delete a log. A log that never reached the server (or a change the server refused) is simply discarded; one that
 * is on the server is deleted there (needs the day to be inside the 7-day window).
 */
class DeleteFoodLogUseCase @Inject constructor(
    private val store: FoodLogStore,
    private val uploader: FoodLogUploader,
    private val scheduler: FoodLogUploadScheduler,
) {
    suspend operator fun invoke(userId: String, log: FoodLog) {
        store.update(userId) { b ->
            val op = b.queue.firstOrNull { it.log.clientId == log.clientId }
            if (b.isOnServer(log.clientId) && op?.state != SyncState.REJECTED) b.enqueue(PendingOp(log, delete = true)) else b.dropOp(log.clientId)
        }
        uploadNow(uploader, scheduler, userId, log.clientId)
    }
}

/** Copy one meal of another day into [to] (default: the same meal today, e.g. "Copy yesterday's lunch"). */
class CopyMealUseCase @Inject constructor(
    private val store: FoodLogStore,
    private val logFood: LogFoodUseCase,
    private val clock: Clock,
) {
    private fun newId() = UUID.randomUUID().toString()

    suspend operator fun invoke(userId: String, from: LocalDate, meal: MealType, to: LocalDate = LocalDate.now(clock), toMeal: MealType = meal): Int {
        if (!FoodLogRules.canEdit(to, LocalDate.now(clock))) return 0
        val source = store.load(userId).logsOn(from).filter { it.meal == meal && it.sync != SyncState.REJECTED }
        val copies = source.map { it.copy(clientId = newId(), eatenOn = to, meal = toMeal, sync = SyncState.PENDING, rejection = null) }
        logFood.enqueue(userId, copies)
        return copies.size
    }
}

data class LoadedLogs(val book: LogBook, val error: Throwable?)

/** Reads [from]..[to] from the server into the phone's copy; when offline the saved copy (plus queued changes) is returned with the error. */
class LoadFoodLogsUseCase @Inject constructor(
    private val repository: NutritionRepository,
    private val store: FoodLogStore,
    private val clock: Clock,
) {
    suspend operator fun invoke(userId: String, from: LocalDate, to: LocalDate): LoadedLogs {
        val fetched = repository.logs(userId, from, to)
        fetched.getOrNull()?.let { rows ->
            val keepFrom = LocalDate.now(clock).minusDays(60)
            return LoadedLogs(store.update(userId) { it.withServerRange(from, to, rows).trimmed(keepFrom) }, null)
        }
        return LoadedLogs(store.load(userId), fetched.exceptionOrNull())
    }
}

class GetNutritionTargetsUseCase @Inject constructor(private val repository: NutritionRepository) {
    suspend operator fun invoke(athleteId: String): Result<NutritionTargets?> = repository.targets(athleteId)
}

class SetNutritionTargetsUseCase @Inject constructor(private val repository: NutritionRepository) {
    suspend operator fun invoke(athleteId: String, targets: NutritionTargets): Result<Unit> {
        val ok = targets.kcal in 800..6000 && targets.proteinG in 0..600 && targets.carbsG in 0..1000 && targets.fatG in 0..400
        if (!ok) return Result.failure(NutritionException(NutritionError.REJECTED))
        return repository.setTargets(athleteId, targets, targets.auto)
    }
}

sealed interface TargetsCalculation {
    data class Ready(val calculation: TargetCalculation, val weightDate: LocalDate) : TargetsCalculation
    /** No body weight logged yet: ask for one before calculating. */
    data object NeedsWeight : TargetsCalculation
    data object NeedsProfile : TargetsCalculation
    data class Failed(val error: Throwable) : TargetsCalculation
}

/** Auto-calculate from the athlete's profile and latest logged weight (the coach can edit the result). */
class CalculateTargetsUseCase @Inject constructor(
    private val profiles: AthleteProfileRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(athleteId: String, weightOverrideKg: Double? = null): TargetsCalculation {
        val profile = profiles.athleteProfile(athleteId).getOrElse { return TargetsCalculation.Failed(it) } ?: return TargetsCalculation.NeedsProfile
        val today = LocalDate.now(clock)
        val weight = profiles.weightHistory(athleteId, 365).getOrElse { return TargetsCalculation.Failed(it) }.maxByOrNull { it.date }
        val kg = weightOverrideKg ?: weight?.weightKg ?: return TargetsCalculation.NeedsWeight
        return TargetsCalculation.Ready(TargetCalculator.calculate(inputsOf(profile, kg, today)), weight?.date ?: today)
    }

    fun inputsOf(profile: AthleteProfile, weightKg: Double, today: LocalDate) = TargetInputs(
        weightKg = weightKg,
        heightCm = profile.heightCm,
        ageYears = Period.between(profile.birthDate, today).years,
        sex = profile.sex,
        activity = profile.activityLevel,
        goal = profile.goal,
    )
}

/** Search results (the athlete's usual foods first) or, for an empty query, just those usual foods. */
class SearchFoodsUseCase @Inject constructor(
    private val repository: NutritionRepository,
    private val store: FoodLogStore,
    private val clock: Clock,
) {
    suspend operator fun invoke(userId: String, query: String): Result<List<Food>> {
        val ranked = FoodHistory.rankedFoodIds(store.load(userId).visible(), LocalDate.now(clock))
        if (query.trim().length < 2) {
            if (ranked.isEmpty()) return Result.success(emptyList())
            return repository.foodsByIds(ranked).map { FoodHistory.recentFirst(it, ranked) }
        }
        return repository.searchFoods(query.trim()).map { FoodHistory.recentFirst(it, ranked) }
    }
}

/** A name (from the meal scanner or anywhere else) to the best foods row, or null. */
class MatchFoodUseCase @Inject constructor(private val repository: NutritionRepository) {
    suspend operator fun invoke(name: String): Result<Food?> = match(name).map { it?.food }

    /** The best row with its score (the scanner uses the score for "Check this"). */
    suspend fun match(name: String): Result<FoodMatch?> =
        repository.searchFoods(name, 10).map { FoodMatcher.bestWithScore(name, it) }
}

class CreateCustomFoodUseCase @Inject constructor(private val repository: NutritionRepository) {
    suspend operator fun invoke(userId: String, draft: CustomFoodDraft): Result<Food> {
        val name = draft.name.trim()
        val ok = name.length in 2..80 &&
            draft.kcal100g in 0.0..900.0 &&
            listOf(draft.protein100g, draft.carbs100g, draft.fat100g).all { it in 0.0..100.0 } &&
            (draft.servingG == null || draft.servingG in 1.0..2000.0)
        if (!ok) return Result.failure(NutritionException(NutritionError.REJECTED))
        return repository.createCustomFood(userId, draft.copy(name = name))
    }
}

/** A linked coach reading an athlete's logs for the last [AdherenceMath.DAYS] days (read-only, no local copy). */
class GetAthleteLogsUseCase @Inject constructor(private val repository: NutritionRepository) {
    suspend operator fun invoke(athleteId: String, from: LocalDate, to: LocalDate): Result<List<FoodLog>> = repository.logs(athleteId, from, to)
}
