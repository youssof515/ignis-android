package com.ignis.app.feature.coach.athletedetail

import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.domain.volume.FireLevel
import com.ignis.app.domain.volume.Muscle
import com.ignis.app.domain.volume.MuscleRegion

/** DONE = target reached (or nothing planned), ON_TRACK = warming or burning, LOW = embers or ash. */
enum class VolumeStatus { DONE, ON_TRACK, LOW }

data class VolumeRow(val muscle: Muscle, val done: Double, val planned: Double, val indirect: Double) {
    val level: FireLevel get() = FireLevel.of(done, planned)
    val status: VolumeStatus
        get() = when {
            planned <= 0.0 -> VolumeStatus.DONE
            level == FireLevel.ON_FIRE -> VolumeStatus.DONE
            level == FireLevel.BURNING || level == FireLevel.WARMING -> VolumeStatus.ON_TRACK
            else -> VolumeStatus.LOW
        }
}

data class CoachAthleteDetailUiState(
    val name: String = "",
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val profile: AthleteProfile? = null,
    val age: Int? = null,
    val latestWeightKg: Double? = null,
    val sevenDayAverageKg: Double? = null,
    /** Newest first, at most 10. */
    val recentWeights: List<WeightEntry> = emptyList(),
    /** The athlete's gender: it decides the body drawing and the fire colors of the fire map card. */
    val gender: Gender? = null,
    /** What the athlete sees on the Fire Map. */
    val fireLevels: Map<MuscleRegion, Int> = emptyMap(),
    /** Direct sets done / planned per muscle this week. */
    val weeklyVolume: List<VolumeRow> = emptyList(),
) {
    val profileMissing: Boolean get() = !isLoading && errorMessage == null && profile == null
}