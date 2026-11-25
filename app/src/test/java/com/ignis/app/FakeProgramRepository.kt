package com.ignis.app

import com.ignis.app.domain.model.AssignedProgram
import com.ignis.app.domain.model.AssignmentStatus
import com.ignis.app.domain.model.BodyView
import com.ignis.app.domain.model.Equipment
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.domain.model.Motion
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramAssignment
import com.ignis.app.domain.model.ProgramError
import com.ignis.app.domain.model.ProgramException
import com.ignis.app.domain.repository.ProgramRepository
import com.ignis.app.domain.usecase.DuplicateProgramUseCase
import java.time.LocalDate

/** In-memory programs for ViewModel tests. */
class FakeProgramRepository : ProgramRepository {
    val programs = linkedMapOf<String, Program>()
    val assignments = mutableListOf<ProgramAssignment>()
    var assigned: AssignedProgram? = null
    var failWith: ProgramError? = null
    var saveCalls = 0
    private var nextId = 1

    private fun <T> result(value: () -> T): Result<T> =
        failWith?.let { Result.failure(ProgramException(it)) } ?: runCatching(value)

    override suspend fun myPrograms() = result { programs.values.toList() }
    override suspend fun program(id: String) = result { programs[id] ?: throw ProgramException(ProgramError.NotFound) }

    override suspend fun save(program: Program) = result {
        saveCalls++
        val saved = program.copy(id = program.id ?: "p${nextId++}")
        programs[saved.id!!] = saved
        saved
    }

    override suspend fun duplicate(id: String) = result {
        val original = programs.getValue(id)
        val copy = original.copy(id = "p${nextId++}", name = DuplicateProgramUseCase.copyName(original.name), isArchived = false)
        programs[copy.id!!] = copy
        copy
    }

    override suspend fun setArchived(id: String, archived: Boolean) = result {
        programs[id] = programs.getValue(id).copy(isArchived = archived)
    }

    override suspend fun assign(programId: String, athleteId: String, startDate: LocalDate) = result {
        assignments.replaceAll {
            if (it.athleteId == athleteId && it.status == AssignmentStatus.ACTIVE) it.copy(status = AssignmentStatus.ENDED) else it
        }
        val a = ProgramAssignment("a${nextId++}", programId, "coach", athleteId, startDate, AssignmentStatus.ACTIVE)
        assignments += a
        a.id
    }

    override suspend fun endAssignment(id: String) = result {
        assignments.replaceAll { if (it.id == id) it.copy(status = AssignmentStatus.ENDED) else it }
    }

    override suspend fun myActiveAssignments() = result { assignments.filter { it.status == AssignmentStatus.ACTIVE } }
    override suspend fun assignedProgramForMe() = result { assigned }

    companion object {
        fun exercise(slug: String, group: ExerciseGroup = ExerciseGroup.CHEST, regions: Map<String, Int> = mapOf("chest_mid" to 4)) = Exercise(
            id = "id-$slug",
            slug = slug,
            name = slug.replace('_', ' ').replaceFirstChar { it.uppercase() },
            group = group,
            rank = 1,
            flames = 3,
            focus = null,
            view = BodyView.FRONT,
            motion = Motion.NONE,
            equipment = Equipment.OTHER,
            tips = emptyList(),
            regions = regions,
        )
    }
}
