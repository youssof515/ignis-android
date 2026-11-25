package com.ignis.app.domain.model

import java.time.LocalDate

/** Unvalidated form input; null means "not chosen / not a number". */
data class AthleteProfileDraft(
    val birthDate: LocalDate? = null,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val experience: Experience? = null,
    val activityLevel: ActivityLevel? = null,
    val trainingDaysPerWeek: Int? = null,
    val goal: Goal? = null,
)

enum class ProfileError { Required, AgeOutOfRange, HeightOutOfRange, WeightOutOfRange, DaysOutOfRange }

data class ProfileValidation(
    val birthDate: ProfileError? = null,
    val height: ProfileError? = null,
    val weight: ProfileError? = null,
    val experience: ProfileError? = null,
    val activityLevel: ProfileError? = null,
    val trainingDays: ProfileError? = null,
    val goal: ProfileError? = null,
) {
    val isValid: Boolean
        get() = birthDate == null && height == null && weight == null &&
            experience == null && activityLevel == null && trainingDays == null && goal == null
}