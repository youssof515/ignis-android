package com.ignis.app.feature.athlete.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.core.designsystem.firemap.FireBodyView
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.training.MuscleWeek
import com.ignis.app.domain.training.TrainingDataSource
import com.ignis.app.domain.training.TrainingWeek
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.RegionTipUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class FireMapViewModel @Inject constructor(
    private val observeAuthState: ObserveAuthStateUseCase,
    private val trainingData: TrainingDataSource,
    private val clock: Clock,
) : ViewModel() {

    private val tipRule = RegionTipUseCase()
    private val _uiState = MutableStateFlow(FireMapUiState(weekLabel = weekLabel(weekStart())))
    val uiState: StateFlow<FireMapUiState> = _uiState.asStateFlow()

    private var week: TrainingWeek? = null

    private fun weekStart(): LocalDate = LocalDate.now(clock).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun onScreenShown() {
        viewModelScope.launch {
            val profile = (observeAuthState().first() as? AuthState.SignedIn)?.profile ?: return@launch
            val athleteId = profile.id
            _uiState.update { it.copy(gender = profile.gender) }
            trainingData.week(athleteId, weekStart())
                .onSuccess {
                    week = it
                    _uiState.update { s -> refreshSelection(s.copy(isLoading = false, errorMessage = null, regionLevels = it.regionLevels)) }
                }
                .onFailure { _uiState.update { it.copy(isLoading = false, errorMessage = "Could not load your week") } }
        }
    }

    fun onViewToggled(view: FireBodyView) = _uiState.update { s ->
        // Keep the selection when that muscle is visible from the new side; otherwise pick a sensible default.
        val visible = if (view == FireBodyView.FRONT) FRONT_GROUPS else BACK_GROUPS
        val group = if (s.selectedGroup in visible) s.selectedGroup else if (view == FireBodyView.FRONT) MuscleGroup.CHEST else MuscleGroup.BACK
        refreshSelection(s.copy(view = view, selectedGroup = group))
    }

    fun onGroupSelected(groupId: String) {
        val group = MuscleGroup.fromId(groupId) ?: return
        _uiState.update { refreshSelection(it.copy(selectedGroup = group)) }
    }

    private fun refreshSelection(state: FireMapUiState): FireMapUiState {
        val muscles = week?.muscles.orEmpty()
        val group = state.selectedGroup
        val done = group.muscles.sumOf { muscles[it]?.done ?: 0.0 }
        val planned = group.muscles.sumOf { muscles[it]?.planned ?: 0.0 }
        return state.copy(
            selectedWeek = MuscleWeek(done, planned, group.muscles.sumOf { muscles[it]?.indirect ?: 0.0 }),
            tip = tipRule(group, state.regionLevels),
        )
    }

    private fun weekLabel(start: LocalDate): String {
        val end = start.plusDays(6)
        fun month(d: LocalDate) = d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase()
        return if (start.month == end.month) {
            "THIS WEEK \u00B7 ${start.dayOfMonth}\u2013${end.dayOfMonth} ${month(end)}"
        } else {
            "THIS WEEK \u00B7 ${start.dayOfMonth} ${month(start)}\u2013${end.dayOfMonth} ${month(end)}"
        }
    }

    companion object {
        val FRONT_GROUPS = setOf(
            MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.FOREARMS,
            MuscleGroup.ABS, MuscleGroup.TRAPS, MuscleGroup.QUADS, MuscleGroup.CALVES,
        )
        val BACK_GROUPS = setOf(
            MuscleGroup.BACK, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.FOREARMS, MuscleGroup.ABS,
            MuscleGroup.TRAPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES,
        )
    }
}