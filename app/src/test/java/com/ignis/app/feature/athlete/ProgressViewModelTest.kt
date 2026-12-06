package com.ignis.app.feature.athlete

import androidx.lifecycle.SavedStateHandle
import com.ignis.app.FakeAthleteProfileRepository
import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeProgressRepository
import com.ignis.app.FakeRecordsCache
import com.ignis.app.FakeWorkoutRepository
import com.ignis.app.data.exercise.CachedExercises
import com.ignis.app.data.exercise.ExerciseCache
import com.ignis.app.data.exercise.ExerciseDto
import com.ignis.app.data.exercise.ExerciseRemoteSource
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.domain.model.WorkoutSession
import com.ignis.app.domain.progress.ExercisePr
import com.ignis.app.domain.progress.ExerciseSessionPoint
import com.ignis.app.domain.progress.TrendRange
import com.ignis.app.domain.progress.WeekVolume
import com.ignis.app.domain.usecase.GetAthleteSessionsUseCase
import com.ignis.app.domain.usecase.GetExercisePrsUseCase
import com.ignis.app.domain.usecase.GetExerciseProgressUseCase
import com.ignis.app.domain.usecase.GetMySessionsUseCase
import com.ignis.app.domain.usecase.GetWeeklyVolumeUseCase
import com.ignis.app.domain.usecase.GetWeightHistoryUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.RecordsTracker
import com.ignis.app.feature.athlete.progress.ProgressViewModel
import java.net.UnknownHostException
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModelTest {
    private val now = Instant.parse("2026-12-06T12:00:00Z") // a Sunday
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
        override fun instant() = now
    }
    private val auth = FakeAuthRepository()
    private val progress = FakeProgressRepository()
    private val profile = FakeAthleteProfileRepository()
    private val workouts = FakeWorkoutRepository()
    private val cache = FakeRecordsCache()

    private val noRemote = object : ExerciseRemoteSource { override suspend fun fetchAll(): List<ExerciseDto> = emptyList() }
    private val noCache = object : ExerciseCache {
        override suspend fun read(): CachedExercises? = null
        override suspend fun write(json: String, savedAtMillis: Long) = Unit
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        auth.state.value = AuthState.SignedIn(UserProfile("u1", UserRole.ATHLETE, "Sam", Gender.MALE))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm(athleteId: String? = null) = ProgressViewModel(
        SavedStateHandle(if (athleteId == null) emptyMap() else mapOf("athleteId" to athleteId)),
        ObserveAuthStateUseCase(auth),
        GetExercisePrsUseCase(progress),
        GetExerciseProgressUseCase(progress),
        GetWeeklyVolumeUseCase(progress),
        GetWeightHistoryUseCase(profile),
        GetMySessionsUseCase(workouts),
        GetAthleteSessionsUseCase(workouts),
        RecordsTracker(cache, progress),
        ExerciseRepository(noRemote, noCache, clock),
        clock,
    )

    private fun week(monday: String, sessions: Int, volume: Double) = WeekVolume(LocalDate.parse(monday), sessions, sessions * 10, volume)
    private fun pr(id: String, on: Instant) = ExercisePr(id, 100.0, 5, on, 116.7, on, 500.0, null, 4, on)
    private fun point(daysAgo: Int, top: Double, e1rm: Double) =
        ExerciseSessionPoint("s$daysAgo", now.minusSeconds(daysAgo * 86_400L), top, 5, e1rm, 1_000.0, 3, 0)

    private fun session(id: String, started: String) = WorkoutSession(
        id, "u1", "Push", Instant.parse(started), Instant.parse(started).plusSeconds(3_600), null, emptyList(),
    ).also { workouts.sessions[id] = it }

    @Test
    fun load_fillsStreakGridBarsRecordsAndWeight() {
        progress.weeks = Result.success(
            listOf(week("2026-11-16", 2, 5_000.0), week("2026-11-23", 3, 6_000.0), week("2026-11-30", 1, 2_000.0), week("2026-12-07", 0, 0.0)),
        )
        progress.prs = Result.success(listOf(pr("e1", now.minusSeconds(2 * 86_400L)), pr("e2", now.minusSeconds(60 * 86_400L))))
        profile.history = Result.success(listOf(WeightEntry(LocalDate.of(2026, 12, 5), 80.0), WeightEntry(LocalDate.of(2026, 10, 5), 82.0)))
        session("a", "2026-12-04T10:00:00Z") // Friday
        val vm = vm()
        vm.load()
        val s = vm.uiState.value
        assertFalse(s.isLoading)
        assertNull(s.error)
        assertFalse(s.readOnly)
        assertEquals(3, s.streak) // the empty current week does not break it
        assertEquals(4, s.weekBars!!.fractions.size)
        assertEquals(1f, s.weekBars!!.fractions[1], 1e-6f) // the biggest week
        assertEquals(8, s.grid.size)
        assertEquals(true, s.grid.last()[4]) // Friday of this week
        assertEquals(listOf("e1", "e2"), s.prs.map { it.exerciseId })
        assertTrue(s.prs[0].isNew)
        assertFalse(s.prs[1].isNew)
        assertEquals("100 kg × 5", s.prs[0].headline)
        assertEquals("80 kg", s.weight!!.latest)
        assertNotNull(s.weight!!.line)
        // the athlete's own load keeps the cached records current for Celebrate
        assertEquals(setOf("e1", "e2"), cache.stored["u1"]!!.keys)
        assertEquals(116.7, cache.stored["u1"]!!["e1"]!!.bestE1rmKg!!, 1e-9)
    }

    @Test
    fun coachView_isReadOnly_asksForThatAthlete_andDoesNotTouchTheCache() {
        progress.prs = Result.success(listOf(pr("e1", now)))
        val vm = vm(athleteId = "ath7")
        vm.load()
        assertTrue(vm.uiState.value.readOnly)
        assertEquals(1, vm.uiState.value.prs.size)
        assertTrue(cache.stored.isEmpty())
    }

    @Test
    fun noData_isAnEmptyScreen_notAnError() {
        val vm = vm()
        vm.load()
        val s = vm.uiState.value
        assertFalse(s.isLoading)
        assertNull(s.error)
        assertEquals(0, s.streak)
        assertNull(s.weekBars)
        assertNull(s.weight)
        assertTrue(s.prs.isEmpty())
    }

    @Test
    fun offline_showsTheConnectionMessage_andKeepsWhatWasLoaded() {
        progress.weeks = Result.success(listOf(week("2026-11-30", 1, 2_000.0)))
        val vm = vm()
        vm.load()
        progress.weeks = Result.failure(UnknownHostException("offline"))
        progress.prs = Result.failure(UnknownHostException("offline"))
        vm.load()
        val s = vm.uiState.value
        assertNotNull(s.error)
        assertEquals(1, s.weekBars!!.fractions.size)
    }

    @Test
    fun trend_defaultsTo3M_rangeChipsReload_tapShowsATooltip_andTheRecordIsMarked() {
        progress.prs = Result.success(listOf(pr("e1", now)))
        progress.points["e1"] = Result.success(listOf(point(40, 90.0, 105.0), point(20, 100.0, 116.7), point(5, 95.0, 110.0)))
        val vm = vm()
        vm.load()
        vm.onSelectExercise("e1")
        var t = vm.uiState.value.trend!!
        assertEquals(TrendRange.QUARTER, t.range)
        assertFalse(t.isLoading)
        assertEquals(3, t.chart!!.infos.size)
        assertEquals(1, t.chart!!.prIndex) // the 116.7 session
        assertEquals(now.minusSeconds(90 * 86_400L), progress.fromArgs.last())

        vm.onRange(TrendRange.MONTH)
        t = vm.uiState.value.trend!!
        assertEquals(TrendRange.MONTH, t.range)
        assertEquals(now.minusSeconds(30 * 86_400L), progress.fromArgs.last())

        vm.onSelectPoint(2)
        assertEquals(2, vm.uiState.value.trend!!.selected)
        vm.onSelectPoint(2)
        assertNull(vm.uiState.value.trend!!.selected) // same point again hides it

        vm.onSelectExercise("e1")
        assertNull(vm.uiState.value.trend) // tapping the open exercise closes it
    }

    @Test
    fun trend_errorStaysOnThatPanel() {
        progress.prs = Result.success(listOf(pr("e1", now)))
        progress.points["e1"] = Result.failure(UnknownHostException("offline"))
        val vm = vm()
        vm.load()
        vm.onSelectExercise("e1")
        assertNotNull(vm.uiState.value.trend!!.error)
        assertNull(vm.uiState.value.error)
    }
}
