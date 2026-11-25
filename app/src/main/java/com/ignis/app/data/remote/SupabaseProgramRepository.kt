package com.ignis.app.data.remote

import com.ignis.app.core.common.safeWarn
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.AssignedProgram
import com.ignis.app.domain.model.AssignmentStatus
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramAssignment
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.model.ProgramError
import com.ignis.app.domain.model.ProgramException
import com.ignis.app.domain.model.ProgramExercise
import com.ignis.app.domain.model.ProgramGoal
import com.ignis.app.domain.repository.ProgramRepository
import com.ignis.app.domain.usecase.DuplicateProgramUseCase
import com.ignis.app.domain.usecase.isNetworkError
import com.ignis.app.domain.usecase.retryOnNetwork
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// ---------------------------------------------------------------- DTOs (read)

@Serializable
private data class ProgramRowDto(
    val id: String,
    @SerialName("coach_id") val coachId: String,
    val name: String,
    val goal: String,
    val weeks: Int = 4,
    val notes: String? = null,
    @SerialName("is_archived") val isArchived: Boolean = false,
    @SerialName("program_days") val days: List<DayRowDto> = emptyList(),
)

@Serializable
private data class DayRowDto(
    val id: String,
    @SerialName("day_index") val dayIndex: Int,
    val title: String = "",
    @SerialName("program_exercises") val exercises: List<ExerciseRowDto> = emptyList(),
)

@Serializable
private data class ExerciseRowDto(
    val id: String,
    @SerialName("exercise_id") val exerciseId: String,
    val position: Int,
    val sets: Int,
    @SerialName("reps_min") val repsMin: Int,
    @SerialName("reps_max") val repsMax: Int,
    @SerialName("rest_seconds") val restSeconds: Int = 90,
    @SerialName("target_rpe") val targetRpe: Double? = null,
    val notes: String? = null,
)

@Serializable
private data class AssignmentDto(
    val id: String,
    @SerialName("program_id") val programId: String,
    @SerialName("coach_id") val coachId: String,
    @SerialName("athlete_id") val athleteId: String,
    @SerialName("start_date") val startDate: String,
    val status: String,
)

@Serializable
private data class IdDto(val id: String)

@Serializable
private data class DayIdDto(val id: String, @SerialName("day_index") val dayIndex: Int)

@Serializable
private data class NameDto(val id: String, @SerialName("full_name") val fullName: String = "")

// ---------------------------------------------------------------- DTOs (write; no defaults, so every field is sent)

@Serializable
private data class ProgramWriteDto(
    @SerialName("coach_id") val coachId: String,
    val name: String,
    val goal: String,
    val weeks: Int,
    val notes: String?,
    @SerialName("is_archived") val isArchived: Boolean,
)

@Serializable
private data class DayWriteDto(
    @SerialName("program_id") val programId: String,
    @SerialName("day_index") val dayIndex: Int,
    val title: String,
)

@Serializable
private data class ExerciseWriteDto(
    @SerialName("day_id") val dayId: String,
    @SerialName("exercise_id") val exerciseId: String,
    val position: Int,
    val sets: Int,
    @SerialName("reps_min") val repsMin: Int,
    @SerialName("reps_max") val repsMax: Int,
    @SerialName("rest_seconds") val restSeconds: Int,
    @SerialName("target_rpe") val targetRpe: Double?,
    val notes: String?,
)

@Serializable
private data class ArchiveDto(@SerialName("is_archived") val isArchived: Boolean)

private const val TREE = "id, coach_id, name, goal, weeks, notes, is_archived, " +
    "program_days(id, day_index, title, program_exercises(id, exercise_id, position, sets, reps_min, reps_max, rest_seconds, target_rpe, notes))"

/**
 * Programs on Supabase. Every rule (who may read or write what) is enforced by RLS and the
 * assign_program / end_assignment RPCs (docs/sql/mission_10_programs.sql); this class only maps.
 */
@Singleton
class SupabaseProgramRepository @Inject constructor(
    private val client: SupabaseClient,
    private val exercises: ExerciseRepository,
) : ProgramRepository {

    private fun me(): String = client.auth.currentUserOrNull()?.id ?: throw ProgramException(ProgramError.NotAllowed)

    override suspend fun myPrograms(): Result<List<Program>> = call("myPrograms") {
        val me = me()
        val rows = net {
            client.from("programs").select(Columns.raw(TREE)) {
                filter { eq("coach_id", me) }
                order("updated_at", Order.DESCENDING)
            }.decodeList<ProgramRowDto>()
        }
        val library = library()
        rows.map { it.toDomain(library) }
    }

    override suspend fun program(id: String): Result<Program> = call("program") { loadProgram(id) }

    private suspend fun loadProgram(id: String): Program {
        val row = net {
            client.from("programs").select(Columns.raw(TREE)) { filter { eq("id", id) } }.decodeList<ProgramRowDto>()
        }.firstOrNull() ?: throw ProgramException(ProgramError.NotFound)
        return row.toDomain(library())
    }

    /**
     * Writes the program row, then replaces its children: delete the old days (their exercises go with them by
     * cascade), insert the new days, then the new exercises. Every step retries on network errors.
     */
    override suspend fun save(program: Program): Result<Program> = call("save") {
        val me = me()
        val write = ProgramWriteDto(me, program.name.trim(), program.goal.serverValue, program.weeks, program.notes.ifBlank { null }, program.isArchived)
        val id = program.id ?: net {
            client.from("programs").insert(write) { select(Columns.list("id")) }.decodeSingle<IdDto>().id
        }
        if (program.id != null) {
            net { client.from("programs").update(write) { filter { eq("id", id) } } }
            net { client.from("program_days").delete { filter { eq("program_id", id) } } }
        }
        if (program.days.isNotEmpty()) {
            val days = net {
                client.from("program_days")
                    .insert(program.days.mapIndexed { i, d -> DayWriteDto(id, i + 1, d.title.trim()) }) { select(Columns.list("id", "day_index")) }
                    .decodeList<DayIdDto>()
            }.associate { it.dayIndex to it.id }
            val rows = program.days.flatMapIndexed { i, d ->
                val dayId = days.getValue(i + 1)
                d.exercises.mapIndexed { position, e ->
                    ExerciseWriteDto(dayId, e.exercise.id, position + 1, e.sets, e.repsMin, e.repsMax, e.restSeconds, e.targetRpe, e.notes.ifBlank { null })
                }
            }
            if (rows.isNotEmpty()) net { client.from("program_exercises").insert(rows) }
        }
        loadProgram(id)
    }

    override suspend fun duplicate(id: String): Result<Program> {
        val original = program(id).getOrElse { return Result.failure(it) }
        val copy = original.copy(
            id = null,
            name = DuplicateProgramUseCase.copyName(original.name),
            isArchived = false,
            days = original.days.map { d -> d.copy(id = null, exercises = d.exercises.map { it.copy(id = null) }) },
        )
        return save(copy)
    }

    override suspend fun setArchived(id: String, archived: Boolean): Result<Unit> = call("setArchived") {
        net { client.from("programs").update(ArchiveDto(archived)) { filter { eq("id", id) } } }
        Unit
    }

    override suspend fun assign(programId: String, athleteId: String, startDate: LocalDate): Result<String> = call("assign") {
        net {
            client.postgrest.rpc(
                "assign_program",
                buildJsonObject {
                    put("p_program_id", programId)
                    put("p_athlete_id", athleteId)
                    put("p_start_date", startDate.toString())
                },
            ).decodeAs<String>()
        }
    }

    override suspend fun endAssignment(id: String): Result<Unit> = call("endAssignment") {
        net { client.postgrest.rpc("end_assignment", buildJsonObject { put("p_assignment_id", id) }) }
        Unit
    }

    override suspend fun myActiveAssignments(): Result<List<ProgramAssignment>> = call("myActiveAssignments") {
        val me = me()
        net {
            client.from("program_assignments").select {
                filter {
                    eq("coach_id", me)
                    eq("status", "active")
                }
            }.decodeList<AssignmentDto>()
        }.map { it.toDomain() }
    }

    override suspend fun assignedProgramForMe(): Result<AssignedProgram?> = call("assignedProgramForMe") {
        val me = me()
        val assignment = net {
            client.from("program_assignments").select {
                filter {
                    eq("athlete_id", me)
                    eq("status", "active")
                }
            }.decodeList<AssignmentDto>()
        }.firstOrNull()?.toDomain() ?: return@call null
        val program = loadProgram(assignment.programId)
        val coachName = net {
            client.from("profiles").select(Columns.list("id", "full_name")) { filter { eq("id", assignment.coachId) } }.decodeList<NameDto>()
        }.firstOrNull()?.fullName.orEmpty()
        AssignedProgram(assignment, program, coachName)
    }

    // ---------------------------------------------------------------- helpers

    private suspend fun library(): Map<String, Exercise> = exercises.all().associateBy { it.id }

    private fun ProgramRowDto.toDomain(library: Map<String, Exercise>) = Program(
        id = id,
        coachId = coachId,
        name = name,
        goal = ProgramGoal.fromServer(goal),
        weeks = weeks,
        notes = notes.orEmpty(),
        isArchived = isArchived,
        days = days.sortedBy { it.dayIndex }.map { d ->
            ProgramDay(
                id = d.id,
                dayIndex = d.dayIndex,
                title = d.title,
                // An exercise missing from the library (deleted later) is skipped rather than shown wrong.
                exercises = d.exercises.sortedBy { it.position }.mapNotNull { e ->
                    val exercise = library[e.exerciseId] ?: return@mapNotNull null
                    ProgramExercise(e.id, exercise, e.sets, e.repsMin, e.repsMax, e.restSeconds, e.targetRpe, e.notes.orEmpty())
                },
            )
        },
    )

    private fun AssignmentDto.toDomain() = ProgramAssignment(
        id = id,
        programId = programId,
        coachId = coachId,
        athleteId = athleteId,
        startDate = LocalDate.parse(startDate),
        status = AssignmentStatus.fromServer(status),
    )

    /** One network request, retried with backoff on network errors only. */
    private suspend fun <T> net(block: suspend () -> T): T =
        retryOnNetwork(isRetryable = { it.isNetworkError() || it.isTransport() }, block = block)

    private fun Throwable.isTransport(): Boolean =
        this is io.github.jan.supabase.exceptions.HttpRequestException || this is io.ktor.client.plugins.HttpRequestTimeoutException

    private suspend fun <T> call(name: String, block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: ProgramException) {
        Result.failure(e)
    } catch (e: Exception) {
        safeWarn("$name failed", e)
        Result.failure(ProgramException(e.toProgramError(), e))
    }

    private fun Throwable.toProgramError(): ProgramError {
        val text = (message ?: "").lowercase()
        return when {
            isNetworkError() || isTransport() -> ProgramError.Network
            "42501" in text || "row-level security" in text || "permission denied" in text || "not allowed" in text -> ProgramError.NotAllowed
            "pgrst116" in text -> ProgramError.NotFound
            else -> ProgramError.Unknown(message)
        }
    }
}
