package com.ignis.app.feature.coach.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramAssignment
import com.ignis.app.domain.usecase.ArchiveProgramUseCase
import com.ignis.app.domain.usecase.AssignProgramUseCase
import com.ignis.app.domain.usecase.DuplicateProgramUseCase
import com.ignis.app.domain.usecase.GetMyActiveAssignmentsUseCase
import com.ignis.app.domain.usecase.GetMyAthletesUseCase
import com.ignis.app.domain.usecase.GetMyProgramsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AssignSheetState(
    val program: Program,
    val athletes: List<LinkedPerson> = emptyList(),
    val athletesLoading: Boolean = true,
    val selectedAthleteId: String? = null,
    val startDate: LocalDate,
    val isAssigning: Boolean = false,
    val error: String? = null,
    /** The program this athlete follows now, which the new one replaces. */
    val replacesProgramName: String? = null,
)

data class ProgramsListUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val programs: List<Program> = emptyList(),
    val activeAssignments: List<ProgramAssignment> = emptyList(),
    val showArchived: Boolean = false,
    val assignSheet: AssignSheetState? = null,
    /** One-off message ("Assigned to Sam", "Archived"). */
    val message: String? = null,
) {
    val visible: List<Program> get() = programs.filter { it.isArchived == showArchived }
    val hasArchived: Boolean get() = programs.any { it.isArchived }
    fun assignedCount(programId: String?): Int = activeAssignments.count { it.programId == programId }
}

@HiltViewModel
class ProgramsListViewModel @Inject constructor(
    private val getPrograms: GetMyProgramsUseCase,
    private val getAssignments: GetMyActiveAssignmentsUseCase,
    private val duplicateProgram: DuplicateProgramUseCase,
    private val archiveProgram: ArchiveProgramUseCase,
    private val assignProgram: AssignProgramUseCase,
    private val getAthletes: GetMyAthletesUseCase,
    private val clock: Clock,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProgramsListUiState())
    val uiState: StateFlow<ProgramsListUiState> = _uiState.asStateFlow()

    fun onScreenShown() = load()

    fun onRetry() {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        load()
    }

    private fun load() {
        viewModelScope.launch {
            val programs = getPrograms()
            val assignments = getAssignments().getOrDefault(emptyList())
            _uiState.update { s ->
                programs.fold(
                    onSuccess = { s.copy(isLoading = false, errorMessage = null, programs = it, activeAssignments = assignments) },
                    onFailure = { e -> s.copy(isLoading = false, errorMessage = e.toProgramMessage()) },
                )
            }
        }
    }

    fun onToggleArchived() = _uiState.update { it.copy(showArchived = !it.showArchived) }

    fun onDuplicate(program: Program) {
        val id = program.id ?: return
        viewModelScope.launch {
            duplicateProgram(id).fold(
                onSuccess = { copy -> _uiState.update { it.copy(message = "Duplicated as \"${copy.name}\"") }; load() },
                onFailure = { e -> _uiState.update { it.copy(message = e.toProgramMessage()) } },
            )
        }
    }

    fun onArchive(program: Program, archived: Boolean = true) {
        val id = program.id ?: return
        viewModelScope.launch {
            archiveProgram(id, archived).fold(
                onSuccess = { _uiState.update { it.copy(message = if (archived) "Archived" else "Restored") }; load() },
                onFailure = { e -> _uiState.update { it.copy(message = e.toProgramMessage()) } },
            )
        }
    }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    // ------------------------------------------------ assign sheet

    fun onAssignClick(program: Program) {
        _uiState.update { it.copy(assignSheet = AssignSheetState(program = program, startDate = LocalDate.now(clock))) }
        viewModelScope.launch {
            val athletes = getAthletes().getOrDefault(emptyList())
            _uiState.update { s -> s.copy(assignSheet = s.assignSheet?.copy(athletes = athletes, athletesLoading = false)) }
        }
    }

    fun onAthleteSelected(athleteId: String) = _uiState.update { s ->
        val sheet = s.assignSheet ?: return@update s
        val current = s.activeAssignments.firstOrNull { it.athleteId == athleteId && it.programId != sheet.program.id }
        val currentName = current?.let { a -> s.programs.firstOrNull { it.id == a.programId }?.name ?: "their current program" }
        s.copy(assignSheet = sheet.copy(selectedAthleteId = athleteId, replacesProgramName = currentName, error = null))
    }

    fun onStartDateChange(date: LocalDate) = _uiState.update { s -> s.copy(assignSheet = s.assignSheet?.copy(startDate = date)) }

    fun onAssignDismissed() = _uiState.update { it.copy(assignSheet = null) }

    fun onConfirmAssign() {
        val sheet = _uiState.value.assignSheet ?: return
        val programId = sheet.program.id ?: return
        val athleteId = sheet.selectedAthleteId ?: return
        _uiState.update { it.copy(assignSheet = sheet.copy(isAssigning = true, error = null)) }
        viewModelScope.launch {
            assignProgram(programId, athleteId, sheet.startDate).fold(
                onSuccess = {
                    val name = sheet.athletes.firstOrNull { it.id == athleteId }?.fullName ?: "athlete"
                    _uiState.update { s -> s.copy(assignSheet = null, message = "Assigned to $name") }
                    load()
                },
                onFailure = { e -> _uiState.update { s -> s.copy(assignSheet = s.assignSheet?.copy(isAssigning = false, error = e.toProgramMessage())) } },
            )
        }
    }
}
