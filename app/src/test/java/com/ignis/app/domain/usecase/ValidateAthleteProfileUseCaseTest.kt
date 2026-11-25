package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.AthleteProfileDraft
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.ProfileError
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidateAthleteProfileUseCaseTest {
    private val validate = ValidateAthleteProfileUseCase()
    private val today = LocalDate.of(2026, 11, 17)

    private fun valid() = AthleteProfileDraft(
        birthDate = LocalDate.of(1998, 4, 2),
        heightCm = 178.0,
        weightKg = 82.4,
        experience = Experience.INTERMEDIATE,
        activityLevel = ActivityLevel.MODERATE,
        trainingDaysPerWeek = 4,
        goal = Goal.MUSCLE_GAIN,
    )

    @Test
    fun validDraft_passes() {
        assertTrue(validate(valid(), today).isValid)
    }

    @Test
    fun emptyDraft_requiresEverything() {
        val result = validate(AthleteProfileDraft(), today)
        assertEquals(ProfileError.Required, result.birthDate)
        assertEquals(ProfileError.Required, result.height)
        assertEquals(ProfileError.Required, result.weight)
        assertEquals(ProfileError.Required, result.experience)
        assertEquals(ProfileError.Required, result.activityLevel)
        assertEquals(ProfileError.Required, result.trainingDays)
        assertEquals(ProfileError.Required, result.goal)
    }

    @Test
    fun ageBoundaries() {
        // 13 today is allowed, 13 tomorrow (still 12) is not; 100 allowed, 101 not.
        assertNull(validate(valid().copy(birthDate = today.minusYears(13)), today).birthDate)
        assertEquals(ProfileError.AgeOutOfRange, validate(valid().copy(birthDate = today.minusYears(13).plusDays(1)), today).birthDate)
        assertNull(validate(valid().copy(birthDate = today.minusYears(100)), today).birthDate)
        assertEquals(ProfileError.AgeOutOfRange, validate(valid().copy(birthDate = today.minusYears(101)), today).birthDate)
    }

    @Test
    fun futureBirthDate_isRejected() {
        assertEquals(ProfileError.AgeOutOfRange, validate(valid().copy(birthDate = today.plusDays(1)), today).birthDate)
    }

    @Test
    fun heightBoundaries() {
        assertNull(validate(valid().copy(heightCm = 100.0), today).height)
        assertNull(validate(valid().copy(heightCm = 250.0), today).height)
        assertEquals(ProfileError.HeightOutOfRange, validate(valid().copy(heightCm = 99.9), today).height)
        assertEquals(ProfileError.HeightOutOfRange, validate(valid().copy(heightCm = 250.1), today).height)
    }

    @Test
    fun weightBoundaries() {
        assertNull(validate(valid().copy(weightKg = 25.0), today).weight)
        assertNull(validate(valid().copy(weightKg = 350.0), today).weight)
        assertEquals(ProfileError.WeightOutOfRange, validate(valid().copy(weightKg = 24.9), today).weight)
        assertEquals(ProfileError.WeightOutOfRange, validate(valid().copy(weightKg = 350.1), today).weight)
    }

    @Test
    fun weightIsOptional_whenNotRequired() {
        assertTrue(validate(valid().copy(weightKg = null), today, requireWeight = false).isValid)
    }

    @Test
    fun trainingDaysBoundaries() {
        assertNull(validate(valid().copy(trainingDaysPerWeek = 0), today).trainingDays)
        assertNull(validate(valid().copy(trainingDaysPerWeek = 7), today).trainingDays)
        assertEquals(ProfileError.DaysOutOfRange, validate(valid().copy(trainingDaysPerWeek = 8), today).trainingDays)
        assertEquals(ProfileError.DaysOutOfRange, validate(valid().copy(trainingDaysPerWeek = -1), today).trainingDays)
    }
}