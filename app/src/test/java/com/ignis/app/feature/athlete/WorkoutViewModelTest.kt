package com.ignis.app.feature.athlete

import androidx.lifecycle.SavedStateHandle
import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeProgramRepository
import com.ignis.app.FakeProgramRepository.Companion.exercise
import com.ignis.app.FakeWorkoutDraftStore
import com.ignis.app.FakeWorkoutRepository
import com.ignis.app.data.exercise.CachedExercises
import com.ignis.app.data.exercise.ExerciseCache
import com.ignis.app.data.exercise.ExerciseDto
import com.ignis.app.data.exercise.ExerciseMediaRepository
import com.ignis.app.data.exercise.ExerciseRemoteSource
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.AssignedProgram
import com.ignis.app.domain.model.AssignmentStatus
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.LastPerformance
import com.ignis.app.domain.model.LoggedSet
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramAssignment
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.model.ProgramExercise
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.model.WorkoutError
import com.ignis.app.domain.usecase.FinishWorkoutUseCase
import com.ignis.app.domain.usecase.GetAssignedProgramUseCase
import com.ignis.app.domain.usecase.GetLastPerformanceUseCase
import com.ignis.app.domain.usecase.GetMySessionsUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.StartWorkoutUseCase
import com.ignis.app.domain.usecase.SuggestNextWeightUseCase
import com.ignis.app.domain.usecase.WorkoutDraftEdits
import com.ignis.app.feature.athlete.workout.WorkoutPhase
import com.ignis.app.feature.athlete.workout.WorkoutViewModel
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutViewModelTest {

    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
        override fun instant() = now
    }

    private val clock = MutableClock(Instant.parse("2026-11-30T18:05:00Z")) // a Monday
    private val auth = FakeAuthRepository()
    private val programs = FakeProgramRepository()
    private val workouts = FakeWorkoutRepository()
    private val drafts = FakeWorkoutDraftStore()
    private val progress = com.ignis.app.FakeProgressRepository()
    private val recordsCache = com.ignis.app.FakeRecordsCache()

    private val bench = exercise("barbell_bench_press")
    private val day = ProgramDay(id = "d1", dayIndex = 1, title = "Push", exercises = listOf(ProgramExercise(exercise = bench, sets = 3, repsMin = 8, repsMax = 12, restSeconds = 90)))

    private val noRemote = object : ExerciseRemoteSource {
        override suspend fun fetchAll(): List<ExerciseDto> = emptyList()
    }
    private val noCache = object : ExerciseCache {
        override suspend fun read(): CachedExercises? = null
        override suspend fun write(json: String, savedAtMillis: Long) = Unit
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        auth.state.value = AuthState.SignedIn(UserProfile("u1", UserRole.ATHLETE, "Sam", Gender.FEMALE))
        programs.assigned = AssignedProgram(
            ProgramAssignment("a1", "p1", "c1", "u1", LocalDate.of(2026, 11, 30), AssignmentStatus.ACTIVE),
            Program(id = "p1", name = "PPL", days = listOf(day)),
            "Coach",
        )
        workouts.last = mapOf(bench.id to listOf(LastPerformance(bench.id, LocalDate.of(2026, 11, 27), List(3) { LoggedSet(bench.id, it + 1, 60.0, 12, null, false) })))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm(dayIndex: Int = -1) = WorkoutViewModel(
        SavedStateHandle(mapOf("dayIndex" to dayIndex)),
        ObserveAuthStateUseCase(auth),
        GetAssignedProgramUseCase(programs),
        GetLastPerformanceUseCase(workouts),
        GetMySessionsUseCase(workouts),
        SuggestNextWeightUseCase(),
        StartWorkoutUseCase(),
        FinishWorkoutUseCase(workouts, drafts),
        drafts,
        ExerciseRepository(noRemote, noCache, clock),
        ExerciseMediaRepository { emptyMap() },
        com.ignis.app.domain.usecase.RecordsTracker(recordsCache, progress),
        clock,
    )

    private fun started(): WorkoutViewModel = vm().also { it.onStartDay(1) }

    @Test
    fun start_todaysDay_usesTheSuggestedWeight_andSavesTheDraft() {
        val vm = vm()
        assertEquals(WorkoutPhase.START, vm.uiState.value.phase)
        assertEquals("Push", vm.uiState.value.start.todayDay?.title)
        vm.onStartDay(1)
        val s = vm.uiState.value
        assertEquals(WorkoutPhase.ACTIVE, s.phase)
        // last time 60 kg x 12, 12, 12 (top of 8-12) -> +2.5
        assertTrue(s.draft!!.exercises.single().sets.all { it.weightKg == 62.5 })
        assertEquals("All sets hit 12 → +2.5 kg", s.suggestions[bench.id]?.reason)
        assertNotNull(drafts.drafts["u1"])
    }

    @Test
    fun noHistory_startsBlank_doneShowsAMessage_bodyweightUnblocks() {
        workouts.last = emptyMap()
        val vm = started()
        assertTrue(vm.uiState.value.draft!!.exercises[0].sets.all { it.weightKg == null })
        vm.onDone(0, 0)
        assertEquals(WorkoutViewModel.BLANK_WEIGHT_MESSAGE, vm.uiState.value.message)
        assertTrue(!vm.uiState.value.draft!!.exercises[0].sets[0].done)

        vm.onBodyweight(0, 0)
        vm.onDone(0, 0)
        assertTrue(vm.uiState.value.draft!!.exercises[0].sets[0].done)
        assertEquals(0.0, vm.uiState.value.draft!!.exercises[0].sets[1].weightKg!!, 1e-9) // copied to the next set
    }

    @Test
    fun restAtZero_closes_andScrollsToTheNextSet() {
        val vm = started()
        vm.onDone(0, 2) // the last set of the only exercise: next is none
        vm.onDone(0, 0)
        vm.onStartRest()
        val end = vm.uiState.value.draft!!.restEndsAtMs!!
        vm.onRestFinished(end - 1) // an older countdown ending does nothing
        assertNotNull(vm.uiState.value.draft!!.restEndsAtMs)
        vm.onRestFinished(end)
        assertNull(vm.uiState.value.draft!!.restEndsAtMs)
        assertEquals("next set (set 2) is in exercise 0", 0, vm.uiState.value.scrollToExercise)
        vm.onScrolled()
        assertNull(vm.uiState.value.scrollToExercise)
    }

    @Test
    fun rest_minimize_reopen_plusMinus_skip() {
        val vm = started()
        vm.onDone(0, 0)
        vm.onStartRest()
        val end = vm.uiState.value.draft!!.restEndsAtMs!!
        vm.onMinimizeRest()
        assertTrue(vm.uiState.value.draft!!.restMinimized)
        vm.onReopenRest()
        assertTrue(!vm.uiState.value.draft!!.restMinimized)
        vm.onAddRest()
        assertEquals(end + 15_000L, vm.uiState.value.draft!!.restEndsAtMs)
        vm.onRemoveRest()
        assertEquals(end, vm.uiState.value.draft!!.restEndsAtMs)
        vm.onSkipRest()
        assertNull(vm.uiState.value.draft!!.restEndsAtMs)
        assertEquals("every change is saved", vm.uiState.value.draft, drafts.drafts["u1"])
    }

    @Test
    fun todaysStartButton_startsAtOnce() {
        assertEquals(WorkoutPhase.ACTIVE, vm(dayIndex = 1).uiState.value.phase)
    }

    @Test
    fun log_edit_remove_fail_areSavedAfterEveryChange() {
        val vm = started()
        vm.onWeightStep(0, 0, 2.5)
        vm.onRepsStep(0, 0, -2)
        vm.onDone(0, 0)
        var sets = vm.uiState.value.draft!!.exercises[0].sets
        assertTrue(sets[0].done)
        assertEquals(65.0, sets[1].weightKg!!, 1e-9)
        assertEquals(10, sets[1].reps)
        assertNull("no rest screen opens by itself", vm.uiState.value.draft!!.restEndsAtMs)

        vm.onFailedToggle(0, 1, true)
        vm.onRemoveSet(0, 2)
        sets = vm.uiState.value.draft!!.exercises[0].sets
        assertTrue(sets[1].failed)
        assertEquals(2, sets.size)
        assertEquals(vm.uiState.value.draft, drafts.drafts["u1"]) // the stored draft is the latest
    }

    @Test
    fun finish_withoutDoneSets_isRefusedWithAMessage() {
        val vm = started()
        vm.onFinishRequest()
        assertNull(vm.uiState.value.finishSummary)
        assertNotNull(vm.uiState.value.message)
    }

    @Test
    fun finish_online_savesOneSession_andClearsTheDraft() {
        val vm = started()
        vm.onDone(0, 0)
        clock.now = clock.now.plusSeconds(40 * 60)
        vm.onFinishRequest()
        assertEquals(40, vm.uiState.value.finishSummary!!.durationMinutes)
        vm.onFinishConfirmed()
        assertTrue(vm.uiState.value.finishedNav)
        assertNull(drafts.drafts["u1"])
        assertEquals(1, workouts.sessions.size)
        assertNull(vm.uiState.value.message)
    }

    @Test
    fun finish_offline_isPending_thenUploadedOnceOnTheNextStart() {
        val vm = started()
        vm.onDone(0, 0)
        workouts.failWith = WorkoutError.Network
        vm.onFinishRequest()
        vm.onFinishConfirmed()
        assertTrue(vm.uiState.value.finishedNav)
        assertEquals(WorkoutViewModel.PENDING_MESSAGE, vm.uiState.value.message)
        assertTrue(drafts.drafts["u1"]!!.isPendingUpload)
        assertEquals(0, workouts.sessions.size)

        workouts.failWith = null
        vm() // next app start: the pending workout uploads
        assertNull(drafts.drafts["u1"])
        assertEquals(1, workouts.sessions.size)
        vm()
        assertEquals("never twice", 1, workouts.sessions.size)
    }

    private fun prFor(id: String, weight: Double, e1rm: Double) =
        com.ignis.app.domain.progress.ExercisePr(id, weight, 5, clock.instant(), e1rm, clock.instant(), 300.0, null, 3, clock.instant())

    @Test
    fun finish_beatingTheCachedRecords_putsNewPrCardsOnCelebrate_andRefreshesTheCacheAfterTheUpload() {
        progress.prs = Result.success(listOf(prFor(bench.id, 50.0, 60.0)))
        val vm = started() // loading cached the records above
        vm.onDone(0, 0) // 62.5 kg (suggested) beats 50 kg
        progress.prs = Result.success(listOf(prFor(bench.id, 62.5, 80.0)))
        vm.onFinishRequest()
        vm.onFinishConfirmed()
        val cards = com.ignis.app.domain.training.JustFinishedWorkout.take("u1")!!.first.newRecords
        assertEquals(com.ignis.app.domain.progress.NewRecord.Kind.HEAVIEST, cards.first().kind)
        assertEquals(62.5, cards.first().valueKg, 1e-9)
        assertEquals(62.5, recordsCache.stored["u1"]!![bench.id]!!.bestWeightKg!!, 1e-9) // refreshed from the server after the upload
    }

    @Test
    fun finish_offline_stillComparesWithTheCache_andFoldsTheWorkoutIntoIt() {
        progress.prs = Result.success(listOf(prFor(bench.id, 50.0, 60.0)))
        val vm = started()
        vm.onDone(0, 0)
        workouts.failWith = WorkoutError.Network
        progress.prs = Result.failure(java.net.UnknownHostException("offline"))
        vm.onFinishRequest()
        vm.onFinishConfirmed()
        assertTrue(com.ignis.app.domain.training.JustFinishedWorkout.take("u1")!!.first.newRecords.isNotEmpty())
        assertEquals(62.5, recordsCache.stored["u1"]!![bench.id]!!.bestWeightKg!!, 1e-9) // folded in locally
    }

    @Test
    fun finish_withoutCachedRecords_showsNoCards_silently() {
        progress.prs = Result.failure(java.net.UnknownHostException("offline")) // nothing was ever cached
        val vm = started()
        vm.onDone(0, 0)
        vm.onFinishRequest()
        vm.onFinishConfirmed()
        assertTrue(com.ignis.app.domain.training.JustFinishedWorkout.take("u1")!!.first.newRecords.isEmpty())
        assertTrue(vm.uiState.value.finishedNav)
    }

    @Test
    fun reopen_withADraft_asksToResume_andDiscardClearsIt() {
        drafts.drafts["u1"] = WorkoutDraftEdits.logSet(WorkoutDraftEdits.start("u1", "Push", clock.millis(), "a1", day, mapOf(bench.id to 60.0)), 0, 0, clock.millis())
        val vm = vm()
        assertEquals(WorkoutPhase.RESUME_PROMPT, vm.uiState.value.phase)
        vm.onResume()
        assertEquals(WorkoutPhase.ACTIVE, vm.uiState.value.phase)
        assertTrue(vm.uiState.value.draft!!.exercises[0].sets[0].done)

        vm.onDiscardRequest()
        vm.onDiscardConfirmed()
        assertNull(drafts.drafts["u1"])
        assertEquals(WorkoutPhase.START, vm.uiState.value.phase)
    }
}
