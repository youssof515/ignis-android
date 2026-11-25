package com.ignis.app

import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.domain.repository.AthleteProfileRepository
import java.time.LocalDate

class FakeAthleteProfileRepository : AthleteProfileRepository {
    var profile: Result<AthleteProfile?> = Result.success(null)
    var history: Result<List<WeightEntry>> = Result.success(emptyList())
    var saveResult: Result<Unit> = Result.success(Unit)
    var logResult: Result<Unit> = Result.success(Unit)

    val savedProfiles = mutableListOf<AthleteProfile>()
    val loggedWeights = mutableListOf<Pair<LocalDate, Double>>()

    override suspend fun myProfile() = profile
    override suspend fun athleteProfile(athleteId: String) = profile

    var gender: Result<Gender?> = Result.success(Gender.MALE)
    override suspend fun athleteGender(athleteId: String) = gender

    override suspend fun saveMyProfile(profile: AthleteProfile): Result<Unit> {
        savedProfiles += profile
        return saveResult
    }

    override suspend fun logWeight(date: LocalDate, kg: Double, waistCm: Double?): Result<Unit> {
        loggedWeights += date to kg
        // Same day replaces: keep the history consistent like the real upsert does.
        val current = (history.getOrNull() ?: emptyList()).filterNot { it.date == date }
        history = Result.success((listOf(WeightEntry(date, kg, waistCm)) + current).sortedByDescending { it.date })
        return logResult
    }

    override suspend fun weightHistory(athleteId: String, days: Int) = history
}