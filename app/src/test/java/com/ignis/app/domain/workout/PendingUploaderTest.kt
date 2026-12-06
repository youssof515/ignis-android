package com.ignis.app.domain.workout

import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeWorkoutDraftStore
import com.ignis.app.FakeWorkoutRepository
import com.ignis.app.data.remote.RoleGuardedWorkoutRepository
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.model.WorkoutError
import com.ignis.app.domain.repository.SessionCheck
import com.ignis.app.domain.usecase.FinishWorkoutUseCase
import com.ignis.app.domain.usecase.PendingUploader
import com.ignis.app.domain.usecase.UploadOutcome
import com.ignis.app.domain.usecase.WorkoutDraftEdits
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The whole background upload (session -> role -> finish_workout -> outcome) with fakes only: no Android, no WorkManager. */
@OptIn(ExperimentalCoroutinesApi::class)
class PendingUploaderTest {
    private val repo = FakeWorkoutRepository()
    private val store = FakeWorkoutDraftStore()
    private val auth = FakeAuthRepository()
    private var role: UserRole? = UserRole.ATHLETE

    private val uploader = PendingUploader(auth, FinishWorkoutUseCase(RoleGuardedWorkoutRepository(repo) { role }, store))

    private fun pendingDraft(): WorkoutDraft =
        WorkoutDraftEdits.start("u1", "Workout", 1_000L).copy(finishedAtMs = 5_000L).also { store.drafts["u1"] = it }

    @Test
    fun success_uploadsOnce_andClearsTheDraft() = runTest {
        pendingDraft()
        assertEquals(UploadOutcome.Uploaded, uploader("u1"))
        assertNull(store.drafts["u1"])
        assertEquals(1, repo.sessions.size)
    }

    @Test
    fun duplicateRun_isStillOneSession() = runTest {
        pendingDraft()
        assertEquals(UploadOutcome.Uploaded, uploader("u1"))
        assertEquals(UploadOutcome.Uploaded, uploader("u1")) // nothing left to do
        assertEquals(1, repo.sessions.size)
        assertEquals(1, repo.finishCalls)
    }

    @Test
    fun networkError_retriesLater_andKeepsTheDraft() = runTest {
        pendingDraft()
        repo.failWith = WorkoutError.Network
        assertEquals(UploadOutcome.RetryLater, uploader("u1"))
        assertNotNull(store.drafts["u1"])
        assertFalse(store.drafts["u1"]!!.uploadRejected)
    }

    @Test
    fun serverError5xx_retriesLater() = runTest {
        pendingDraft()
        repo.failWith = WorkoutError.Server
        assertEquals(UploadOutcome.RetryLater, uploader("u1"))
        assertFalse(store.drafts["u1"]!!.uploadRejected)
    }

    @Test
    fun validationError4xx_isRejected_flagged_andNeverCalledAgain() = runTest {
        pendingDraft()
        repo.failWith = WorkoutError.Unknown("duration over 6 hours")
        assertEquals(UploadOutcome.Rejected, uploader("u1"))
        assertTrue(store.drafts["u1"]!!.uploadRejected)
        val calls = repo.finishCalls
        repo.failWith = null
        assertEquals(UploadOutcome.Rejected, uploader("u1"))
        assertEquals(calls, repo.finishCalls)
        assertNotNull(store.drafts["u1"])
    }

    @Test
    fun signedOut_retriesLater_keepsTheDraft_noServerCall() = runTest {
        pendingDraft()
        auth.sessionCheck = SessionCheck.SIGNED_OUT
        assertEquals(UploadOutcome.RetryLater, uploader("u1"))
        assertNotNull(store.drafts["u1"])
        assertFalse(store.drafts["u1"]!!.uploadRejected)
        assertEquals(0, repo.finishCalls)
    }

    @Test
    fun refreshFailed_retriesLater_thenUploadsWhenTheSessionIsBack() = runTest {
        pendingDraft()
        auth.sessionCheck = SessionCheck.UNAVAILABLE
        assertEquals(UploadOutcome.RetryLater, uploader("u1"))
        assertEquals(0, repo.finishCalls)
        auth.sessionCheck = SessionCheck.READY
        assertEquals(UploadOutcome.Uploaded, uploader("u1"))
        assertNull(store.drafts["u1"])
        assertEquals(1, repo.sessions.size)
    }

    @Test
    fun sessionStillLoading_waitsForIt_thenUploads() = runTest {
        pendingDraft()
        val gate = CompletableDeferred<SessionCheck>()
        auth.sessionGate = gate
        val result = async { uploader("u1") }
        advanceUntilIdle()
        assertEquals(0, repo.finishCalls) // nothing is uploaded before the session is loaded
        assertFalse(result.isCompleted)
        gate.complete(SessionCheck.READY)
        assertEquals(UploadOutcome.Uploaded, result.await())
        assertEquals(1, repo.sessions.size)
        assertNull(store.drafts["u1"])
    }

    @Test
    fun unknownRole_retriesLater_notARefusal() = runTest {
        pendingDraft()
        role = null
        assertEquals(UploadOutcome.RetryLater, uploader("u1"))
        assertFalse(store.drafts["u1"]!!.uploadRejected)
        assertEquals(0, repo.finishCalls)
    }

    @Test
    fun coach_isRejected() = runTest {
        pendingDraft()
        role = UserRole.COACH
        assertEquals(UploadOutcome.Rejected, uploader("u1"))
        assertTrue(store.drafts["u1"]!!.uploadRejected)
        assertEquals(0, repo.finishCalls)
    }
}
