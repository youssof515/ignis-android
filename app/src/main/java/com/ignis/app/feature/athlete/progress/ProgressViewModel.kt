package com.ignis.app.feature.athlete.progress

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.progress.ExercisePr
import com.ignis.app.domain.progress.ProgressMath
import com.ignis.app.domain.progress.TrendRange
import com.ignis.app.domain.usecase.GetAthleteSessionsUseCase
import com.ignis.app.domain.usecase.GetExercisePrsUseCase
import com.ignis.app.domain.usecase.GetExerciseProgressUseCase
import com.ignis.app.domain.usecase.GetMySessionsUseCase
import com.ignis.app.domain.usecase.GetWeeklyVolumeUseCase
import com.ignis.app.domain.usecase.GetWeightHistoryUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.RecordsTracker
import com.ignis.app.feature.common.UiErrorMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val DAY = DateTimeFormatter.ofPattern("d MMM")

/**
 * Progress for the signed-in athlete, or (read-only) for one athlete a linked coach is looking at: the nav entry's
 * `athleteId` argument decides. Everything the charts draw is precomputed here (see ChartData.kt).
 */
@HiltViewModel
class ProgressViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val observeAuth: ObserveAuthStateUseCase,
    private val getPrs: GetExercisePrsUseCase,
    private val getProgress: GetExerciseProgressUseCase,
    private val getWeeks: GetWeeklyVolumeUseCase,
    private val getWeights: GetWeightHistoryUseCase,
    private val getMySessions: GetMySessionsUseCase,
    private val getAthleteSessions: GetAthleteSessionsUseCase,
    private val records: RecordsTracker,
    private val exercises: ExerciseRepository,
    private val clock: Clock,
) : ViewModel() {
    /** Set when a coach opens an athlete; null for the athlete's own screen. */
    private val athleteId: String? = savedStateHandle["athleteId"]

    private val _uiState = MutableStateFlow(ProgressUiState(readOnly = athleteId != null))
    val uiState: StateFlow<ProgressUiState> = _uiState.asStateFlow()

    private var names: Map<String, String> = emptyMap()
    private var prByExercise: Map<String, PrRow> = emptyMap()

    fun load() {
        _uiState.update { it.copy(isLoading = it.prs.isEmpty() && it.weekBars == null && it.streak == null, error = null) }
        viewModelScope.launch {
            val profile = (observeAuth().first { it !is AuthState.Loading } as? AuthState.SignedIn)?.profile
            if (profile == null) {
                _uiState.update { it.copy(isLoading = false, error = "Sign in again") }
                return@launch
            }
            val subject = athleteId ?: profile.id
            val zone = clock.zone
            val today = LocalDate.now(clock)
            val gridFrom = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((GRID_WEEKS - 1).toLong()).atStartOfDay(zone).toInstant()
            val to = clock.instant().plusSeconds(86_400)

            val prs = async { getPrs(athleteId) }
            val weeks = async { getWeeks(STREAK_WEEKS, zone, athleteId) }
            val weights = async { getWeights(subject, WEIGHT_DAYS) }
            val sessions = async { if (athleteId == null) getMySessions(gridFrom, to) else getAthleteSessions(athleteId, gridFrom, to) }
            val library = async { runCatching { exercises.all() }.getOrDefault(emptyList()) }
            names = library.await().associate { it.id to it.name }

            val prResult = prs.await()
            val weekResult = weeks.await()
            val weightResult = weights.await()
            val sessionResult = sessions.await()
            val failure = prResult.exceptionOrNull() ?: weekResult.exceptionOrNull()
            val now = clock.instant()

            val prRows = prResult.getOrNull()?.map { pr -> row(pr, now) }
            prRows?.let { rows -> prByExercise = rows.associateBy { it.exerciseId } }
            // The athlete's own load keeps the cached records current (Celebrate compares against them, offline too).
            if (athleteId == null) prResult.getOrNull()?.let { runCatching { records.store(profile.id, it) } }

            _uiState.update { s ->
                var next = s.copy(isLoading = false, error = failure?.let(UiErrorMessages::of), prs = prRows ?: s.prs)
                weekResult.getOrNull()?.let { all ->
                    val shown = all.sortedBy { it.weekStart }.takeLast(BAR_WEEKS)
                    val cur = ProgressMath.thisWeek(all)
                    next = next.copy(
                        streak = ProgressMath.streak(all),
                        weekBars = ChartBuilder.bars(shown),
                        thisWeek = cur?.takeIf { it.sets > 0 }?.let { "${ProgressMath.volume(it.volumeKg)} kg this week · ${it.sessions} workouts · ${it.sets} sets" },
                    )
                }
                sessionResult.getOrNull()?.let { list ->
                    val days = ChartBuilder.trainedDays(list.map { it.startedAt }, zone)
                    next = next.copy(
                        grid = ProgressMath.consistencyGrid(days, today, GRID_WEEKS),
                        gridDescription = "Training days over the last $GRID_WEEKS weeks: ${days.size} days trained.",
                    )
                }
                weightResult.getOrNull()?.let { list -> next = next.copy(weight = weightCard(list.sortedBy { w -> w.date })) }
                next
            }
        }
    }

    private fun weightCard(w: List<com.ignis.app.domain.model.WeightEntry>): com.ignis.app.feature.athlete.progress.WeightCard? {
        if (w.isEmpty()) return null
        val latest = w.last()
        val delta = if (w.size >= 2) ProgressMath.changeLabel(latest.weightKg - w.first().weightKg) else null
        return WeightCard(
            latest = "${ProgressMath.kg(latest.weightKg)} kg",
            subtitle = listOfNotNull("Latest ${latest.date.format(DAY)}", delta?.let { "$it since ${w.first().date.format(DAY)}" }).joinToString(" · "),
            line = ChartBuilder.bodyWeight(w),
        )
    }

    private fun row(pr: ExercisePr, now: Instant): PrRow {
        val e1rm = pr.bestE1rmKg?.let { "est. 1RM ${ProgressMath.kg(it)} kg" }
        return PrRow(
            exerciseId = pr.exerciseId,
            name = names[pr.exerciseId] ?: "Exercise",
            headline = ProgressMath.headline(pr) ?: "—",
            detail = listOfNotNull(e1rm, "${pr.sessions} workouts").joinToString(" · "),
            isNew = ProgressMath.isRecent(pr.bestWeightOn ?: pr.lastDoneOn, now),
            bestE1rmKg = pr.bestE1rmKg,
            bestWeightKg = pr.bestWeightKg,
        )
    }

    // ------------------------------------------------------------------ trend

    fun onSelectExercise(exerciseId: String) {
        if (_uiState.value.trend?.exerciseId == exerciseId) {
            _uiState.update { it.copy(trend = null) } // tapping the open one closes it
            return
        }
        val name = names[exerciseId] ?: "Exercise"
        _uiState.update { it.copy(trend = ExerciseTrend(exerciseId, name)) }
        loadTrend(exerciseId, TrendRange.QUARTER)
    }

    fun onRange(range: TrendRange) {
        val open = _uiState.value.trend ?: return
        if (open.range == range) return
        _uiState.update { it.copy(trend = open.copy(range = range, isLoading = true, error = null, selected = null)) }
        loadTrend(open.exerciseId, range)
    }

    /** Tap on a session in the chart: its tooltip shows (tap the same one again to hide it). */
    fun onSelectPoint(index: Int) {
        _uiState.update { s -> s.trend?.let { t -> s.copy(trend = t.copy(selected = if (t.selected == index) null else index)) } ?: s }
    }

    private fun loadTrend(exerciseId: String, range: TrendRange) {
        viewModelScope.launch {
            val from = clock.instant().minusSeconds(range.days * 86_400)
            getProgress(exerciseId, athleteId, from).fold(
                onSuccess = { points ->
                    val pr = prByExercise[exerciseId]
                    val chart = ChartBuilder.trend(points, pr?.bestE1rmKg, pr?.bestWeightKg, clock.zone)
                    _uiState.update { s -> s.withTrend(exerciseId, range) { it.copy(isLoading = false, chart = chart, error = null) } }
                },
                onFailure = { e -> _uiState.update { s -> s.withTrend(exerciseId, range) { it.copy(isLoading = false, error = UiErrorMessages.of(e)) } } },
            )
        }
    }

    /** Applies [change] only while this exercise and range are still the open ones (a slow answer for an old range is dropped). */
    private fun ProgressUiState.withTrend(id: String, range: TrendRange, change: (ExerciseTrend) -> ExerciseTrend): ProgressUiState {
        val t = trend ?: return this
        return if (t.exerciseId == id && t.range == range) copy(trend = change(t)) else this
    }

    companion object {
        const val BAR_WEEKS = 8
        const val GRID_WEEKS = 8
        const val STREAK_WEEKS = 26
        const val WEIGHT_DAYS = 90
    }
}
