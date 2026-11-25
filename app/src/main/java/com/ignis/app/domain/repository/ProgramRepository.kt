package com.ignis.app.domain.repository

import com.ignis.app.domain.model.AssignedProgram
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramAssignment
import java.time.LocalDate

/** Failures are `Result.failure(ProgramException(programError))`. The server (RLS) enforces who may do what. */
interface ProgramRepository {
    /** The signed-in coach's programs, archived ones included, with their days and exercises. */
    suspend fun myPrograms(): Result<List<Program>>
    suspend fun program(id: String): Result<Program>

    /** Creates or updates the whole tree (program, days, exercises). Returns the saved program with its ids. */
    suspend fun save(program: Program): Result<Program>
    suspend fun duplicate(id: String): Result<Program>
    suspend fun setArchived(id: String, archived: Boolean): Result<Unit>

    /** Ends the athlete's current active assignment and starts this one. Returns the new assignment id. */
    suspend fun assign(programId: String, athleteId: String, startDate: LocalDate): Result<String>
    suspend fun endAssignment(id: String): Result<Unit>

    /** Active assignments the signed-in coach created (for "Assigned to N" and the athlete detail). */
    suspend fun myActiveAssignments(): Result<List<ProgramAssignment>>

    /** The signed-in athlete's active program, or null. */
    suspend fun assignedProgramForMe(): Result<AssignedProgram?>
}
