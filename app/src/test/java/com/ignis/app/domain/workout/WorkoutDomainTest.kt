package com.ignis.app.domain.workout

import com.ignis.app.FakeProgramRepository.Companion.exercise
import com.ignis.app.FakeWorkoutDraftStore
import com.ignis.app.FakeWorkoutRepository
import com.ignis.app.data.remote.RoleGuardedWorkoutRepository
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.domain.model.LastPerformance
import com.ignis.app.domain.model.LoggedSet
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.model.ProgramExercise
import com.ignis.app.domain.model.ProgramGoal
import com.ignis.app.domain.model.SuggestionRule
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.model.WorkoutError
import com.ignis.app.domain.model.WorkoutException
import com.ignis.app.domain.model.WorkoutSession
import com.ignis.app.domain.usecase.FinishResult
import com.ignis.app.domain.usecase.FinishWorkoutUseCase
import com.ignis.app.domain.usecase.SuggestNextWeightUseCase
import com.ignis.app.domain.usecase.WeeklyCompletedVolumeUseCase
import com.ignis.app.domain.usecase.WorkoutDraftEdits
import com.ignis.app.domain.volume.FireLevel
import com.ignis.app.domain.volume.MuscleRegion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutDomainTest {

    private val suggest = SuggestNextWeightUseCase()
    private val day = LocalDate.of(2026, 11, 30)

    private fun perf(weight: Double, vararg reps: Int, failedAt: Int? = null, daysAgo: Long = 3) =
        LastPerformance("e", day.minusDays(daysAgo), reps.mapIndexed { i, r -> LoggedSet("e", i + 1, weight, r, null, failed = i == failedAt) })

    // ------------------------------------------------ SuggestNextWeight: every rule + rounding

    @Test
    fun noHistory_noSuggestion() {
        assertNull(suggest(ExerciseGroup.CHEST, 8, 12, emptyList()))
    }

    @Test
    fun allSetsAtTop_upperBody_plus2_5() {
        val s = suggest(ExerciseGroup.CHEST, 8, 12, listOf(perf(60.0, 12, 12, 12)))!!
        assertEquals(62.5, s.weightKg, 1e-9)
        assertEquals(SuggestionRule.TOP_OF_RANGE, s.rule)
        assertEquals("All sets hit 12 → +2.5 kg", s.reason)
    }

    @Test
    fun allSetsAtTop_lowerBody_plus5() {
        assertEquals(105.0, suggest(ExerciseGroup.QUADS, 6, 8, listOf(perf(100.0, 8, 9, 8)))!!.weightKg, 1e-9)
        assertEquals(45.0, suggest(ExerciseGroup.HAMSTRINGS_GLUTES, 8, 10, listOf(perf(40.0, 10, 10)))!!.weightKg, 1e-9)
        assertEquals(85.0, suggest(ExerciseGroup.CALVES, 12, 15, listOf(perf(80.0, 15, 15)))!!.weightKg, 1e-9)
    }

    @Test
    fun anyFailedSet_sameWeight() {
        val s = suggest(ExerciseGroup.CHEST, 8, 12, listOf(perf(60.0, 12, 12, 6, failedAt = 2)))!!
        assertEquals(60.0, s.weightKg, 1e-9)
        assertEquals(SuggestionRule.FAILED_SET, s.rule)
    }

    @Test
    fun failedTwoSessionsInARow_minus10percent_rounded() {
        val last = listOf(perf(62.5, 10, 7, failedAt = 1, daysAgo = 2), perf(62.5, 12, 8, failedAt = 1, daysAgo = 5))
        val s = suggest(ExerciseGroup.CHEST, 8, 12, last)!!
        // 62.5 * 0.9 = 56.25 -> already a multiple of 1.25
        assertEquals(56.25, s.weightKg, 1e-9)
        assertEquals(SuggestionRule.FAILED_TWICE, s.rule)
    }

    @Test
    fun failedOnlyTheSessionBefore_isNotTwiceInARow() {
        val last = listOf(perf(60.0, 12, 12), perf(60.0, 8, 5, failedAt = 1, daysAgo = 6))
        assertEquals(SuggestionRule.TOP_OF_RANGE, suggest(ExerciseGroup.CHEST, 8, 12, last)!!.rule)
    }

    @Test
    fun withinRange_orBelowRange_sameWeight() {
        assertEquals(SuggestionRule.KEEP, suggest(ExerciseGroup.CHEST, 8, 12, listOf(perf(60.0, 12, 11, 10)))!!.rule)
        val below = suggest(ExerciseGroup.CHEST, 8, 12, listOf(perf(60.0, 7, 6)))!!
        assertEquals(SuggestionRule.KEEP, below.rule)
        assertEquals(60.0, below.weightKg, 1e-9)
    }

    @Test
    fun rounding_to1_25_andNeverBelowZero() {
        assertEquals(56.25, SuggestNextWeightUseCase.round(56.3), 1e-9)
        assertEquals(57.5, SuggestNextWeightUseCase.round(56.9), 1e-9)
        assertEquals(1.25, SuggestNextWeightUseCase.round(0.625), 1e-9) // half rounds up
        assertEquals(0.0, SuggestNextWeightUseCase.round(-3.0), 1e-9)
        // -10% of 2.5 kg = 2.25 -> 2.5 (nearest 1.25); of 1.25 = 1.125 -> 1.25; zero stays zero
        val tiny = suggest(ExerciseGroup.BICEPS, 8, 12, listOf(perf(0.0, 5, failedAt = 0), perf(0.0, 5, failedAt = 0)))!!
        assertEquals(0.0, tiny.weightKg, 1e-9)
    }

    @Test
    fun theHeaviestSet_isTheReference() {
        val mixed = LastPerformance("e", day, listOf(LoggedSet("e", 1, 50.0, 12, null, false), LoggedSet("e", 2, 55.0, 12, null, false)))
        assertEquals(57.5, suggest(ExerciseGroup.CHEST, 8, 12, listOf(mixed))!!.weightKg, 1e-9)
    }

    // ------------------------------------------------ draft edits

    private val bench = exercise("barbell_bench_press")
    private val squat = exercise("back_squat", ExerciseGroup.QUADS, mapOf("rectus_femoris" to 4, "vastus_lateralis" to 4, "glute_max" to 3))
    private val programDay = ProgramDay(id = "d1", dayIndex = 1, title = "Push", exercises = listOf(ProgramExercise(exercise = bench, sets = 3, repsMin = 8, repsMax = 12, restSeconds = 90)))

    private fun started() = WorkoutDraftEdits.start("u1", "Push", 1_000L, "a1", programDay, mapOf(bench.id to 60.0))

    @Test
    fun start_fromProgramDay_usesTargetsAndStartWeights() {
        val d = started()
        assertEquals("d1", d.programDayId)
        val e = d.exercises.single()
        assertEquals(3, e.sets.size)
        assertTrue(e.sets.all { it.weightKg == 60.0 && it.reps == 12 && !it.done })
        assertEquals("3 × 8–12 · 90 s", e.target)
    }

    @Test
    fun done_fillsTheNextSet_andStartsRest() {
        var d = started()
        d = WorkoutDraftEdits.editSet(d, 0, 0, weightKg = 62.5, reps = 10, rpe = 8.0)
        d = WorkoutDraftEdits.logSet(d, 0, 0, nowMs = 5_000L)
        d = WorkoutDraftEdits.startRest(d, 5_000L)
        val sets = d.exercises[0].sets
        assertTrue(sets[0].done)
        assertEquals(62.5, sets[1].weightKg!!, 1e-9)
        assertEquals(10, sets[1].reps)
        assertEquals(8.0, sets[1].rpe!!, 1e-9)
        assertEquals(5_000L + 90_000L, d.restEndsAtMs)
        assertEquals(95_000L + 15_000L, WorkoutDraftEdits.addRest(d, 15, nowMs = 6_000L).restEndsAtMs)
        assertNull(WorkoutDraftEdits.skipRest(d).restEndsAtMs)
    }

    @Test
    fun edit_remove_fail_andClamp() {
        var d = started()
        d = WorkoutDraftEdits.editSet(d, 0, 1, weightKg = 600.0, reps = 150, failed = true)
        assertEquals(500.0, d.exercises[0].sets[1].weightKg!!, 1e-9)
        assertEquals(100, d.exercises[0].sets[1].reps)
        assertTrue(d.exercises[0].sets[1].failed)
        d = WorkoutDraftEdits.removeSet(d, 0, 1)
        assertEquals(2, d.exercises[0].sets.size)
        d = WorkoutDraftEdits.removeSet(WorkoutDraftEdits.removeSet(d, 0, 0), 0, 0)
        assertEquals("the last set can't be removed", 1, d.exercises[0].sets.size)
        d = WorkoutDraftEdits.addExercise(d, squat, weight = 100.0)
        d = WorkoutDraftEdits.setSkipped(d, 1, true)
        assertTrue(d.exercises[1].skipped)
    }

    // ------------------------------------------------ rest countdown

    @Test
    fun rest_startsOnDone_fromRestSeconds() {
        val d = WorkoutDraftEdits.startRest(WorkoutDraftEdits.logSet(started(), 0, 0, nowMs = 10_000L), 10_000L)
        assertEquals(100_000L, d.restEndsAtMs) // 10 s + 90 s
        assertEquals(90_000L, WorkoutDraftEdits.restLeftMs(d, 10_000L))
        assertEquals("1:24", WorkoutDraftEdits.formatRest(WorkoutDraftEdits.restLeftMs(d, 16_000L)!!))
        assertEquals("0:01", WorkoutDraftEdits.formatRest(1L)) // never 0:00 while resting
    }

    @Test
    fun rest_plus15_andSkip() {
        val d = WorkoutDraftEdits.startRest(WorkoutDraftEdits.logSet(started(), 0, 0, nowMs = 10_000L), 10_000L)
        assertEquals(115_000L, WorkoutDraftEdits.addRest(d, 15, nowMs = 20_000L).restEndsAtMs)
        val skipped = WorkoutDraftEdits.skipRest(d)
        assertNull(skipped.restEndsAtMs)
        assertNull(WorkoutDraftEdits.restLeftMs(skipped, 20_000L))
    }

    @Test
    fun rest_endTime_survivesDraftSaveAndRestore() = runTest {
        val store = FakeWorkoutDraftStore()
        val d = WorkoutDraftEdits.startRest(WorkoutDraftEdits.logSet(started(), 0, 0, nowMs = 10_000L), 10_000L)
        store.save(d)
        val json = Json { encodeDefaults = true }
        val restored = json.decodeFromString(WorkoutDraft.serializer(), json.encodeToString(WorkoutDraft.serializer(), store.load("u1")!!))
        assertEquals(100_000L, restored.restEndsAtMs)
        // after an app kill, the time left is computed from the stored end time, not restarted
        assertEquals(30_000L, WorkoutDraftEdits.restLeftMs(restored, 70_000L))
    }

    @Test
    fun rest_finished_isHidden_butA_newerEndIsKept() {
        val d = WorkoutDraftEdits.startRest(WorkoutDraftEdits.logSet(started(), 0, 0, nowMs = 10_000L), 10_000L)
        assertNull("over -> hidden", WorkoutDraftEdits.restLeftMs(d, 100_000L))
        assertNull(WorkoutDraftEdits.restFinished(d, 100_000L).restEndsAtMs)
        val extended = WorkoutDraftEdits.addRest(d, 15, nowMs = 90_000L)
        assertEquals("the old countdown ending doesn't clear the +15 s one", extended, WorkoutDraftEdits.restFinished(extended, 100_000L))
    }

    @Test
    fun rest_minus15_neverBelowZero() {
        val d = WorkoutDraftEdits.startRest(WorkoutDraftEdits.logSet(started(), 0, 0, nowMs = 10_000L), 10_000L) // ends at 100 s
        assertEquals(85_000L, WorkoutDraftEdits.addRest(d, -15, nowMs = 20_000L).restEndsAtMs)
        val clamped = WorkoutDraftEdits.addRest(d, -15, nowMs = 95_000L)
        assertEquals("time left stops at 0", 95_000L, clamped.restEndsAtMs)
        assertNull(WorkoutDraftEdits.restLeftMs(clamped, 95_000L))
    }

    @Test
    fun rest_remembersTheSet_andMinimizeReopen() {
        val d = WorkoutDraftEdits.startRest(WorkoutDraftEdits.logSet(started(), 0, 1, nowMs = 10_000L), 10_000L)
        assertEquals(0, d.restAfterExercise)
        assertEquals(1, d.restAfterSet)
        val min = WorkoutDraftEdits.minimizeRest(d)
        assertTrue(min.restMinimized)
        assertEquals("minimizing keeps the countdown", d.restEndsAtMs, min.restEndsAtMs)
        assertTrue(!WorkoutDraftEdits.reopenRest(min).restMinimized)
        assertTrue("a new Done opens the full screen again", !WorkoutDraftEdits.logSet(min, 0, 2, 50_000L).restMinimized)
        assertTrue(!WorkoutDraftEdits.minimizeRest(started()).restMinimized) // no rest: nothing to minimize
        assertNull(WorkoutDraftEdits.skipRest(min).restAfterSet)
    }

    @Test
    fun rest_minimizedState_survivesRestore() {
        val d = WorkoutDraftEdits.minimizeRest(WorkoutDraftEdits.startRest(WorkoutDraftEdits.logSet(started(), 0, 0, nowMs = 10_000L), 10_000L))
        val json = Json { encodeDefaults = true }
        val back = json.decodeFromString(WorkoutDraft.serializer(), json.encodeToString(WorkoutDraft.serializer(), d))
        assertTrue(back.restMinimized)
        assertEquals(0, back.restAfterSet)
        assertEquals(100_000L, back.restEndsAtMs)
    }

    @Test
    fun nextSet_isTheNextNotDoneSet_thenTheNextExercise_skippingSkipped() {
        var d = WorkoutDraftEdits.addExercise(started(), squat, 100.0)
        d = WorkoutDraftEdits.addExercise(d, bench, 60.0)
        d = WorkoutDraftEdits.logSet(d, 0, 0, 1L)
        assertEquals(0 to 1, WorkoutDraftEdits.nextSet(d, 0, 0))
        d = WorkoutDraftEdits.logSet(WorkoutDraftEdits.logSet(d, 0, 1, 2L), 0, 2, 3L)
        assertEquals(1 to 0, WorkoutDraftEdits.nextSet(d, 0, 2))
        d = WorkoutDraftEdits.setSkipped(d, 1, true)
        assertEquals("skipped exercises are passed over", 2 to 0, WorkoutDraftEdits.nextSet(d, 0, 2))
    }

    @Test
    fun announcement_every15s_thenAt10_and0() {
        assertEquals("Rest, 1 minute 30 seconds left", com.ignis.app.feature.athlete.workout.announcement(84_000L))
        assertEquals("Rest, 1 minute 30 seconds left", com.ignis.app.feature.athlete.workout.announcement(90_000L))
        assertEquals("Rest, 1 minute 15 seconds left", com.ignis.app.feature.athlete.workout.announcement(74_000L))
        assertEquals("Rest, 15 seconds left", com.ignis.app.feature.athlete.workout.announcement(14_000L))
        assertEquals("Rest, 10 seconds left", com.ignis.app.feature.athlete.workout.announcement(9_000L))
        assertEquals("Rest over", com.ignis.app.feature.athlete.workout.announcement(0L))
    }

    // ------------------------------------------------ empty weight

    private fun noHistory() = WorkoutDraftEdits.start("u1", "Push", 1_000L, "a1", programDay, startWeights = emptyMap())

    @Test
    fun noHistory_startsBlank_andDoneIsRefused() {
        val d = noHistory()
        assertTrue(d.exercises[0].sets.all { it.weightKg == null })
        assertTrue(!WorkoutDraftEdits.canLog(d, 0, 0))
        val after = WorkoutDraftEdits.logSet(d, 0, 0, nowMs = 5_000L)
        assertEquals("a blank set is not logged", d, after)
        assertNull(after.restEndsAtMs)
    }

    @Test
    fun bodyweight_isAnExplicitZero_andCanBeLogged() {
        val d = WorkoutDraftEdits.bodyweight(noHistory(), 0, 0)
        assertEquals(0.0, d.exercises[0].sets[0].weightKg!!, 1e-9)
        assertTrue(WorkoutDraftEdits.canLog(d, 0, 0))
        assertTrue(WorkoutDraftEdits.logSet(d, 0, 0, nowMs = 5_000L).exercises[0].sets[0].done)
    }

    @Test
    fun stepping_fromBlank_plusGivesTheStep_minusStaysBlank() {
        assertEquals(2.5, WorkoutDraftEdits.stepWeight(noHistory(), 0, 0, 2.5).exercises[0].sets[0].weightKg!!, 1e-9)
        assertNull(WorkoutDraftEdits.stepWeight(noHistory(), 0, 0, -2.5).exercises[0].sets[0].weightKg)
    }

    @Test
    fun done_copiesTheWeightToTheNextSet_evenWhenItWasBlank() {
        var d = WorkoutDraftEdits.editSet(noHistory(), 0, 0, weightKg = 22.5, reps = 9)
        d = WorkoutDraftEdits.logSet(d, 0, 0, nowMs = 5_000L)
        assertEquals(22.5, d.exercises[0].sets[1].weightKg!!, 1e-9)
        assertEquals(9, d.exercises[0].sets[1].reps)
        assertNull("only the next set is filled", d.exercises[0].sets[2].weightKg)
    }

    @Test
    fun withHistory_startsAtTheGivenWeight() {
        assertTrue(started().exercises[0].sets.all { it.weightKg == 60.0 })
    }

    @Test
    fun draft_survivesJsonRoundTrip() {
        var d = WorkoutDraftEdits.logSet(started(), 0, 0, nowMs = 2_000L)
        d = WorkoutDraftEdits.addExercise(d, squat, 100.0)
        val json = Json { encodeDefaults = true }
        val back = json.decodeFromString(WorkoutDraft.serializer(), json.encodeToString(WorkoutDraft.serializer(), d))
        assertEquals(d, back)
    }

    // ------------------------------------------------ finish: offline-safe and idempotent

    private fun logged(): WorkoutDraft = WorkoutDraftEdits.logSet(started(), 0, 0, nowMs = 2_000L)

    @Test
    fun finish_needsAtLeastOneDoneSet() = runTest {
        val finish = FinishWorkoutUseCase(FakeWorkoutRepository(), FakeWorkoutDraftStore())
        assertTrue(finish(started(), 10_000L).isFailure)
    }

    @Test
    fun finish_online_uploads_andClearsTheDraft() = runTest {
        val repo = FakeWorkoutRepository()
        val store = FakeWorkoutDraftStore()
        val result = FinishWorkoutUseCase(repo, store)(logged(), 60_000L).getOrThrow()
        assertTrue(result is FinishResult.Uploaded)
        assertNull(store.drafts["u1"])
        assertEquals(1, repo.sessions.size)
        assertEquals(1, repo.sessions.values.single().sets.size)
    }

    @Test
    fun finish_offline_keepsPending_thenRetryUploadsOnce() = runTest {
        val repo = FakeWorkoutRepository().apply { failWith = WorkoutError.Network }
        val store = FakeWorkoutDraftStore()
        val finish = FinishWorkoutUseCase(repo, store)

        assertEquals(FinishResult.Pending, finish(logged(), 60_000L).getOrThrow())
        assertTrue(store.drafts["u1"]!!.isPendingUpload)

        repo.failWith = null
        assertTrue(finish.retryPending("u1") is FinishResult.Uploaded)
        assertNull(finish.retryPending("u1")) // nothing left to upload
        assertEquals(1, repo.sessions.size)
    }

    @Test
    fun finish_offline_schedulesOneBackgroundUploadForTheClientId() = runTest {
        val repo = FakeWorkoutRepository().apply { failWith = WorkoutError.Network }
        val scheduled = mutableListOf<Pair<String, String>>()
        val finish = FinishWorkoutUseCase(repo, FakeWorkoutDraftStore()) { u, c -> scheduled += u to c }
        val d = logged()
        assertEquals(FinishResult.Pending, finish(d, 60_000L).getOrThrow())
        assertEquals(listOf("u1" to d.clientId), scheduled)
    }

    @Test
    fun finish_refusedByServer_isRejected_notScheduled_notRetriedAtStart_andCanBeReopened() = runTest {
        val repo = FakeWorkoutRepository().apply { failWith = WorkoutError.Unknown("bad") }
        val store = FakeWorkoutDraftStore()
        val scheduled = mutableListOf<Pair<String, String>>()
        val finish = FinishWorkoutUseCase(repo, store) { u, c -> scheduled += u to c }
        assertEquals(FinishResult.Rejected, finish(logged(), 60_000L).getOrThrow())
        assertTrue(scheduled.isEmpty())
        assertTrue(store.drafts["u1"]!!.uploadRejected)
        repo.failWith = null
        assertNull(finish.retryPending("u1"))
        assertEquals(1, repo.finishCalls)
        val reopened = finish.reopenRejected("u1")!!
        assertNull(reopened.finishedAtMs)
        assertTrue(!reopened.uploadRejected)
        assertEquals(reopened, store.drafts["u1"])
    }

    @Test
    fun sameClientIdTwice_isOneSession() = runTest {
        val repo = FakeWorkoutRepository()
        val draft = logged().copy(finishedAtMs = 60_000L)
        val a = repo.finishWorkout(draft).getOrThrow()
        val b = repo.finishWorkout(draft).getOrThrow()
        assertEquals(a, b)
        assertEquals(1, repo.sessions.size)
        assertEquals(2, repo.finishCalls)
    }

    @Test
    fun finish_capsTheDurationAt6Hours() = runTest {
        val store = FakeWorkoutDraftStore()
        val repo = FakeWorkoutRepository().apply { failWith = WorkoutError.Network }
        FinishWorkoutUseCase(repo, store)(logged(), nowMs = 1_000L + 10 * 3_600_000L)
        assertEquals(1_000L + FinishWorkoutUseCase.SIX_HOURS_MS, store.drafts["u1"]!!.finishedAtMs)
    }

    // ------------------------------------------------ role guard

    @Test
    fun coach_cantFinishOrDelete_andNoServerCall() = runTest {
        val inner = FakeWorkoutRepository()
        val guarded = RoleGuardedWorkoutRepository(inner) { UserRole.COACH }
        val r = guarded.finishWorkout(logged().copy(finishedAtMs = 60_000L))
        assertEquals(WorkoutError.NotAllowed, (r.exceptionOrNull() as WorkoutException).error)
        assertEquals(0, inner.finishCalls)
        assertTrue(guarded.deleteWorkout("s1").isFailure)
        // reads pass through
        assertTrue(guarded.mySessions(Instant.EPOCH, Instant.EPOCH).isSuccess)
    }

    // ------------------------------------------------ weekly completed volume

    @Test
    fun weeklyCompletedVolume_countsThisWeekOnly() {
        val monday = LocalDate.of(2026, 11, 30)
        fun session(id: String, date: LocalDate, sets: Int) = WorkoutSession(
            id, "u1", "Legs",
            date.atTime(18, 0).toInstant(ZoneOffset.UTC), date.atTime(19, 0).toInstant(ZoneOffset.UTC), null,
            List(sets) { LoggedSet(squat.id, it + 1, 100.0, 8, null, failed = it == 0) },
        )
        val sessions = listOf(session("a", monday, 6), session("b", monday.plusDays(2), 6), session("old", monday.minusDays(3), 30))
        val r = WeeklyCompletedVolumeUseCase()(sessions, listOf(squat, bench), monday, ProgramGoal.HYPERTROPHY, ZoneOffset.UTC)
        // 12 squat sets this week (the failed ones count too); last week's 30 are ignored
        val quads = r.regionVolume.getValue(MuscleRegion.RECTUS_FEMORIS) + r.regionVolume.getValue(MuscleRegion.VASTUS_LATERALIS) +
            r.regionVolume.getValue(MuscleRegion.VASTUS_MEDIALIS)
        assertEquals(12.0, quads, 1e-9)
        assertEquals(FireLevel.ON_FIRE, r.regionLevels.getValue(MuscleRegion.RECTUS_FEMORIS)) // 6 vs 12/3 = 4
        assertEquals(FireLevel.ASH, r.regionLevels.getValue(MuscleRegion.CHEST_MID))
    }
}
