package com.ignis.app.domain.model

import java.time.LocalDate

data class AthleteProfile(
    val athleteId: String,
    val birthDate: LocalDate,
    val sex: Sex,
    val heightCm: Double,
    val experience: Experience,
    val activityLevel: ActivityLevel,
    val trainingDaysPerWeek: Int,
    val goal: Goal,
)