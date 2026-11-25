package com.ignis.app.domain.model

import java.time.LocalDate

data class WeightEntry(
    val date: LocalDate,
    val weightKg: Double,
    val waistCm: Double? = null,
)