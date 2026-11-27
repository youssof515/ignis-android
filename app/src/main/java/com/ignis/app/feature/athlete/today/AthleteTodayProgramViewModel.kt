package com.ignis.app.feature.athlete.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.core.common.safeWarn
import com.ignis.app.domain.model.AssignedProgram
import com.ignis.app.domain.usecase.GetAssignedProgramUseCase
import com.ignis.app.domain.usecase.GetMyCoachUseCase
import com.ignis.app.domain.usecase.ProgramSchedule
import com.ignis.app.domain.usecase.ProgramToday
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What the "My program" place on Today shows. */
sealed interface ProgramCardState {
    /** No coach, still loading, or the coach lookup failed: nothing on screen. */
    data object Hidden : ProgramCardState
    /** Coach linked, no active program. */
    data object Empty : ProgramCardState
    data class Program(val assigned: AssignedProgram, val today: ProgramToday) : ProgramCardState
    /** The program could not be loaded even after the automatic retries: a small "Retry" line. */
    data object RetryLine : ProgramCardState
}

/**
 * Today's program card. The coach is checked first: without a linked coach nothing is queried and nothing shown.
 * Errors never show server text: the card stays hidden while loading and becomes a retry line on failure.
 */
@HiltViewModel
class AthleteTodayProgramViewModel @Inject constructor(
    private val getMyCoach: GetMyCoachUseCase,
    private val getAssigned: GetAssignedProgramUseCase,
    private val clock: Clock,
) : ViewModel() {

    private val _state = MutableStateFlow<ProgramCardState>(ProgramCardState.Hidden)
    val state: StateFlow<ProgramCardState> = _state.asStateFlow()

    fun onScreenShown() = load()

    fun onRetry() {
        _state.value = ProgramCardState.Hidden
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val coach = getMyCoach().getOrElse {
                safeWarn("my coach lookup failed", it)
                null
            }
            if (coach == null) {
                _state.value = ProgramCardState.Hidden
                return@launch
            }
            // The repository already retries network errors with backoff before giving up.
            getAssigned().fold(
                onSuccess = { a ->
                    _state.value = if (a == null) {
                        ProgramCardState.Empty
                    } else {
                        ProgramCardState.Program(a, ProgramSchedule.today(a.program, a.assignment.startDate, LocalDate.now(clock)))
                    }
                },
                onFailure = {
                    safeWarn("my program load failed", it)
                    _state.value = ProgramCardState.RetryLine
                },
            )
        }
    }
}
