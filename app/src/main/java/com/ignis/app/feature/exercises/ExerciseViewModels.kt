package com.ignis.app.feature.exercises

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.core.common.LOG_TAG
import com.ignis.app.data.exercise.ExerciseMediaRepository
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.data.exercise.MediaPair
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.BodyView
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOAD_ERROR = "Could not load the exercises. Check your connection and try again."

/** slug -> the END (or single) picture for the athlete's body; exercises without one are left out. */
private fun ExerciseMediaRepository.thumbnails(list: List<Exercise>, gender: Gender?): Map<String, String> =
    list.mapNotNull { e -> mediaFor(e.slug, gender)?.thumbnail?.let { e.slug to it } }.toMap()

private suspend fun ObserveAuthStateUseCase.currentGender(): Gender? =
    (invoke().first() as? AuthState.SignedIn)?.profile?.gender

// ---------------------------------------------------------------- best exercises for a group

data class BestForUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val group: ExerciseGroup = ExerciseGroup.CHEST,
    val exercises: List<Exercise> = emptyList(),
    val gender: Gender? = null,
    val thumbnails: Map<String, String> = emptyMap(),
) {
    /** Every region that is level 4 in at least one exercise of the group: the small body in the header lights them all. */
    val headerLevels: Map<String, Int>
        get() = exercises.flatMap { it.regions.entries }.filter { it.value == 4 }.associate { it.key to 4 }

    val headerView: BodyView
        get() = if (exercises.count { it.view == BodyView.BACK } > exercises.size / 2) BodyView.BACK else BodyView.FRONT
}

@HiltViewModel
class BestForViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ExerciseRepository,
    private val media: ExerciseMediaRepository,
    private val observeAuth: ObserveAuthStateUseCase,
) : ViewModel() {

    private val group = ExerciseGroup.fromServer(savedStateHandle["group"]) ?: ExerciseGroup.CHEST
    private val _uiState = MutableStateFlow(BestForUiState(group = group))
    val uiState: StateFlow<BestForUiState> = _uiState.asStateFlow()

    fun onScreenShown() {
        viewModelScope.launch {
            val gender = observeAuth.currentGender()
            _uiState.update { it.copy(gender = gender) }
            try {
                repository.all()
                val list = repository.byGroup(group)
                _uiState.update { it.copy(isLoading = false, errorMessage = null, exercises = list, thumbnails = media.thumbnails(list, gender)) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = LOAD_ERROR) }
            }
        }
    }

    fun onRetry() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        onScreenShown()
    }
}

// ---------------------------------------------------------------- one exercise

data class ExerciseCardUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val exercise: Exercise? = null,
    val alternatives: List<Exercise> = emptyList(),
    val gender: Gender? = null,
    /** Inside a workout the card offers SWAP EXERCISE; outside it offers SEE BEST FOR <GROUP>. */
    val inWorkout: Boolean = false,
    val swapSheetOpen: Boolean = false,
    /** The exercise this one replaced, for this session only. */
    val swappedFrom: Exercise? = null,
    /** Start/End (or single) pictures of the shown exercise for the athlete's body; null = none, show the body instead. */
    val media: MediaPair? = null,
    val thumbnails: Map<String, String> = emptyMap(),
    /** Pictures of the next exercise in the same group, preloaded so the next card opens at once. */
    val nextMedia: MediaPair? = null,
)

@HiltViewModel
class ExerciseCardViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: ExerciseRepository,
    private val media: ExerciseMediaRepository,
    private val observeAuth: ObserveAuthStateUseCase,
) : ViewModel() {

    private val slug: String = savedStateHandle["slug"] ?: ""
    private val _uiState = MutableStateFlow(ExerciseCardUiState(inWorkout = savedStateHandle["inWorkout"] ?: false))
    val uiState: StateFlow<ExerciseCardUiState> = _uiState.asStateFlow()

    fun onScreenShown() {
        viewModelScope.launch {
            val gender = observeAuth.currentGender()
            _uiState.update { it.copy(gender = gender) }
            try {
                repository.all()
                val exercise = repository.bySlug(slug)
                _uiState.update {
                    if (exercise == null) it.copy(isLoading = false, errorMessage = "This exercise was not found.")
                    else {
                        val shown = it.exercise ?: exercise
                        val alternatives = repository.alternatives(shown)
                        it.copy(
                            isLoading = false, errorMessage = null, exercise = shown, alternatives = alternatives,
                            media = media.mediaFor(shown.slug, gender), thumbnails = media.thumbnails(alternatives, gender),
                            nextMedia = nextInGroup(shown)?.let { next -> media.mediaFor(next.slug, gender) },
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = LOAD_ERROR) }
            }
        }
    }

    private fun nextInGroup(exercise: Exercise): Exercise? {
        val group = repository.byGroup(exercise.group)
        val i = group.indexOfFirst { it.slug == exercise.slug }
        return if (i >= 0) group.getOrNull(i + 1) else null
    }

    fun onRetry() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        onScreenShown()
    }

    fun onSwapClick() = _uiState.update { it.copy(swapSheetOpen = true) }

    fun onSwapDismissed() = _uiState.update { it.copy(swapSheetOpen = false) }

    /** Replaces the exercise for this session only (nothing is saved to the plan) and logs the swap. */
    fun onSwapChosen(replacement: Exercise) {
        val current = _uiState.value.exercise ?: return
        Log.i(LOG_TAG, "exercise swap: ${current.slug} -> ${replacement.slug}")
        _uiState.update {
            it.copy(
                exercise = replacement,
                alternatives = repository.alternatives(replacement),
                media = media.mediaFor(replacement.slug, it.gender),
                thumbnails = media.thumbnails(repository.alternatives(replacement), it.gender),
                swappedFrom = current,
                swapSheetOpen = false,
            )
        }
    }
}

// ---------------------------------------------------------------- picker (coach)

data class ExercisePickerUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val all: List<Exercise> = emptyList(),
    val query: String = "",
    /** null = all groups */
    val group: ExerciseGroup? = null,
    val gender: Gender? = null,
    val thumbnails: Map<String, String> = emptyMap(),
) {
    val visible: List<Exercise>
        get() = all.filter { e ->
            (group == null || e.group == group) && (query.isBlank() || e.name.contains(query.trim(), ignoreCase = true))
        }
}

@HiltViewModel
class ExercisePickerViewModel @Inject constructor(
    private val repository: ExerciseRepository,
    private val media: ExerciseMediaRepository,
    private val observeAuth: ObserveAuthStateUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExercisePickerUiState())
    val uiState: StateFlow<ExercisePickerUiState> = _uiState.asStateFlow()

    fun onScreenShown() {
        viewModelScope.launch {
            val gender = observeAuth.currentGender()
            _uiState.update { it.copy(gender = gender) }
            try {
                val all = repository.all()
                _uiState.update { it.copy(isLoading = false, errorMessage = null, all = all, thumbnails = media.thumbnails(all, gender)) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = LOAD_ERROR) }
            }
        }
    }

    fun onRetry() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        onScreenShown()
    }

    fun onQueryChange(query: String) = _uiState.update { it.copy(query = query) }

    fun onGroupSelected(group: ExerciseGroup?) = _uiState.update { it.copy(group = group) }
}