package com.ignis.app.feature.coach.athletedetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.training.TrainingDataSource
import com.ignis.app.domain.usecase.CalculateAgeUseCase
import com.ignis.app.domain.usecase.GetAthleteGenderUseCase
import com.ignis.app.domain.usecase.GetAthleteProfileUseCase
import com.ignis.app.domain.usecase.GetWeightHistoryUseCase
import com.ignis.app.domain.usecase.SevenDayAverageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import com.ignis.app.domain.volume.Muscle
import java.time.Clock
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Read-only: there is no function here that writes anything. */
@HiltViewModel
class CoachAthleteDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getAthleteProfile: GetAthleteProfileUseCase,
    private val getWeightHistory: GetWeightHistoryUseCase,
    private val trainingData: TrainingDataSource,
    private val getAthleteGender: GetAthleteGenderUseCase,
    private val calculateAge: CalculateAgeUseCase,
    private val sevenDayAverage: SevenDayAverageUseCase,
    private val clock: Clock,
) : ViewModel() {

    private val athleteId: String = savedStateHandle["athleteId"] ?: ""

    private val _uiState = MutableStateFlow(
        CoachAthleteDetailUiState(name = savedStateHandle["name"] ?: ""),
    )
    val uiState: StateFlow<CoachAthleteDetailUiState> = _uiState.asStateFlow()

    fun onScreenShown() {
        _uiState.update { it.copy(isLoading = it.profile == null, errorMessage = null) }
        viewModelScope.launch {
            val today = LocalDate.now(clock)
            val profileResult = getAthleteProfile(athleteId)
            val historyResult = getWeightHistory(athleteId, HISTORY_DAYS)

            if (profileResult.isFailure || historyResult.isFailure) {
                _uiState.update { it.copy(isLoading = false, errorMessage = "Could not load this athlete, try again") }
                return@launch
            }
            val profile = profileResult.getOrNull()
            val history = historyResult.getOrThrow().sortedByDescending { it.date }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = null,
                    profile = profile,
                    age = profile?.let { p -> calculateAge(p.birthDate, today) },
                    latestWeightKg = history.firstOrNull()?.weightKg,
                    sevenDayAverageKg = sevenDayAverage(history, today),
                    recentWeights = history.take(RECENT_COUNT),
                )
            }
            getAthleteGender(athleteId).onSuccess { gender -> _uiState.update { it.copy(gender = gender) } }
            loadTraining(today)
        }
    }

    /** Fire map and weekly volume. A failure here must not hide the rest of the screen. */
    private suspend fun loadTraining(today: LocalDate) {
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        trainingData.week(athleteId, weekStart).onSuccess { week ->
            _uiState.update {
                it.copy(
                    fireLevels = week.regionLevels,
                    weeklyVolume = Muscle.entries.mapNotNull { m ->
                        val w = week.muscles[m] ?: return@mapNotNull null
                        VolumeRow(m, w.done, w.planned, w.indirect).takeIf { row -> row.planned > 0.0 || row.done > 0.0 }
                    },
                )
            }
        }
    }

    private companion object {
        const val HISTORY_DAYS = 90
        const val RECENT_COUNT = 10
    }
}