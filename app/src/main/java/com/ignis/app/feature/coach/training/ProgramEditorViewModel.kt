package com.ignis.app.feature.coach.training

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.data.exercise.ExerciseMediaRepository
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.model.ProgramExercise
import com.ignis.app.domain.model.ProgramGoal
import com.ignis.app.domain.usecase.GetProgramUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.ProgramFieldError
import com.ignis.app.domain.usecase.ProgramLimits
import com.ignis.app.domain.usecase.ProgramValidationException
import com.ignis.app.domain.usecase.ProgramVolumePreviewUseCase
import com.ignis.app.domain.usecase.SaveProgramUseCase
import com.ignis.app.domain.usecase.ValidateProgramUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The edit sheet of one exercise, as typed text (parsed on Done). */
data class ExerciseEditDraft(
    val dayPos: Int,
    val exPos: Int,
    val name: String,
    val sets: String,
    val repsMin: String,
    val repsMax: String,
    val rest: String,
    val rpe: String,
    val notes: String,
    val error: String? = null,
)

data class ProgramEditorUiState(
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val program: Program = Program(),
    /** The last saved (or loaded) version; the screen has unsaved changes when [program] differs from it. */
    val original: Program = Program(),
    /** 0-based position of the selected day tab. */
    val selectedDay: Int = 0,
    val errors: List<ProgramFieldError> = emptyList(),
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val savedMessage: String? = null,
    val editDraft: ExerciseEditDraft? = null,
    val confirmRemoveDay: Int? = null,
    val showDiscard: Boolean = false,
    val exit: Boolean = false,
    val showPreview: Boolean = false,
    val gender: Gender? = null,
    val thumbnails: Map<String, String> = emptyMap(),
) {
    val isNew: Boolean get() = program.id == null
    val hasUnsavedChanges: Boolean get() = program != original
    val day: ProgramDay? get() = program.days.getOrNull(selectedDay)
    val canAddDay: Boolean get() = program.days.size < ProgramLimits.DAYS_MAX
    fun errorFor(field: com.ignis.app.domain.usecase.ProgramField): String? = errors.firstOrNull { it.field == field }?.message
}

@HiltViewModel
class ProgramEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getProgram: GetProgramUseCase,
    private val saveProgram: SaveProgramUseCase,
    private val validateProgram: ValidateProgramUseCase,
    private val volumePreview: ProgramVolumePreviewUseCase,
    private val exercises: ExerciseRepository,
    private val media: ExerciseMediaRepository,
    private val observeAuth: ObserveAuthStateUseCase,
) : ViewModel() {

    private val programId: String? = savedStateHandle.get<String>("programId")?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow(ProgramEditorUiState(isLoading = programId != null))
    val uiState: StateFlow<ProgramEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val gender = (observeAuth().first() as? AuthState.SignedIn)?.profile?.gender
            _uiState.update { it.copy(gender = gender) }
            if (programId != null) load(programId)
        }
    }

    private suspend fun load(id: String) {
        getProgram(id).fold(
            onSuccess = { p -> _uiState.update { it.copy(isLoading = false, program = p, original = p, thumbnails = thumbs(p, it.gender)) } },
            onFailure = { e -> _uiState.update { it.copy(isLoading = false, loadError = e.toProgramMessage()) } },
        )
    }

    fun onRetryLoad() {
        val id = programId ?: return
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch { load(id) }
    }

    private fun thumbs(p: Program, gender: Gender?): Map<String, String> =
        p.days.flatMap { it.exercises }.mapNotNull { e -> media.mediaFor(e.exercise.slug, gender)?.thumbnail?.let { e.exercise.slug to it } }.toMap()

    private fun edit(block: (Program) -> Program) = _uiState.update { s ->
        val p = block(s.program)
        // Live errors only after a failed save: then they follow the edits.
        s.copy(program = p, errors = if (s.errors.isEmpty()) emptyList() else validateProgram(p), savedMessage = null, saveError = null)
    }

    private fun editDay(pos: Int, block: (ProgramDay) -> ProgramDay) =
        edit { p -> p.copy(days = p.days.mapIndexed { i, d -> if (i == pos) block(d) else d }) }

    // ------------------------------------------------ header

    fun onNameChange(name: String) = edit { it.copy(name = name.take(ProgramLimits.NAME_MAX)) }
    fun onGoalSelected(goal: ProgramGoal) = edit { it.copy(goal = goal) }
    fun onWeeksChange(delta: Int) = edit { it.copy(weeks = (it.weeks + delta).coerceIn(ProgramLimits.WEEKS_MIN, ProgramLimits.WEEKS_MAX)) }
    fun onNotesChange(notes: String) = edit { it.copy(notes = notes) }

    // ------------------------------------------------ days

    fun onSelectDay(pos: Int) = _uiState.update { it.copy(selectedDay = pos.coerceIn(0, (it.program.days.size - 1).coerceAtLeast(0))) }

    fun onAddDay() {
        if (!_uiState.value.canAddDay) return
        edit { p -> p.copy(days = p.days + ProgramDay(dayIndex = p.days.size + 1)) }
        _uiState.update { it.copy(selectedDay = it.program.days.size - 1) }
    }

    fun onRemoveDayRequest(pos: Int) = _uiState.update { it.copy(confirmRemoveDay = pos) }
    fun onRemoveDayDismissed() = _uiState.update { it.copy(confirmRemoveDay = null) }

    fun onRemoveDayConfirmed() {
        val pos = _uiState.value.confirmRemoveDay ?: return
        edit { p -> p.copy(days = p.days.filterIndexed { i, _ -> i != pos }.mapIndexed { i, d -> d.copy(dayIndex = i + 1) }) }
        _uiState.update { it.copy(confirmRemoveDay = null, selectedDay = (it.selectedDay.coerceAtMost(it.program.days.size - 1)).coerceAtLeast(0)) }
    }

    fun onDayTitleChange(title: String) = editDay(_uiState.value.selectedDay) { it.copy(title = title.take(30)) }

    // ------------------------------------------------ exercises of the selected day

    fun onExercisePicked(exercise: Exercise) {
        val s = _uiState.value
        if (s.program.days.isEmpty()) return
        editDay(s.selectedDay) { it.copy(exercises = it.exercises + ProgramExercise(exercise = exercise)) }
        _uiState.update { it.copy(thumbnails = thumbs(it.program, it.gender)) }
    }

    /** From the picker (which returns a slug through the back stack). */
    fun onExercisePickedSlug(slug: String) {
        viewModelScope.launch {
            val exercise = exercises.bySlug(slug) ?: runCatching { exercises.all() }.getOrNull()?.firstOrNull { it.slug == slug } ?: return@launch
            onExercisePicked(exercise)
        }
    }

    fun onMoveExercise(pos: Int, up: Boolean) = editDay(_uiState.value.selectedDay) { d ->
        val target = if (up) pos - 1 else pos + 1
        if (pos !in d.exercises.indices || target !in d.exercises.indices) return@editDay d
        val list = d.exercises.toMutableList()
        list[pos] = d.exercises[target].also { list[target] = d.exercises[pos] }
        d.copy(exercises = list)
    }

    fun onRemoveExercise(pos: Int) = editDay(_uiState.value.selectedDay) { d -> d.copy(exercises = d.exercises.filterIndexed { i, _ -> i != pos }) }

    fun onEditExercise(pos: Int) = _uiState.update { s ->
        val e = s.day?.exercises?.getOrNull(pos) ?: return@update s
        s.copy(
            editDraft = ExerciseEditDraft(
                dayPos = s.selectedDay, exPos = pos, name = e.exercise.name,
                sets = e.sets.toString(), repsMin = e.repsMin.toString(), repsMax = e.repsMax.toString(),
                rest = e.restSeconds.toString(), rpe = e.targetRpe?.let { ProgramExercise.formatRpe(it) }.orEmpty(), notes = e.notes,
            ),
        )
    }

    fun onDraftChange(draft: ExerciseEditDraft) = _uiState.update { it.copy(editDraft = draft.copy(error = null)) }
    fun onDraftDismissed() = _uiState.update { it.copy(editDraft = null) }

    /** Parses the sheet; on a bad value the sheet stays open with the error. */
    fun onDraftDone() {
        val d = _uiState.value.editDraft ?: return
        val sets = d.sets.trim().toIntOrNull()
        val min = d.repsMin.trim().toIntOrNull()
        val max = d.repsMax.trim().toIntOrNull()
        val rest = d.rest.trim().toIntOrNull()
        val rpe = d.rpe.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.toDoubleOrNull()
        val error = when {
            sets == null || sets !in ProgramLimits.SETS_MIN..ProgramLimits.SETS_MAX -> "Sets must be 1–10"
            min == null || max == null || min !in 1..50 || max !in 1..50 -> "Reps must be 1–50"
            min > max -> "Min reps can't be more than max reps"
            rest == null || rest !in ProgramLimits.REST_MIN..ProgramLimits.REST_MAX -> "Rest must be 15–600 s"
            d.rpe.isNotBlank() && (rpe == null || rpe < ProgramLimits.RPE_MIN || rpe > ProgramLimits.RPE_MAX) -> "RPE must be 5–10 (or empty)"
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(editDraft = d.copy(error = error)) }
            return
        }
        editDay(d.dayPos) { day ->
            day.copy(exercises = day.exercises.mapIndexed { i, e ->
                if (i == d.exPos) e.copy(sets = sets!!, repsMin = min!!, repsMax = max!!, restSeconds = rest!!, targetRpe = rpe, notes = d.notes.trim()) else e
            })
        }
        _uiState.update { it.copy(editDraft = null) }
    }

    // ------------------------------------------------ save, preview, leave

    fun onSave() {
        val s = _uiState.value
        val errors = validateProgram(s.program)
        if (errors.isNotEmpty()) {
            val firstBadDay = errors.firstNotNullOfOrNull { it.dayIndex }?.let { it - 1 }
            _uiState.update { it.copy(errors = errors, saveError = "Fix the highlighted fields", selectedDay = firstBadDay ?: it.selectedDay) }
            return
        }
        _uiState.update { it.copy(isSaving = true, saveError = null, errors = emptyList()) }
        viewModelScope.launch {
            saveProgram(s.program).fold(
                onSuccess = { saved -> _uiState.update { it.copy(isSaving = false, program = saved, original = saved, savedMessage = "Saved") } },
                onFailure = { e ->
                    val errs = (e as? ProgramValidationException)?.errors.orEmpty()
                    _uiState.update { it.copy(isSaving = false, errors = errs, saveError = e.toProgramMessage()) }
                },
            )
        }
    }

    fun previewOf(program: Program) = volumePreview(program)

    fun onPreviewClick() = _uiState.update { it.copy(showPreview = true) }
    fun onPreviewDismissed() = _uiState.update { it.copy(showPreview = false) }

    /** Back: leaves at once when nothing changed, else asks "Discard changes?". */
    fun onBackRequest() = _uiState.update { if (it.hasUnsavedChanges) it.copy(showDiscard = true) else it.copy(exit = true) }
    fun onDiscardConfirmed() = _uiState.update { it.copy(showDiscard = false, exit = true) }
    fun onDiscardDismissed() = _uiState.update { it.copy(showDiscard = false) }
}
