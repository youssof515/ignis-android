package com.ignis.app.feature.coach.training

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.components.Pill
import com.ignis.app.domain.model.AssignedProgram
import com.ignis.app.domain.model.ProgramAssignment
import com.ignis.app.domain.usecase.EndAssignmentUseCase
import com.ignis.app.domain.usecase.GetAssignedProgramUseCase
import com.ignis.app.domain.usecase.GetMyActiveAssignmentsUseCase
import com.ignis.app.domain.usecase.GetProgramUseCase
import com.ignis.app.domain.usecase.ProgramSchedule
import com.ignis.app.domain.usecase.ProgramToday
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.TextSecondary
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// =====================================================================================
// Athlete: "My program" on Today (read-only)
// =====================================================================================

data class MyProgramUiState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val assigned: AssignedProgram? = null,
    val today: ProgramToday? = null,
)

@HiltViewModel
class MyProgramViewModel @Inject constructor(
    private val getAssigned: GetAssignedProgramUseCase,
    private val clock: Clock,
) : ViewModel() {
    private val _uiState = MutableStateFlow(MyProgramUiState())
    val uiState: StateFlow<MyProgramUiState> = _uiState.asStateFlow()

    fun onScreenShown() {
        viewModelScope.launch {
            getAssigned().fold(
                onSuccess = { a ->
                    val today = a?.let { ProgramSchedule.today(it.program, it.assignment.startDate, LocalDate.now(clock)) }
                    _uiState.update { MyProgramUiState(isLoading = false, assigned = a, today = today) }
                },
                onFailure = { e -> _uiState.update { it.copy(isLoading = false, error = e.toProgramMessage()) } },
            )
        }
    }
}

@Composable
fun MyProgramCardRoute(onOpenExercise: (String) -> Unit, viewModel: MyProgramViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    MyProgramCard(uiState, onOpenExercise)
}

@Composable
fun MyProgramCard(uiState: MyProgramUiState, onOpenExercise: (String) -> Unit) {
    if (uiState.isLoading) return
    GlassCard(Modifier.fillMaxWidth()) {
        Text("MY PROGRAM", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        val assigned = uiState.assigned
        when {
            uiState.error != null -> Text(uiState.error, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
            assigned == null -> Text("Your coach hasn't assigned a program yet.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            else -> {
                val program = assigned.program
                Text(program.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text("by ${assigned.coachName.ifBlank { "your coach" }}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                when (val today = uiState.today) {
                    ProgramToday.NotStarted -> Text(
                        "Starts ${assigned.assignment.startDate.format(DateTimeFormatter.ofPattern("EEEE d MMM"))}",
                        style = MaterialTheme.typography.bodyLarge, color = EmberRedText,
                    )
                    ProgramToday.Finished -> Text("Program finished. Ask your coach for the next one.", style = MaterialTheme.typography.bodyLarge, color = EmberRedText)
                    is ProgramToday.Rest -> {
                        Text("Week ${today.week} of ${program.weeks}", style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
                        Text("Today: rest day", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    is ProgramToday.Training -> {
                        Text("Week ${today.week} of ${program.weeks}", style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
                        Text("Today: ${today.day.label}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(6.dp))
                        today.day.exercises.forEach { pe ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onOpenExercise(pe.exercise.slug) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(pe.exercise.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                Text(pe.summary, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                    null -> Unit
                }
            }
        }
    }
}

// =====================================================================================
// Coach: the athlete's active program on the athlete detail screen
// =====================================================================================

data class AthleteProgramUiState(
    val isLoading: Boolean = true,
    val assignment: ProgramAssignment? = null,
    val programName: String? = null,
    val isEnding: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class AthleteProgramViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getAssignments: GetMyActiveAssignmentsUseCase,
    private val getProgram: GetProgramUseCase,
    private val endAssignment: EndAssignmentUseCase,
) : ViewModel() {
    private val athleteId: String = savedStateHandle["athleteId"] ?: ""
    private val _uiState = MutableStateFlow(AthleteProgramUiState())
    val uiState: StateFlow<AthleteProgramUiState> = _uiState.asStateFlow()

    fun onScreenShown() {
        viewModelScope.launch {
            val assignment = getAssignments().getOrNull()?.firstOrNull { it.athleteId == athleteId }
            val name = assignment?.let { getProgram(it.programId).getOrNull()?.name }
            _uiState.update { AthleteProgramUiState(isLoading = false, assignment = assignment, programName = name) }
        }
    }

    fun onEndProgram() {
        val id = _uiState.value.assignment?.id ?: return
        _uiState.update { it.copy(isEnding = true, error = null) }
        viewModelScope.launch {
            endAssignment(id).fold(
                onSuccess = { _uiState.update { AthleteProgramUiState(isLoading = false) } },
                onFailure = { e -> _uiState.update { it.copy(isEnding = false, error = e.toProgramMessage()) } },
            )
        }
    }
}

@Composable
fun AthleteProgramCardRoute(viewModel: AthleteProgramViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    if (uiState.isLoading) return
    GlassCard(Modifier.fillMaxWidth()) {
        Text("PROGRAM", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(Modifier.height(6.dp))
        val a = uiState.assignment
        if (a == null) {
            Text("No active program. Assign one from the Training tab.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(uiState.programName ?: "Program", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Pill("Active")
            }
            Text("Since ${a.startDate.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            uiState.error?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium) }
            Spacer(Modifier.height(10.dp))
            OutlineGlassButton(if (uiState.isEnding) "Ending…" else "End program", onClick = { if (!uiState.isEnding) viewModel.onEndProgram() }, modifier = Modifier.fillMaxWidth())
        }
    }
}
