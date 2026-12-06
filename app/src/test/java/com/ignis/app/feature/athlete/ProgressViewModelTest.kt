package com.ignis.app.feature.athlete

import com.ignis.app.FakeAthleteProfileRepository
import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeProgressRepository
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
import com.ignis.app.domain.progress.ExercisePr
import com.ignis.app.domain.progress.ExerciseSessionPoint
import com.ignis.app.domain.progress.WeekVolume
import com.ignis.app.domain.usecase.GetExercisePrsUseCase
import com.ignis.app.domain.usecase.GetExerciseProgressUseCase
import com.ignis.app.domain.usecase.GetWeeklyVolumeUseCase
import com.ignis.app.domain.usecase.GetWeightHistoryUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.feature.athlete.progress.ProgressViewModel
import java.io.IOException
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
    private val now = Instant.parse("2026-12-06T12:00:00Z")
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
        override fun instant() = now
    }
    private val auth = FakeAuthRepository()
    private val progress = FakeProgressRepository()
    private val profile = FakeAthleteProfileRepository()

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

    private fun vm() = ProgressViewModel(
        ObserveAuthStateUseCase(auth),
        GetExercisePrsUseCase(progress),
        GetExerciseProgressUseCase(progress),
        GetWeeklyVolumeUseCase(progress),
        GetWeightHistoryUseCase(profile),
        ExerciseRepository(noRemote, noCache, clock),
        clock,
    )

    private fun pr(id: String, on: Instant) = ExercisePr(id, 100.0, 5, on, 116.7, on, 500.0, null, 4, on)
    private fun point(i: Int, top: Double) = ExerciseSessionPoint("s$i", now.minusSeconds(i * 86_400L), top, 5, null, 1_000.0, 3, 0)

    @Test
    fun load_fillsWeeksRecordsAndWeights_withTheWeeksOldestFirst_andThePhoneZone() {
        progress.weeks = Result.success(listOf(WeekVolume(LocalDate.of(2026, 11, 30), 2, 20, 5_000.0), WeekVolume(LocalDate.of(2026, 12, 7).minusDays(7), 0, 0, 0.0)))
        progress.prs = Result.success(listOf(pr("e1", now.minusSeconds(2 * 86_400L)), pr("e2", now.minusSeconds(60 * 86_400L))))
        profile.history = Result.success(listOf(WeightEntry(LocalDate.of(2026, 12, 5), 80.0), WeightEntry(LocalDate.of(2026, 10, 5), 82.0)))
        val vm = vm()
        vm.load()
        val s = vm.uiState.value
        assertFalse(s.isLoading)
        assertNull(s.error)
        assertEquals(2, s.weeks.size)
        assertEquals(ZoneOffset.UTC, progress.lastZone)
        assertEquals(listOf("e1", "e2"), s.prs.map { it.exerciseId })
        assertTrue(s.prs[0].isNew) // set 2 days ago
        assertFalse(s.prs[1].isNew) // 60 days ago
        assertEquals("100 kg × 5", s.prs[0].headline)
        assertEquals("est. 1RM 116.7 kg · 4 workouts", s.prs[0].detail)
        assertEquals(listOf(82.0, 80.0), s.weights.map { it.weightKg }) // oldest first
    }

    @Test
    fun noData_isAnEmptyScreen_notAnError() {
        val vm = vm()
        vm.load()
        val s = vm.uiState.value
        assertFalse(s.isLoading)
        assertNull(s.error)
        assertTrue(s.prs.isEmpty() && s.weeks.isEmpty() && s.weights.isEmpty())
    }

    @Test
    fun offline_showsTheConnectionMessage_andKeepsWhatWasLoaded() {
        progress.weeks = Result.success(listOf(WeekVolume(LocalDate.of(2026, 11, 30), 1, 10, 2_000.0)))
        val vm = vm()
        vm.load()
        progress.weeks = Result.failure(UnknownHostException("offline"))
        progress.prs = Result.failure(IOException("offline"))
        vm.load()
        val s = vm.uiState.value
        assertNotNull(s.error)
        assertEquals(1, s.weeks.size) // the earlier numbers stay
    }

    @Test
    fun selectingAnExercise_loadsItsTrend_tappingAgainCloses_andAnErrorStaysOnThatPanel() {
        progress.prs = Result.success(listOf(pr("e1", now)))
        progress.points["e1"] = Result.success(listOf(point(3, 60.0), point(1, 65.0)))
        val vm = vm()
        vm.load()
        vm.onSelectExercise("e1")
        val trend = vm.uiState.value.trend!!
        assertFalse(trend.isLoading)
        assertEquals(2, trend.points.size)
        assertEquals(listOf("e1"), progress.progressCalls)

        vm.onSelectExercise("e1")
        assertNull(vm.uiState.value.trend)

        progress.points["e1"] = Result.failure(UnknownHostException("offline"))
        vm.onSelectExercise("e1")
        assertNotNull(vm.uiState.value.trend!!.error)
        assertNull(vm.uiState.value.error) // the page itself is fine
    }
}
