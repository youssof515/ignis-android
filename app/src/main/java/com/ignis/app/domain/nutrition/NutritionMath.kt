package com.ignis.app.domain.nutrition

import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.Sex
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

/** Everything the formulas need. Weight is the latest logged body weight. */
data class TargetInputs(
    val weightKg: Double,
    val heightCm: Double,
    val ageYears: Int,
    val sex: Sex,
    val activity: ActivityLevel,
    val goal: Goal,
)

/** The numbers behind a calculation, so the coach sees how the targets came about. */
data class TargetCalculation(val inputs: TargetInputs, val bmr: Double, val tdee: Double, val targets: NutritionTargets)

object TargetCalculator {
    /** Mifflin-St Jeor: men 10w + 6.25h - 5a + 5, women 10w + 6.25h - 5a - 161. */
    fun bmr(i: TargetInputs): Double {
        val base = 10 * i.weightKg + 6.25 * i.heightCm - 5 * i.ageYears
        return if (i.sex == Sex.MALE) base + 5 else base - 161
    }

    fun activityFactor(a: ActivityLevel): Double = when (a) {
        ActivityLevel.SEDENTARY -> 1.2
        ActivityLevel.LIGHT -> 1.375
        ActivityLevel.MODERATE -> 1.55
        ActivityLevel.ACTIVE -> 1.725
        ActivityLevel.VERY_ACTIVE -> 1.9
    }

    fun goalFactor(g: Goal): Double = when (g) {
        Goal.FAT_LOSS -> 0.8
        Goal.MAINTENANCE -> 1.0
        Goal.MUSCLE_GAIN -> 1.1
    }

    /**
     * kcal = TDEE x goal factor, rounded to 10 (and kept inside the database's 800..6000).
     * Protein 2.0 g/kg (2.2 for fat loss). Fat = 25 % of the kcal / 9. Carbs = what is left / 4, never below 0.
     * Protein, fat and carbs are each rounded to 1 g at the end; the remainder uses the unrounded protein and fat.
     */
    fun calculate(i: TargetInputs): TargetCalculation {
        val bmr = bmr(i)
        val tdee = bmr * activityFactor(i.activity)
        val kcal = ((tdee * goalFactor(i.goal) / 10.0).roundToInt() * 10).coerceIn(800, 6000)
        val protein = i.weightKg * (if (i.goal == Goal.FAT_LOSS) 2.2 else 2.0)
        val fat = kcal * 0.25 / 9.0
        val carbs = max(0.0, (kcal - protein * 4 - fat * 9) / 4.0)
        return TargetCalculation(
            inputs = i,
            bmr = bmr,
            tdee = tdee,
            targets = NutritionTargets(kcal, protein.roundToInt(), carbs.roundToInt(), fat.roundToInt(), auto = true),
        )
    }
}

object AdherenceMath {
    const val DAYS = 7
    private const val PROTEIN_HIT = 0.9

    /** The [DAYS] days ending on [today], oldest first. */
    fun of(logs: List<FoodLog>, targets: NutritionTargets?, today: LocalDate): Adherence {
        val byDay = logs.groupBy { it.eatenOn }
        val days = (DAYS - 1 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            val dayLogs = byDay[date].orEmpty()
            val macros = dayLogs.fold(Macros.ZERO) { acc, l -> acc + l.macros }
            val hit = targets != null && targets.proteinG > 0 && dayLogs.isNotEmpty() && macros.proteinG >= targets.proteinG * PROTEIN_HIT
            DayAdherence(date, macros, logged = dayLogs.isNotEmpty(), proteinHit = hit)
        }
        val logged = days.filter { it.logged }
        return Adherence(
            days = days,
            targets = targets,
            proteinHitDays = days.count { it.proteinHit },
            loggedDays = logged.size,
            averageKcal = if (logged.isEmpty()) null else (logged.sumOf { it.macros.kcal } / logged.size).roundToInt(),
        )
    }
}

/** Which foods does the athlete eat most? Recent and frequent first. Built from the athlete's own logs (no extra table). */
object FoodHistory {
    /** Food ids, best first: more logs in the last 30 days and more recent logs rank higher. Quick adds have no food id. */
    fun rankedFoodIds(logs: List<FoodLog>, today: LocalDate, limit: Int = 30): List<String> =
        logs.filter { it.foodId != null && !it.eatenOn.isBefore(today.minusDays(30)) }
            .groupBy { it.foodId!! }
            .map { (id, ls) ->
                val newest = ls.maxOf { it.eatenOn }
                val score = ls.size * 2.0 - java.time.temporal.ChronoUnit.DAYS.between(newest, today) * 0.1
                id to score
            }
            .sortedByDescending { it.second }
            .take(limit)
            .map { it.first }

    /** Search results with the athlete's usual foods moved to the front (the order inside each group is kept). */
    fun recentFirst(results: List<Food>, rankedIds: List<String>): List<Food> {
        val rank = rankedIds.withIndex().associate { it.value to it.index }
        return results.sortedBy { rank[it.id] ?: Int.MAX_VALUE }
    }
}

/** Picks the foods row that best fits a name (used by the scanner in Mission 14, so it lives in the domain). */
object FoodMatcher {
    private fun tokens(s: String): Set<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }.toSet()

    /** Score 0..1: how much of the name's words appear in the food's name (and the reverse, weaker). 0 = no match. */
    fun score(query: String, food: Food): Double {
        val q = tokens(query)
        val f = tokens(food.name)
        if (q.isEmpty() || f.isEmpty()) return 0.0
        val common = q.intersect(f).size.toDouble()
        if (common == 0.0) return 0.0
        val exact = if (food.name.equals(query.trim(), ignoreCase = true)) 0.5 else 0.0
        return (common / q.size) * 0.6 + (common / f.size) * 0.4 + exact
    }

    /** The best candidate, or null when nothing shares a word with the name. Ties keep the server's order. */
    fun best(query: String, candidates: List<Food>): Food? = bestWithScore(query, candidates)?.food

    /** Same as [best], with its score (the scanner flags a weak match as "Check this"). */
    fun bestWithScore(query: String, candidates: List<Food>): FoodMatch? =
        candidates.map { FoodMatch(it, score(query, it)) }.filter { it.score > 0 }.maxByOrNull { it.score }
}

/** A foods row picked for a name, and how well it fits (FoodMatcher.score, 0 = no shared word). */
data class FoodMatch(val food: Food, val score: Double)
