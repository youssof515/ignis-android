package com.ignis.app.data.remote

import com.ignis.app.FakeWorkoutRepository
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.model.WorkoutError
import com.ignis.app.domain.model.WorkoutException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoleGuardedWorkoutRepositoryTest {
    private val inner = FakeWorkoutRepository()
    private val draft = WorkoutDraft("c", "u1", "t", 0L, finishedAtMs = 1L)

    @Test
    fun athlete_isPassedThrough() = runTest {
        assertTrue(RoleGuardedWorkoutRepository(inner) { UserRole.ATHLETE }.finishWorkout(draft).isSuccess)
    }

    @Test
    fun coach_isNotAllowed_withoutACall() = runTest {
        val r = RoleGuardedWorkoutRepository(inner) { UserRole.COACH }.finishWorkout(draft)
        assertEquals(WorkoutError.NotAllowed, (r.exceptionOrNull() as WorkoutException).error)
        assertEquals(0, inner.finishCalls)
    }

    @Test
    fun unknownRole_isAnOfflineStyleFailure_notARefusal() = runTest {
        val r = RoleGuardedWorkoutRepository(inner) { null }.finishWorkout(draft)
        assertEquals(WorkoutError.Network, (r.exceptionOrNull() as WorkoutException).error)
    }
}
