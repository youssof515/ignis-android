package com.ignis.app.feature.athlete.nutrition

import com.ignis.app.domain.nutrition.DaySummary
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.domain.nutrition.NutritionTargets
import com.ignis.app.domain.nutrition.TargetCalculation
import java.time.LocalDate

data class MealSection(val meal: MealType, val logs: List<FoodLog>) {
    val kcal: Int get() = logs.sumOf { it.macros.kcal }.let { Math.round(it).toInt() }
}

/** The "my targets" flow of an athlete who has no coach (a coach's athletes get their targets from the coach). */
sealed interface CalcState {
    data object Loading : CalcState
    data object NeedsWeight : CalcState
    data class Confirm(val calculation: TargetCalculation) : CalcState
}

data class FoodUiState(
    val date: LocalDate,
    val today: LocalDate,
    val isLoading: Boolean = true,
    /** Friendly text; the saved logs are still shown under it. */
    val error: String? = null,
    val targets: NutritionTargets? = null,
    val targetsKnown: Boolean = false,
    /** null until the answer is known (offline). */
    val hasCoach: Boolean? = null,
    val summary: DaySummary = DaySummary.of(emptyList(), null),
    val meals: List<MealSection> = MealType.entries.map { MealSection(it, emptyList()) },
    /** The database only lets an athlete change the last 7 days. */
    val canEdit: Boolean = true,
    /** Meals of the previous day that can be copied into this (empty) meal. */
    val copyable: Set<MealType> = emptySet(),
    val calc: CalcState? = null,
    val calcError: String? = null,
    val message: String? = null,
) {
    val isToday: Boolean get() = date == today
    val canGoNext: Boolean get() = date.isBefore(today)
}
