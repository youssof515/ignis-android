package com.ignis.app.domain.model

import java.time.LocalDate

enum class ProgramGoal(val serverValue: String, val label: String) {
    STRENGTH("strength", "Strength"),
    HYPERTROPHY("hypertrophy", "Hypertrophy"),
    FAT_LOSS("fat_loss", "Fat loss"),
    GENERAL("general", "General");

    companion object {
        fun fromServer(value: String?): ProgramGoal = entries.firstOrNull { it.serverValue == value } ?: GENERAL
    }
}

/** One exercise of a program day. [id] is null until saved. */
data class ProgramExercise(
    val id: String? = null,
    val exercise: Exercise,
    val sets: Int = 3,
    val repsMin: Int = 8,
    val repsMax: Int = 12,
    val restSeconds: Int = 90,
    val targetRpe: Double? = null,
    val notes: String = "",
) {
    /** "3 × 8–12 · 90 s · RPE 8" */
    val summary: String
        get() {
            val reps = if (repsMin == repsMax) "$repsMin" else "$repsMin–$repsMax"
            val rpe = targetRpe?.let { " · RPE ${formatRpe(it)}" }.orEmpty()
            return "$sets × $reps · $restSeconds s$rpe"
        }

    companion object {
        fun formatRpe(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
    }
}

/** [dayIndex] is 1..7 in program order. [title] is optional ("Push"). */
data class ProgramDay(
    val id: String? = null,
    val dayIndex: Int,
    val title: String = "",
    val exercises: List<ProgramExercise> = emptyList(),
) {
    val label: String get() = if (title.isBlank()) "Day $dayIndex" else "Day $dayIndex · $title"
}

data class Program(
    val id: String? = null,
    val coachId: String? = null,
    val name: String = "",
    val goal: ProgramGoal = ProgramGoal.HYPERTROPHY,
    val weeks: Int = 4,
    val notes: String = "",
    val isArchived: Boolean = false,
    val days: List<ProgramDay> = listOf(ProgramDay(dayIndex = 1)),
) {
    val daysPerWeek: Int get() = days.size
}

enum class AssignmentStatus(val serverValue: String) {
    ACTIVE("active"), ENDED("ended");

    companion object {
        fun fromServer(value: String?): AssignmentStatus = if (value == "active") ACTIVE else ENDED
    }
}

data class ProgramAssignment(
    val id: String,
    val programId: String,
    val coachId: String,
    val athleteId: String,
    val startDate: LocalDate,
    val status: AssignmentStatus,
)

/** What an athlete sees: the assignment, the program (read-only) and the coach's name. */
data class AssignedProgram(
    val assignment: ProgramAssignment,
    val program: Program,
    val coachName: String,
)

sealed class ProgramError {
    /** The server refused it (RLS or one of the program RPCs). */
    data object NotAllowed : ProgramError()
    data object Network : ProgramError()
    data object NotFound : ProgramError()
    data class Unknown(val message: String?) : ProgramError()
}

class ProgramException(val error: ProgramError, cause: Throwable? = null) : Exception(error.toString(), cause)
