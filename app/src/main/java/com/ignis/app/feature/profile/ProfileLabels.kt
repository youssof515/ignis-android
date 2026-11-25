package com.ignis.app.feature.profile

import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.ProfileError
import com.ignis.app.domain.model.Sex

fun Sex.label() = when (this) {
    Sex.MALE -> "Male"
    Sex.FEMALE -> "Female"
}

fun Experience.label() = when (this) {
    Experience.BEGINNER -> "Beginner"
    Experience.INTERMEDIATE -> "Intermediate"
    Experience.ADVANCED -> "Advanced"
}

fun Experience.description() = when (this) {
    Experience.BEGINNER -> "Less than a year of regular training"
    Experience.INTERMEDIATE -> "1 to 3 years of regular training"
    Experience.ADVANCED -> "More than 3 years of regular training"
}

fun ActivityLevel.label() = when (this) {
    ActivityLevel.SEDENTARY -> "Sedentary"
    ActivityLevel.LIGHT -> "Light"
    ActivityLevel.MODERATE -> "Moderate"
    ActivityLevel.ACTIVE -> "Active"
    ActivityLevel.VERY_ACTIVE -> "Very active"
}

fun ActivityLevel.description() = when (this) {
    ActivityLevel.SEDENTARY -> "Desk job, little movement"
    ActivityLevel.LIGHT -> "On your feet some of the day"
    ActivityLevel.MODERATE -> "Active most of the day"
    ActivityLevel.ACTIVE -> "Physical job or very active days"
    ActivityLevel.VERY_ACTIVE -> "Heavy physical work every day"
}

fun Goal.label() = when (this) {
    Goal.FAT_LOSS -> "Fat loss"
    Goal.MAINTENANCE -> "Maintenance"
    Goal.MUSCLE_GAIN -> "Muscle gain"
}

fun ProfileError.toMessage(): String = when (this) {
    ProfileError.Required -> "Required"
    ProfileError.AgeOutOfRange -> "Age must be between 13 and 100"
    ProfileError.HeightOutOfRange -> "Height must be between 100 and 250 cm"
    ProfileError.WeightOutOfRange -> "Weight must be between 25 and 350 kg"
    ProfileError.DaysOutOfRange -> "Choose 0 to 7 days"
}