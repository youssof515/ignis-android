package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.AssignedProgram
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramAssignment
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.repository.ProgramRepository
import com.ignis.app.domain.volume.ExerciseMuscles
import com.ignis.app.domain.volume.FireLevel
import com.ignis.app.domain.volume.PerformedSet
import com.ignis.app.domain.volume.SetType
import com.ignis.app.domain.volume.WeeklyFireLevels
import com.ignis.app.domain.volume.WeeklyTargets
import com.ignis.app.domain.volume.Muscle
import com.ignis.app.domain.volume.MuscleRegion
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.roundToInt

// ---------------------------------------------------------------- validation

enum class ProgramField { NAME, WEEKS, DAYS, DAY_EXERCISES, SETS, REPS, REST, RPE }

/** One problem. [dayIndex] / [position] (0-based in the day) point at the day or exercise, when it is about one. */
data class ProgramFieldError(val field: ProgramField, val message: String, val dayIndex: Int? = null, val position: Int? = null)

object ProgramLimits {
    const val NAME_MAX = 60
    const val WEEKS_MIN = 1
    const val WEEKS_MAX = 16
    const val DAYS_MAX = 7
    const val SETS_MIN = 1
    const val SETS_MAX = 10
    const val REPS_MIN = 1
    const val REPS_MAX = 50
    const val REST_MIN = 15
    const val REST_MAX = 600
    const val RPE_MIN = 5.0
    const val RPE_MAX = 10.0
}

/** The same rules as the database checks, so the coach sees them before saving. Empty list = valid. */
class ValidateProgramUseCase @Inject constructor() {
    operator fun invoke(program: Program): List<ProgramFieldError> = buildList {
        val name = program.name.trim()
        if (name.isEmpty()) add(ProgramFieldError(ProgramField.NAME, "Name is required"))
        if (name.length > ProgramLimits.NAME_MAX) add(ProgramFieldError(ProgramField.NAME, "Name is too long (max ${ProgramLimits.NAME_MAX})"))
        if (program.weeks !in ProgramLimits.WEEKS_MIN..ProgramLimits.WEEKS_MAX) {
            add(ProgramFieldError(ProgramField.WEEKS, "Weeks must be ${ProgramLimits.WEEKS_MIN}–${ProgramLimits.WEEKS_MAX}"))
        }
        if (program.days.isEmpty() || program.days.size > ProgramLimits.DAYS_MAX) {
            add(ProgramFieldError(ProgramField.DAYS, "A program has 1–${ProgramLimits.DAYS_MAX} days"))
        }
        program.days.forEach { day ->
            if (day.exercises.isEmpty()) add(ProgramFieldError(ProgramField.DAY_EXERCISES, "${day.label}: add at least one exercise", day.dayIndex))
            day.exercises.forEachIndexed { i, e ->
                fun err(field: ProgramField, msg: String) = add(ProgramFieldError(field, "${e.exercise.name}: $msg", day.dayIndex, i))
                if (e.sets !in ProgramLimits.SETS_MIN..ProgramLimits.SETS_MAX) err(ProgramField.SETS, "sets must be 1–10")
                if (e.repsMin !in ProgramLimits.REPS_MIN..ProgramLimits.REPS_MAX || e.repsMax !in ProgramLimits.REPS_MIN..ProgramLimits.REPS_MAX) {
                    err(ProgramField.REPS, "reps must be 1–50")
                } else if (e.repsMin > e.repsMax) {
                    err(ProgramField.REPS, "min reps can't be more than max reps")
                }
                if (e.restSeconds !in ProgramLimits.REST_MIN..ProgramLimits.REST_MAX) err(ProgramField.REST, "rest must be 15–600 s")
                val rpe = e.targetRpe
                if (rpe != null && (rpe < ProgramLimits.RPE_MIN || rpe > ProgramLimits.RPE_MAX)) err(ProgramField.RPE, "RPE must be 5–10")
            }
        }
    }
}

// ---------------------------------------------------------------- repository actions

class GetMyProgramsUseCase @Inject constructor(private val repository: ProgramRepository) {
    suspend operator fun invoke(): Result<List<Program>> = repository.myPrograms()
}

class GetProgramUseCase @Inject constructor(private val repository: ProgramRepository) {
    suspend operator fun invoke(id: String): Result<Program> = repository.program(id)
}

/** Validates first; the repository is only called for a valid program. */
class SaveProgramUseCase @Inject constructor(
    private val repository: ProgramRepository,
    private val validate: ValidateProgramUseCase,
) {
    suspend operator fun invoke(program: Program): Result<Program> {
        val errors = validate(program)
        if (errors.isNotEmpty()) return Result.failure(ProgramValidationException(errors))
        val cleaned = program.copy(
            name = program.name.trim(),
            days = program.days.mapIndexed { i, d -> d.copy(dayIndex = i + 1, title = d.title.trim()) },
        )
        return repository.save(cleaned)
    }
}

class ProgramValidationException(val errors: List<ProgramFieldError>) : Exception("invalid program")

/** Copies a program as "<name> (copy)" (cut to fit the 60-character limit), not archived. */
class DuplicateProgramUseCase @Inject constructor(private val repository: ProgramRepository) {
    suspend operator fun invoke(id: String): Result<Program> = repository.duplicate(id)

    companion object {
        fun copyName(name: String): String {
            val suffix = " (copy)"
            return name.trim().take(ProgramLimits.NAME_MAX - suffix.length) + suffix
        }
    }
}

class ArchiveProgramUseCase @Inject constructor(private val repository: ProgramRepository) {
    suspend operator fun invoke(id: String, archived: Boolean = true): Result<Unit> = repository.setArchived(id, archived)
}

class AssignProgramUseCase @Inject constructor(private val repository: ProgramRepository) {
    suspend operator fun invoke(programId: String, athleteId: String, startDate: LocalDate): Result<String> =
        repository.assign(programId, athleteId, startDate)
}

class EndAssignmentUseCase @Inject constructor(private val repository: ProgramRepository) {
    suspend operator fun invoke(id: String): Result<Unit> = repository.endAssignment(id)
}

class GetMyActiveAssignmentsUseCase @Inject constructor(private val repository: ProgramRepository) {
    suspend operator fun invoke(): Result<List<ProgramAssignment>> = repository.myActiveAssignments()
}

class GetAssignedProgramUseCase @Inject constructor(private val repository: ProgramRepository) {
    suspend operator fun invoke(): Result<AssignedProgram?> = repository.assignedProgramForMe()
}

// ---------------------------------------------------------------- volume preview

/**
 * Weekly planned volume of a program, as Fire Map levels: the SAME formula as the athlete's Fire Map
 * ([WeeklyFireLevels] = [VolumeEngine] region volume vs [WeeklyTargets] for the program's goal).
 * Every planned set counts as one working set done this week, so a week done exactly as planned lights the
 * athlete's Fire Map like this preview.
 */
class ProgramVolumePreviewUseCase @Inject constructor() {

    private val levels = WeeklyFireLevels()

    operator fun invoke(program: Program): WeeklyFireLevels.Result {
        val (sets, exercises) = plannedWeek(program, PREVIEW_WEEK)
        return levels(sets, exercises, PREVIEW_WEEK, WeeklyTargets.forGoal(program.goal))
    }

    companion object {
        /** Any Monday: the preview has no calendar, it only needs every set inside one engine week. */
        private val PREVIEW_WEEK: LocalDate = LocalDate.of(2024, 1, 1)

        /** The program's week as performed working sets (one per planned set) and the exercises' muscles. */
        fun plannedWeek(program: Program, weekStart: LocalDate): Pair<List<PerformedSet>, List<ExerciseMuscles>> {
            val all = program.days.flatMap { it.exercises }
            val sets = all.flatMap { pe ->
                List(pe.sets.coerceAtLeast(0)) {
                    PerformedSet(exerciseId = pe.exercise.id, date = weekStart, setType = SetType.WORKING, reps = pe.repsMax, loadKg = 0.0, rir = null)
                }
            }
            val exercises = all.map { it.exercise }.distinctBy { it.id }.map { it.toExerciseMuscles() }
            return sets to exercises
        }
    }
}
// ---------------------------------------------------------------- today

/** What a program asks for on one date. */
sealed interface ProgramToday {
    data object NotStarted : ProgramToday
    data object Finished : ProgramToday
    data class Rest(val week: Int) : ProgramToday
    data class Training(val week: Int, val day: ProgramDay) : ProgramToday
}

/**
 * Maps a date to a program day. Day 1 is the start date's weekday; the program's N days are spread over each 7-day
 * week at slots round(i * 7 / N) (3 days -> week days 0, 2, 5), and the other days are rest days.
 */
object ProgramSchedule {
    fun trainingSlots(daysPerWeek: Int): List<Int> =
        if (daysPerWeek <= 0) emptyList() else (0 until daysPerWeek).map { i -> (i * 7.0 / daysPerWeek).roundToInt().coerceAtMost(6) }.distinct()

    fun weekOf(startDate: LocalDate, date: LocalDate): Int = (ChronoUnit.DAYS.between(startDate, date) / 7).toInt() + 1

    fun today(program: Program, startDate: LocalDate, date: LocalDate): ProgramToday {
        val offset = ChronoUnit.DAYS.between(startDate, date)
        if (offset < 0) return ProgramToday.NotStarted
        val week = (offset / 7).toInt() + 1
        if (week > program.weeks) return ProgramToday.Finished
        val slot = (offset % 7).toInt()
        val dayNumber = trainingSlots(program.days.size).indexOf(slot)
        val day = program.days.getOrNull(dayNumber) ?: return ProgramToday.Rest(week)
        return ProgramToday.Training(week, day)
    }
}

/** The muscle groups a list of programs works, for labels ("Chest, Back"). */
fun Program.mainMuscles(limit: Int = 3): List<Muscle> =
    days.flatMap { it.exercises }.flatMap { pe -> pe.exercise.regionsByLevel.filter { it.second >= 3 }.map { it.first.parent } }
        .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(limit).map { it.key }
