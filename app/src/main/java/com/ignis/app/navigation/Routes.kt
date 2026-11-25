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
@Serializable data object AthleteProgress
@Serializable data object AthleteProfile
@Serializable data object AthleteWorkoutComplete