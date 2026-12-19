package com.ignis.app.domain.nutrition

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

val TODAY: LocalDate = LocalDate.of(2026, 12, 6)
val testClock: Clock = Clock.fixed(Instant.parse("2026-12-06T12:00:00Z"), ZoneOffset.UTC)

fun food(id: String = "f1", name: String = "Chicken", kcal: Double = 200.0, p: Double = 25.0, c: Double = 0.0, f: Double = 10.0, servingG: Double? = null) =
    Food(id, name, null, FoodSource.USDA, kcal, p, c, f, servingG, if (servingG != null) "piece" else null)

fun log(
    id: String,
    date: LocalDate = TODAY,
    meal: MealType = MealType.LUNCH,
    foodId: String? = "f1",
    grams: Double? = 100.0,
    kcal: Double = 200.0,
    p: Double = 25.0,
    sync: SyncState = SyncState.SYNCED,
) = FoodLog(id, date, meal, foodId, "Food $id", grams, Macros(kcal, p, 0.0, 10.0), sync = sync)
