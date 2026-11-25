package com.ignis.app.domain.repository

import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.WeightEntry
import java.time.LocalDate

interface AthleteProfileRepository {
    suspend fun myProfile(): Result<AthleteProfile?>

    /** Upsert. */
    suspend fun saveMyProfile(profile: AthleteProfile): Result<Unit>

    suspend fun athleteProfile(athleteId: String): Result<AthleteProfile?>

    /** The gender on an athlete's account (null when it was never set). A linked coach can read it. */
    suspend fun athleteGender(athleteId: String): Result<Gender?>

    /** Upsert on (athlete, date): logging again on the same day replaces the entry. */
    suspend fun logWeight(date: LocalDate, kg: Double, waistCm: Double?): Result<Unit>

    /** Entries of the last [days] days (including today), newest first. */
    suspend fun weightHistory(athleteId: String, days: Int): Result<List<WeightEntry>>
}