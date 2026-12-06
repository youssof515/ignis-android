package com.ignis.app.feature.athlete.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.progress.ExercisePr
import com.ignis.app.domain.progress.ProgressMath
import com.ignis.app.domain.usecase.GetExercisePrsUseCase
import com.ignis.app.domain.usecase.GetExerciseProgressUseCase
import com.ignis.app.domain.usecase.GetWeeklyVolumeUseCase
import com.ignis.app.domain.usecase.GetWeightHistoryUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.feature.common.UiErrorMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Weekly volume, personal records, one exercise's trend and the body-weight chart (all read-only). */
@HiltViewModel
class ProgressViewModel @Inject constructor(
    private val observeAuth: ObserveAuthStateUseCase,
    private val getPrs: GetExercisePrsUseCase,
    private val getProgress: GetExerciseProgressUseCase,
    private val getWeeks: GetWeeklyVolumeUseCase,
    private val getWeights: GetWeightHistoryUseCase,
    private val exercises: ExerciseRepository,
    private val clock: Clock,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ProgressUiState())
    val uiState: StateFlow<ProgressUiState> = _uiState.asStateFlow()

    private var names: Map<String, String> = emptyMap()

    fun load() {
        _uiState.update { it.copy(isLoading = it.prs.isEmpty() && it.weeks.isEmpty(), error = null) }
        viewModelScope.launch {
            val me = (observeAuth().first { it !is AuthState.Loading } as? AuthState.SignedIn)?.profile?.id
            if (me == null) {
                _uiState.update { it.copy(isLoading = false, error = "Sign in again") }
                return@launch
            }
            val prs = async { getPrs() }
            val weeks = async { getWeeks(WEEKS, clock.zone) }
            val weights = async { getWeights(me, WEIGHT_DAYS) }
            val library = async { runCatching { exercises.all() }.getOrDefault(emptyList()) }
            names = library.await().associate { it.id to it.name }

            val prResult = prs.await()
            val weekResult = weeks.await()
            val weightResult = weights.await()
            val failure = prResult.exceptionOrNull() ?: weekResult.exceptionOrNull()
            val now = clock.instant()
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = failure?.let(UiErrorMessages::of),
                    weeks = weekResult.getOrDefault(it.weeks),
                    prs = prResult.getOrNull()?.map { pr -> row(pr, now) } ?: it.prs,
                    weights = weightResult.getOrNull()?.sortedBy { w -> w.date } ?: it.weights,
                )
            }
        }
    }

    private fun row(pr: ExercisePr, now: java.time.Instant): PrRow {
        val e1rm = pr.bestE1rmKg?.let { "est. 1RM ${ProgressMath.kg(it)} kg" }
        val detail = listOfNotNull(e1rm, "${pr.sessions} workouts").joinToString(" · ")
        val on = pr.bestWeightOn
        return PrRow(
            exerciseId = pr.exerciseId,
            name = names[pr.exerciseId] ?: "Exercise",
            headline = ProgressMath.headline(pr) ?: "—",
            detail = detail,
            isNew = ProgressMath.isRecent(on ?: pr.lastDoneOn, now),
        )
    }

    fun onSelectExercise(exerciseId: String) {
        if (_uiState.value.trend?.exerciseId == exerciseId) {
            _uiState.update { it.copy(trend = null) } // tapping the open one closes it
            return
        }
        val name = names[exerciseId] ?: "Exercise"
        _uiState.update { it.copy(trend = ExerciseTrend(exerciseId, name)) }
        viewModelScope.launch {
            getProgress(exerciseId).fold(
                onSuccess = { points ->
                    _uiState.update { s -> if (s.trend?.exerciseId == exerciseId) s.copy(trend = s.trend.copy(isLoading = false, points = points)) else s }
                },
                onFailure = { e ->
                    _uiState.update { s -> if (s.trend?.exerciseId == exerciseId) s.copy(trend = s.trend.copy(isLoading = false, error = UiErrorMessages.of(e))) else s }
                },
            )
        }
    }

    companion object {
        const val WEEKS = 8
        const val WEIGHT_DAYS = 90
    }
}
