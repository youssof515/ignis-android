package com.ignis.app.navigation

import kotlinx.serialization.Serializable

// Root
@Serializable data object Welcome
@Serializable data object SignIn
@Serializable data class SignUp(val role: String = "ATHLETE")
@Serializable data object CoachShell
@Serializable data object AthleteShell
@Serializable data object GenderRequired
@Serializable data object AthleteOnboarding

// Coach tabs
@Serializable data object CoachHome
@Serializable data object CoachAthletes
@Serializable data object CoachTraining
/** [programId] null = a new program. */
@Serializable data class ProgramEditor(val programId: String? = null)
/** The exercise picker in pick mode: returns the slug to the editor through the back stack. */
@Serializable data object ProgramExercisePicker
@Serializable data object CoachNutrition
/** The best exercises of one group. [group] is the server value of an ExerciseGroup. */
@Serializable data class BestFor(val group: String)
@Serializable data class ExerciseCard(val slug: String, val inWorkout: Boolean = false)
@Serializable data object Settings
@Serializable data object Credits
@Serializable data object CoachAnalytics
@Serializable data class CoachAthleteDetail(val athleteId: String, val name: String)

// Athlete tabs
@Serializable data object AthleteToday
@Serializable data object AthleteWorkout
@Serializable data object AthleteNutrition
/** Add a food to [meal] (server value) of [date] (ISO yyyy-MM-dd). */
@Serializable data class FoodAdd(val date: String, val meal: String)
/** The AI food scanner (Beta) for [meal] (server value) of [date] (ISO yyyy-MM-dd). */
@Serializable data class FoodScan(val date: String, val meal: String)
@Serializable data object AthleteProgress
/** The numbers behind the Fire Map: weekly volume, personal records, trends, body weight. */
@Serializable data object ProgressDetail
@Serializable data object AthleteProfile
@Serializable data object AthleteWorkoutComplete
/** Starts the workout of program day [dayIndex] at once (Today's "Start workout"). */
@Serializable data class StartWorkout(val dayIndex: Int)
/** The exercise picker in pick mode for the running workout. */
@Serializable data object WorkoutExercisePicker
@Serializable data object WorkoutHistory
@Serializable data class WorkoutDetail(val sessionId: String)
/** Coach: one athlete's session, read-only (no delete). */
@Serializable data class CoachWorkoutDetail(val sessionId: String, val readOnly: Boolean = true)