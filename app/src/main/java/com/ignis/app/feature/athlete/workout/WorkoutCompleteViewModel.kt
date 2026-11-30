package com.ignis.app.feature.athlete.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.training.TrainingDataSource
import com.ignis.app.domain.training.WorkoutSummary
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class WorkoutCompleteUiState(
    val isLoading: Boolean = true,
    val summary: WorkoutSummary? = null,
    /** Changes on every replay; the screen restarts all animations when it changes. */
    val replayKey: Int = 0,
    val gender: Gender? = null,
    /** The workout was saved on the phone only (offline); it uploads later. */
    val pendingUpload: Boolean = false,
)

@HiltViewModel
class WorkoutCompleteViewModel @Inject constructor(
    private val observeAuthState: ObserveAuthStateUseCase,
    private val trainingData: TrainingDataSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkoutCompleteUiState())
    val uiState: StateFlow<WorkoutCompleteUiState> = _uiState.asStateFlow()

    fun onScreenShown() {
        viewModelScope.launch {
            val profile = (observeAuthState().first() as? AuthState.SignedIn)?.profile ?: return@launch
            val id = profile.id
            _uiState.update { it.copy(gender = profile.gender, pendingUpload = com.ignis.app.domain.training.JustFinishedWorkout.take(id)?.second == true) }
            trainingData.lastWorkout(id)
                .onSuccess { summary -> _uiState.update { it.copy(isLoading = false, summary = summary) } }
                .onFailure { _uiState.update { it.copy(isLoading = false) } }
        }
    }

    fun onReplay() = _uiState.update { it.copy(replayKey = it.replayKey + 1) }
}