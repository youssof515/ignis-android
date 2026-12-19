package com.ignis.app.domain.nutrition

import java.time.LocalDate
import kotlin.math.roundToInt

enum class MealType(val serverValue: String, val label: String) {
    BREAKFAST("breakfast", "Breakfast"),
    LUNCH("lunch", "Lunch"),
    DINNER("dinner", "Dinner"),
    SNACK("snack", "Snacks");

    companion object {
        fun fromServer(value: String): MealType? = entries.firstOrNull { it.serverValue == value }
    }
}

enum class FoodSource(val serverValue: String) {
    USDA("usda"), IGNIS("ignis"), CUSTOM("custom");

    companion object {
        fun fromServer(value: String): FoodSource = entries.firstOrNull { it.serverValue == value } ?: CUSTOM
    }
}

/** Energy and macros of some amount of food. kcal and grams are plain numbers, rounded to 0.1 like the server does. */
data class Macros(val kcal: Double, val proteinG: Double, val carbsG: Double, val fatG: Double) {
    operator fun plus(o: Macros) = Macros(kcal + o.kcal, proteinG + o.proteinG, carbsG + o.carbsG, fatG + o.fatG)

    companion object {
        val ZERO = Macros(0.0, 0.0, 0.0, 0.0)
    }
}

internal fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0

data class Food(
    val id: String,
    val name: String,
    val brand: String?,
    val source: FoodSource,
    val kcal100g: Double,
    val protein100g: Double,
    val carbs100g: Double,
    val fat100g: Double,
    val servingG: Double?,
    val servingName: String?,
) {
    /** Same maths as the database trigger (food x grams / 100, rounded to 0.1), so the screen matches what the server saves. */
    fun macrosFor(grams: Double): Macros = Macros(
        kcal = round1(kcal100g * grams / 100.0),
        proteinG = round1(protein100g * grams / 100.0),
        carbsG = round1(carbs100g * grams / 100.0),
        fatG = round1(fat100g * grams / 100.0),
    )

    val isIgnisEstimate: Boolean get() = source == FoodSource.IGNIS
}

enum class LogSource(val serverValue: String) {
    MANUAL("manual"), SCAN("scan");

    companion object {
        fun fromServer(value: String): LogSource = entries.firstOrNull { it.serverValue == value } ?: MANUAL
    }
}

enum class SyncState { SYNCED, PENDING, REJECTED }

enum class RejectReason { OLDER_THAN_7_DAYS, OTHER }

/**
 * One eaten item. [foodName] and [macros] are the snapshot saved with the log (the screen never joins to `foods`).
 * [foodId] and [grams] are null for a quick add (kcal + macros only) and [foodId] is also null when the custom food was deleted.
 */
data class FoodLog(
    val clientId: String,
    val eatenOn: LocalDate,
    val meal: MealType,
    val foodId: String?,
    val foodName: String,
    val grams: Double?,
    val macros: Macros,
    val source: LogSource = LogSource.MANUAL,
    val sync: SyncState = SyncState.SYNCED,
    val rejection: RejectReason? = null,
) {
    val isQuickAdd: Boolean get() = grams == null
}

data class NutritionTargets(
    val kcal: Int,
    val proteinG: Int,
    val carbsG: Int,
    val fatG: Int,
    val auto: Boolean = false,
)

/** What the day screen draws: eaten so far vs. the targets (null when nobody set targets yet). */
data class DaySummary(val consumed: Macros, val targets: NutritionTargets?) {
    /** kcal still available; negative when over (the screen then shows the amount over, not an error). */
    val kcalLeft: Int? get() = targets?.let { it.kcal - consumed.kcal.roundToInt() }

    fun kcalFraction(): Float = fraction(consumed.kcal, targets?.kcal)
    fun proteinFraction(): Float = fraction(consumed.proteinG, targets?.proteinG)
    fun carbsFraction(): Float = fraction(consumed.carbsG, targets?.carbsG)
    fun fatFraction(): Float = fraction(consumed.fatG, targets?.fatG)

    private fun fraction(value: Double, target: Int?): Float =
        if (target == null || target <= 0) 0f else (value / target).toFloat().coerceIn(0f, 1f)

    companion object {
        fun of(logs: List<FoodLog>, targets: NutritionTargets?): DaySummary =
            DaySummary(logs.fold(Macros.ZERO) { acc, l -> acc + l.macros }, targets)
    }
}

data class DayAdherence(val date: LocalDate, val macros: Macros, val logged: Boolean, val proteinHit: Boolean)

/** The last 7 days against the targets. "Protein hit" = at least 90 % of the protein target eaten that day. */
data class Adherence(
    val days: List<DayAdherence>,
    val targets: NutritionTargets?,
    val proteinHitDays: Int,
    val loggedDays: Int,
    val averageKcal: Int?,
)

/** A food the athlete is about to log (or a quick add). */
sealed interface LogItem {
    data class OfFood(val food: Food, val grams: Double) : LogItem
    data class Quick(val name: String, val macros: Macros) : LogItem
}

enum class NutritionError { NETWORK, SERVER, NOT_ALLOWED, REJECTED, UNKNOWN }

class NutritionException(val error: NutritionError, cause: Throwable? = null) : Exception(error.toString(), cause)

/** What the athlete typed for a new custom food (values per 100 g). */
data class CustomFoodDraft(
    val name: String,
    val kcal100g: Double,
    val protein100g: Double,
    val carbs100g: Double,
    val fat100g: Double,
    val servingG: Double? = null,
    val servingName: String? = null,
)
