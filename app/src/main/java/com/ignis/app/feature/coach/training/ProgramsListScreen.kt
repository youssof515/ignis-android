package com.ignis.app.feature.coach.training

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.ChoiceChip
import com.ignis.app.core.designsystem.components.FilterPill
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.InitialsAvatar
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.components.Pill
import com.ignis.app.domain.model.Program
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

@Composable
fun ProgramsListRoute(
    onNewProgram: () -> Unit,
    onEditProgram: (String) -> Unit,
    viewModel: ProgramsListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    ProgramsListScreen(
        uiState = uiState,
        onNewProgram = onNewProgram,
        onEdit = { p -> p.id?.let(onEditProgram) },
        onDuplicate = viewModel::onDuplicate,
        onArchive = { viewModel.onArchive(it, archived = !it.isArchived) },
        onAssign = viewModel::onAssignClick,
        onToggleArchived = viewModel::onToggleArchived,
        onRetry = viewModel::onRetry,
        onMessageShown = viewModel::onMessageShown,
        onAthleteSelected = viewModel::onAthleteSelected,
        onStartDateChange = viewModel::onStartDateChange,
        onConfirmAssign = viewModel::onConfirmAssign,
        onAssignDismissed = viewModel::onAssignDismissed,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramsListScreen(
    uiState: ProgramsListUiState,
    onNewProgram: () -> Unit,
    onEdit: (Program) -> Unit,
    onDuplicate: (Program) -> Unit,
    onArchive: (Program) -> Unit,
    onAssign: (Program) -> Unit,
    onToggleArchived: () -> Unit,
    onRetry: () -> Unit,
    onMessageShown: () -> Unit,
    onAthleteSelected: (String) -> Unit,
    onStartDateChange: (LocalDate) -> Unit,
    onConfirmAssign: () -> Unit,
    onAssignDismissed: () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(24.dp))
        Text("PROGRAMS", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterPill("Active", selected = !uiState.showArchived, onClick = { if (uiState.showArchived) onToggleArchived() })
            FilterPill("Archived", selected = uiState.showArchived, onClick = { if (!uiState.showArchived) onToggleArchived() })
        }
        Spacer(Modifier.height(12.dp))
        uiState.message?.let { msg ->
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(2_500)
                onMessageShown()
            }
            GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(msg, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.height(12.dp))
        }
        when {
            uiState.isLoading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EmberRed)
            }
            uiState.errorMessage != null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(uiState.errorMessage, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
                Spacer(Modifier.height(12.dp))
                OutlineGlassButton("Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
            }
            uiState.visible.isEmpty() && !uiState.showArchived -> GlassCard(Modifier.fillMaxWidth()) {
                Text("Create your first program", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Text("Days, exercises, sets and reps. Then assign it to an athlete.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(16.dp))
                GlowButton("+ NEW PROGRAM", onClick = onNewProgram, modifier = Modifier.fillMaxWidth())
            }
            uiState.visible.isEmpty() -> Text("No archived programs.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            else -> {
                if (!uiState.showArchived) {
                    GlowButton("+ NEW PROGRAM", onClick = onNewProgram, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                }
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(uiState.visible, key = { it.id ?: it.name }) { program ->
                        ProgramRow(program, uiState.assignedCount(program.id), onEdit, onDuplicate, onArchive, onAssign)
                    }
                }
            }
        }
    }

    uiState.assignSheet?.let { sheet ->
        ModalBottomSheet(
            onDismissRequest = onAssignDismissed,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(color = TextMuted) },
        ) {
            AssignProgramSheet(sheet, onAthleteSelected, onStartDateChange, onConfirmAssign)
        }
    }
}

@Composable
private fun ProgramRow(
    program: Program,
    assigned: Int,
    onEdit: (Program) -> Unit,
    onDuplicate: (Program) -> Unit,
    onArchive: (Program) -> Unit,
    onAssign: (Program) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    GlassCard(
        Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onEdit(program) },
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(program.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(program.goal.label)
                    Text("${program.daysPerWeek} days/week · ${program.weeks} weeks", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                Text(
                    if (assigned == 0) "Not assigned" else "Assigned to $assigned",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (assigned == 0) TextMuted else EmberRedText,
                )
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Program menu", tint = TextSecondary)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = SheetSurface) {
                    DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit(program) })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate(program) })
                    if (!program.isArchived) DropdownMenuItem(text = { Text("Assign") }, onClick = { menu = false; onAssign(program) })
                    DropdownMenuItem(text = { Text(if (program.isArchived) "Restore" else "Archive") }, onClick = { menu = false; onArchive(program) })
                }
            }
        }
    }
}

@Composable
private fun AssignProgramSheet(
    sheet: AssignSheetState,
    onAthleteSelected: (String) -> Unit,
    onStartDateChange: (LocalDate) -> Unit,
    onConfirm: () -> Unit,
) {
    val today = remember { LocalDate.now() }
    val dates = listOf(
        "Today" to today,
        "Tomorrow" to today.plusDays(1),
        "Next Monday" to today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)),
    )
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("ASSIGN “${sheet.program.name}”", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text("ATHLETE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        when {
            sheet.athletesLoading -> CircularProgressIndicator(color = EmberRed, modifier = Modifier.size(28.dp))
            sheet.athletes.isEmpty() -> Text("No linked athletes yet. Invite one from the Athletes tab.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            else -> sheet.athletes.forEach { athlete ->
                GlassCard(
                    Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { onAthleteSelected(athlete.id) },
                    highlighted = athlete.id == sheet.selectedAthleteId,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        InitialsAvatar(athlete.fullName, size = 40.dp)
                        Text(athlete.fullName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        Text("START DATE", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dates.forEach { (label, date) ->
                ChoiceChip(label, selected = sheet.startDate == date, onClick = { onStartDateChange(date) }, modifier = Modifier.weight(1f))
            }
        }
        Text(sheet.startDate.format(DateTimeFormatter.ofPattern("EEEE d MMM yyyy")), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        sheet.replacesProgramName?.let {
            Text("This replaces “$it”", style = MaterialTheme.typography.bodyLarge, color = EmberRedText)
        }
        sheet.error?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = ErrorRed) }
        GlowButton(
            "ASSIGN",
            onClick = onConfirm,
            enabled = sheet.selectedAthleteId != null && !sheet.isAssigning,
            loading = sheet.isAssigning,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }
}
