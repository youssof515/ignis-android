package com.ignis.app.domain.training

import com.ignis.app.domain.volume.Muscle
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.MuscleRegion
import java.time.LocalDate

/** One muscle's week: direct sets done and planned, plus indirect ("support") volume. */
data class MuscleWeek(val done: Double, val planned: Double, val indirect: Double)

data class TrainingWeek(
    val weekStart: LocalDate,
    /** Fire level 0..4 per region. */
    val regionLevels: Map<MuscleRegion, Int>,
    val muscles: Map<Muscle, MuscleWeek>,
)

/** What a finished workout gave to a muscle group: whole direct sets, or "support" for indirect work. */
data class MuscleGain(val group: MuscleGroup, val directSets: Int, val support: Boolean)

data class WorkoutSummary(
    val title: String,
    val durationMinutes: Int,
    val totalSets: Int,
    val gains: List<MuscleGain>,
    val regionLevels: Map<MuscleRegion, Int>,
    /** The muscle the summary highlights ("Chest is now burning: 2 sets left this week"). */
    val highlightGroup: MuscleGroup,
    val highlightSetsLeft: Int,
    /** Records this workout beat (empty when none, or when the records were not known yet). */
    val newRecords: List<com.ignis.app.domain.progress.NewRecord> = emptyList(),
)

/**
 * Where the screens get their training numbers. Real workout logging arrives in Mission 11; until then
 * SupabaseTrainingDataSource (logged workouts) is bound; before the first workout a per-build fallback answers
 * (sample data in debug builds only).
 */
interface TrainingDataSource {
    suspend fun week(athleteId: String, weekStart: LocalDate): Result<TrainingWeek>
    suspend fun lastWorkout(athleteId: String): Result<WorkoutSummary?>
}