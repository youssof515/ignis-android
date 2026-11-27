package com.ignis.app.feature.athlete

import com.ignis.app.FakeCoachingRepository
import com.ignis.app.FakeProgramRepository
import com.ignis.app.FakeProgramRepository.Companion.exercise
import com.ignis.app.data.remote.RoleGuardedProgramRepository
import com.ignis.app.domain.model.AssignedProgram
import com.ignis.app.domain.model.AssignmentStatus
import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramAssignment
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.model.ProgramError
import com.ignis.app.domain.model.ProgramException
import com.ignis.app.domain.model.ProgramExercise
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.repository.ProgramRepository
import com.ignis.app.domain.usecase.GetAssignedProgramUseCase
import com.ignis.app.domain.usecase.GetMyCoachUseCase
import com.ignis.app.domain.usecase.ProgramToday
import com.ignis.app.feature.athlete.today.AthleteTodayProgramViewModel
import com.ignis.app.feature.athlete.today.ProgramCardState
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AthleteTodayProgramViewModelTest {

    /** Counts calls, so "never called" can be checked. */
    private class CountingPrograms(private val inner: FakeProgramRepository) : ProgramRepository by inner {
        var assignedCalls = 0
        override suspend fun assignedProgramForMe(): Result<AssignedProgram?> {
            assignedCalls++
            return inner.assignedProgramForMe()
        }
    }

    private val fake = FakeProgramRepository()
    private val programs = CountingPrograms(fake)
    private val coaching = FakeCoachingRepository()
    private val clock = Clock.fixed(Instant.parse("2026-11-23T10:00:00Z"), ZoneOffset.UTC) // a Monday

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm() = AthleteTodayProgramViewModel(GetMyCoachUseCase(coaching), GetAssignedProgramUseCase(programs), clock)
    private val coach = LinkedPerson("c1", "Alex Coach", "")

    @Test
    fun noCoach_isHidden_andProgramsAreNeverQueried() {
        coaching.coach = Result.success(null)
        val vm = vm()
        vm.onScreenShown()
        assertEquals(ProgramCardState.Hidden, vm.state.value)
        assertEquals(0, programs.assignedCalls)
    }

    @Test
    fun coachLookupFails_isHidden_andProgramsAreNeverQueried() {
        coaching.coach = Result.failure(IllegalStateException("boom"))
        val vm = vm()
        vm.onScreenShown()
        assertEquals(ProgramCardState.Hidden, vm.state.value)
        assertEquals(0, programs.assignedCalls)
    }

    @Test
    fun coach_noAssignment_isEmpty() {
        coaching.coach = Result.success(coach)
        val vm = vm()
        vm.onScreenShown()
        assertEquals(ProgramCardState.Empty, vm.state.value)
        assertEquals(1, programs.assignedCalls)
    }

    @Test
    fun coach_withAssignment_showsTheProgram_andToday() {
        coaching.coach = Result.success(coach)
        val program = Program(id = "p1", name = "PPL", days = listOf(ProgramDay(dayIndex = 1, title = "Push", exercises = listOf(ProgramExercise(exercise = exercise("barbell_bench_press"))))))
        fake.assigned = AssignedProgram(
            ProgramAssignment("a1", "p1", "c1", "me", LocalDate.of(2026, 11, 23), AssignmentStatus.ACTIVE),
            program,
            "Alex Coach",
        )
        val vm = vm()
        vm.onScreenShown()
        val state = vm.state.value as ProgramCardState.Program
        assertEquals("PPL", state.assigned.program.name)
        assertEquals("Push", (state.today as ProgramToday.Training).day.title)
    }

    @Test
    fun repositoryError_isHiddenWhileLoading_thenARetryLine_andRetryRecovers() {
        coaching.coach = Result.success(coach)
        fake.failWith = ProgramError.Network // what is left after the repository's own retries
        val vm = vm()
        assertEquals(ProgramCardState.Hidden, vm.state.value)
        vm.onScreenShown()
        assertEquals(ProgramCardState.RetryLine, vm.state.value)

        fake.failWith = null
        vm.onRetry()
        assertEquals(ProgramCardState.Empty, vm.state.value)
    }

    // ------------------------------------------------ role guard

    @Test
    fun athlete_save_isNotAllowed_withoutCallingTheServer() = runTest {
        val inner = FakeProgramRepository()
        val guarded = RoleGuardedProgramRepository(inner) { UserRole.ATHLETE }

        val result = guarded.save(Program(name = "Mine"))

        assertEquals(ProgramError.NotAllowed, (result.exceptionOrNull() as ProgramException).error)
        assertEquals(0, inner.saveCalls)
        assertTrue(inner.programs.isEmpty())
        assertTrue(guarded.assign("p", "a", LocalDate.of(2026, 11, 23)).isFailure)
        assertTrue(inner.assignments.isEmpty())
    }

    @Test
    fun coach_save_goesThrough() = runTest {
        val inner = FakeProgramRepository()
        val guarded = RoleGuardedProgramRepository(inner) { UserRole.COACH }
        assertTrue(guarded.save(Program(name = "Mine")).isSuccess)
        assertEquals(1, inner.saveCalls)
    }
}
