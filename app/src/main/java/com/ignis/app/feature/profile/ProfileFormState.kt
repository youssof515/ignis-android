package com.ignis.app.feature.profile

import com.ignis.app.core.common.toDecimalOrNull
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.AthleteProfileDraft
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.ProfileError
import com.ignis.app.domain.model.ProfileValidation
import java.time.LocalDate

/** The editable fields shared by the onboarding steps and the profile edit form. */
data class ProfileFormState(
    val birthDate: LocalDate? = null,
    val heightText: String = "",
    val weightText: String = "",
    val experience: Experience? = null,
    val activityLevel: ActivityLevel? = null,
    val trainingDays: Int? = null,
    val goal: Goal? = null,
) {
    fun toDraft() = AthleteProfileDraft(
        birthDate = birthDate,
        heightCm = heightText.toDecimalOrNull(),
        weightKg = weightText.toDecimalOrNull(),
        experience = experience,
        activityLevel = activityLevel,
        trainingDaysPerWeek = trainingDays,
        goal = goal,
    )

    companion object {
        fun from(profile: AthleteProfile) = ProfileFormState(
            birthDate = profile.birthDate,
            heightText = profile.heightCm.toString().removeSuffix(".0"),
            experience = profile.experience,
            activityLevel = profile.activityLevel,
            trainingDays = profile.trainingDaysPerWeek,
            goal = profile.goal,
        )
    }
}

/** Messages shown under fields. "Required" is not shown (the NEXT/SAVE button is disabled instead). */
data class ProfileFormErrors(
    val birthDate: String? = null,
    val height: String? = null,
    val weight: String? = null,
)

fun ProfileValidation.toFieldErrors(form: ProfileFormState) = ProfileFormErrors(
    birthDate = birthDate?.takeIf { it != ProfileError.Required }?.toMessage(),
    height = height?.takeIf { it != ProfileError.Required || form.heightText.isNotBlank() }?.toMessage(),
    weight = weight?.takeIf { it != ProfileError.Required || form.weightText.isNotBlank() }?.toMessage(),
)