package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AthleteProfileDraft
import com.ignis.app.domain.model.ProfileError
import com.ignis.app.domain.model.ProfileValidation
import java.time.LocalDate
import javax.inject.Inject

/** Pure validation: age 13..100, height 100..250, weight 25..350, days 0..7, all choices selected. */
class ValidateAthleteProfileUseCase @Inject constructor() {

    private val calculateAge = CalculateAgeUseCase()

    operator fun invoke(
        draft: AthleteProfileDraft,
        today: LocalDate,
        requireWeight: Boolean = true,
    ): ProfileValidation = ProfileValidation(
        birthDate = draft.birthDate?.let { birth ->
            val age = calculateAge(birth, today)
            if (birth.isAfter(today) || age !in MIN_AGE..MAX_AGE) ProfileError.AgeOutOfRange else null
        } ?: if (draft.birthDate == null) ProfileError.Required else null,
        height = rangeError(draft.heightCm, MIN_HEIGHT, MAX_HEIGHT, ProfileError.HeightOutOfRange, required = true),
        weight = weightError(draft.weightKg, required = requireWeight),
        experience = if (draft.experience == null) ProfileError.Required else null,
        activityLevel = if (draft.activityLevel == null) ProfileError.Required else null,
        trainingDays = draft.trainingDaysPerWeek.let {
            when {
                it == null -> ProfileError.Required
                it !in MIN_DAYS..MAX_DAYS -> ProfileError.DaysOutOfRange
                else -> null
            }
        },
        goal = if (draft.goal == null) ProfileError.Required else null,
    )

    /** Weight rule on its own, used by the "log weight" field too. */
    fun weightError(weightKg: Double?, required: Boolean = true): ProfileError? =
        rangeError(weightKg, MIN_WEIGHT, MAX_WEIGHT, ProfileError.WeightOutOfRange, required)

    private fun rangeError(value: Double?, min: Double, max: Double, error: ProfileError, required: Boolean): ProfileError? =
        when {
            value == null -> if (required) ProfileError.Required else null
            value < min || value > max -> error
            else -> null
        }

    companion object {
        const val MIN_AGE = 13
        const val MAX_AGE = 100
        const val MIN_HEIGHT = 100.0
        const val MAX_HEIGHT = 250.0
        const val MIN_WEIGHT = 25.0
        const val MAX_WEIGHT = 350.0
        const val MIN_DAYS = 0
        const val MAX_DAYS = 7
    }
}