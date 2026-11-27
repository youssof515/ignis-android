package com.ignis.app.data.remote

import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramError
import com.ignis.app.domain.model.ProgramException
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.repository.AuthRepository
import com.ignis.app.domain.repository.ProgramRepository
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The app-side half of "only coaches build programs" (the server half is RLS + public.is_coach()).
 * Coach-only actions return Not allowed WITHOUT calling the server when the signed-in role is not COACH.
 * Reads pass through: RLS already limits them to what the user may see.
 */
class RoleGuardedProgramRepository(
    private val inner: ProgramRepository,
    private val currentRole: suspend () -> UserRole?,
) : ProgramRepository {

    @Inject
    constructor(inner: SupabaseProgramRepository, auth: AuthRepository) : this(inner as ProgramRepository, {
        withTimeoutOrNull(5_000) { auth.authState.first { it !is AuthState.Loading } }
            .let { (it as? AuthState.SignedIn)?.profile?.role }
    })

    private suspend fun <T> coachOnly(block: suspend () -> Result<T>): Result<T> =
        if (currentRole() == UserRole.COACH) block() else Result.failure(ProgramException(ProgramError.NotAllowed))

    override suspend fun myPrograms() = coachOnly { inner.myPrograms() }
    override suspend fun program(id: String) = inner.program(id)
    override suspend fun save(program: Program) = coachOnly { inner.save(program) }
    override suspend fun duplicate(id: String) = coachOnly { inner.duplicate(id) }
    override suspend fun setArchived(id: String, archived: Boolean) = coachOnly { inner.setArchived(id, archived) }
    override suspend fun assign(programId: String, athleteId: String, startDate: LocalDate) = coachOnly { inner.assign(programId, athleteId, startDate) }
    override suspend fun endAssignment(id: String) = coachOnly { inner.endAssignment(id) }
    override suspend fun myActiveAssignments() = coachOnly { inner.myActiveAssignments() }
    override suspend fun assignedProgramForMe() = inner.assignedProgramForMe()
}
