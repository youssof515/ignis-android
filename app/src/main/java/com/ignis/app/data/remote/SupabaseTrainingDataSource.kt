package com.ignis.app.data.remote

import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.ProgramGoal
import com.ignis.app.domain.repository.WorkoutRepository
import com.ignis.app.domain.training.JustFinishedWorkout
import com.ignis.app.domain.training.TrainingDataSource
import com.ignis.app.domain.training.TrainingSummaries
import com.ignis.app.domain.training.TrainingWeek
import com.ignis.app.domain.training.WorkoutSummary
import java.time.Clock
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Real training numbers from the athlete's logged sessions (this week, VolumeEngine via [TrainingSummaries]).
 * Until the athlete has logged anything, [fallback] answers: sample data in debug builds, empty in release.
 */
@Singleton
class SupabaseTrainingDataSource @Inject constructor(
    private val workouts: WorkoutRepository,
    private val exercises: ExerciseRepository,
    private val clock: Clock,
    @Named(FALLBACK) private val fallback: TrainingDataSource,
) : TrainingDataSource {

    private val zone: ZoneId get() = clock.zone

    override suspend fun week(athleteId: String, weekStart: java.time.LocalDate): Result<TrainingWeek> {
        val from = weekStart.atStartOfDay(zone).toInstant()
        val to = weekStart.plusDays(7).atStartOfDay(zone).toInstant()
        val sessions = workouts.athleteSessions(athleteId, from, to).getOrElse { return Result.failure(it) }
        if (sessions.isEmpty() && !hasAnySession(athleteId)) return fallback.week(athleteId, weekStart)
        val library = runCatching { exercises.all() }.getOrElse { return Result.failure(it) }
        return Result.success(TrainingSummaries.week(sessions, library, weekStart, ProgramGoal.HYPERTROPHY, zone))
    }

    override suspend fun lastWorkout(athleteId: String): Result<WorkoutSummary?> {
        JustFinishedWorkout.take(athleteId)?.let { return Result.success(it.first) }
        val now = clock.instant()
        val recent = workouts.athleteSessions(athleteId, now.minus(14, ChronoUnit.DAYS), now.plus(1, ChronoUnit.DAYS))
            .getOrElse { return Result.failure(it) }
        val last = recent.firstOrNull() ?: return fallback.lastWorkout(athleteId)
        val library = runCatching { exercises.all() }.getOrElse { return Result.failure(it) }
        val weekStart = last.startedAt.atZone(zone).toLocalDate().with(java.time.DayOfWeek.MONDAY)
        val week = TrainingSummaries.week(recent, library, weekStart, ProgramGoal.HYPERTROPHY, zone)
        return Result.success(TrainingSummaries.summary(last.title, last.durationMinutes, last, library, week))
    }

    private suspend fun hasAnySession(athleteId: String): Boolean {
        val now = clock.instant()
        return workouts.athleteSessions(athleteId, now.minus(365, ChronoUnit.DAYS), now.plus(1, ChronoUnit.DAYS))
            .getOrNull()?.isNotEmpty() == true
    }

    companion object {
        const val FALLBACK = "training_fallback"
    }
}
