package com.ignis.app.domain.training

import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.ProgramGoal
import com.ignis.app.domain.model.WorkoutSession
import com.ignis.app.domain.volume.Muscle
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.PerformedSet
import com.ignis.app.domain.volume.SetType
import com.ignis.app.domain.volume.VolumeEngine
import com.ignis.app.domain.volume.WeeklyFireLevels
import com.ignis.app.domain.volume.WeeklyTargets
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil

/**
 * Fire Map week and Celebrate summary from real sessions. Pure; the same [WeeklyFireLevels] formula as the
 * program preview. Failed sets count (the muscle did the work); sets with 0 reps don't.
 */
object TrainingSummaries {

    private val engine = VolumeEngine()

    private fun performed(sessions: List<WorkoutSession>, zone: ZoneId): List<PerformedSet> = sessions.flatMap { s ->
        val date = s.startedAt.atZone(zone).toLocalDate()
        s.sets.map { PerformedSet(it.exerciseId, date, SetType.WORKING, it.reps, it.weightKg, rir = null, failed = it.failed) }
    }

    fun week(sessions: List<WorkoutSession>, library: List<Exercise>, weekStart: LocalDate, goal: ProgramGoal, zone: ZoneId): TrainingWeek {
        val sets = performed(sessions, zone)
        val used = sets.map { it.exerciseId }.toSet()
        val exercises = library.filter { it.id in used }.map { it.toExerciseMuscles() }
        val targets = WeeklyTargets.forGoal(goal)
        val levels = WeeklyFireLevels(engine)(sets, exercises, weekStart, targets)
        val volume = engine.weeklyVolume(sets, exercises, weekStart).perMuscle
        val muscles = Muscle.entries.associateWith { m ->
            val v = volume.getValue(m)
            MuscleWeek(done = v.direct, planned = targets[m] ?: 0.0, indirect = v.indirect)
        }
        return TrainingWeek(weekStart, levels.bodyLevels, muscles)
    }

    /**
     * What one finished workout gave, for Celebrate. [week] is this week INCLUDING the workout, so the body shows
     * the real weekly fire; the highlight is the group with the most direct sets in this workout.
     */
    fun summary(title: String, durationMinutes: Int, workout: WorkoutSession, library: List<Exercise>, week: TrainingWeek): WorkoutSummary {
        val byId = library.associateBy { it.id }
        val direct = HashMap<MuscleGroup, Int>()
        val support = HashSet<MuscleGroup>()
        workout.sets.filter { it.reps > 0 }.forEach { set ->
            val muscles = byId[set.exerciseId]?.toExerciseMuscles() ?: return@forEach
            muscles.contributions.forEach { c ->
                val group = MuscleGroup.entries.firstOrNull { c.muscle in it.muscles } ?: return@forEach
                if (c.coefficient >= 1.0) direct[group] = (direct[group] ?: 0) + 1 else if (c.coefficient > 0) support += group
            }
        }
        val gains = direct.entries.sortedByDescending { it.value }.map { MuscleGain(it.key, it.value, support = false) } +
            (support - direct.keys).map { MuscleGain(it, 0, support = true) }
        val highlight = direct.maxByOrNull { it.value }?.key ?: MuscleGroup.CHEST
        val left = highlight.muscles.sumOf { m -> week.muscles[m]?.let { (it.planned - it.done).coerceAtLeast(0.0) } ?: 0.0 }
        return WorkoutSummary(
            title = title.uppercase(),
            durationMinutes = durationMinutes,
            totalSets = workout.sets.size,
            gains = gains,
            regionLevels = week.regionLevels,
            highlightGroup = highlight,
            highlightSetsLeft = ceil(left).toInt(),
        )
    }
}

/**
 * The workout just finished on this phone, kept in memory so Celebrate can show it at once (also offline,
 * before it is uploaded). Cleared after it is shown.
 */
object JustFinishedWorkout {
    @Volatile var athleteId: String? = null
    @Volatile var summary: WorkoutSummary? = null
    @Volatile var pendingUpload: Boolean = false

    fun set(athleteId: String, summary: WorkoutSummary, pending: Boolean) {
        this.athleteId = athleteId
        this.summary = summary
        this.pendingUpload = pending
    }

    fun take(athleteId: String): Pair<WorkoutSummary, Boolean>? {
        val s = summary?.takeIf { this.athleteId == athleteId } ?: return null
        return s to pendingUpload
    }
}
