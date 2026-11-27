package com.ignis.app.feature.coach.training

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.ChoiceChip
import com.ignis.app.core.designsystem.components.FilterPill
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisTextField
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.firemap.FireBody
import com.ignis.app.core.designsystem.firemap.FireBodyView
import com.ignis.app.core.designsystem.firemap.FireLegend
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.ProgramGoal
import com.ignis.app.domain.usecase.ProgramField
import com.ignis.app.domain.usecase.ProgramVolumePreviewUseCase
import com.ignis.app.feature.exercises.ExercisePicture
import com.ignis.app.ui.body.BodyThumbnail
import com.ignis.app.ui.body.Crop
import com.ignis.app.ui.body.SleekFemaleBody
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary

/** [pickedSlug] is the exercise the picker sent back (through the back stack); [onPickedConsumed] clears it. */
@Composable
fun ProgramEditorRoute(
    pickedSlug: String?,
    onPickedConsumed: () -> Unit,
    onAddExercise: () -> Unit,
    onExit: () -> Unit,
    viewModel: ProgramEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(pickedSlug) {
        if (pickedSlug != null) {
            viewModel.onExercisePickedSlug(pickedSlug)
            onPickedConsumed()
        }
    }
    LaunchedEffect(uiState.exit) { if (uiState.exit) onExit() }
    BackHandler(enabled = !uiState.exit) { viewModel.onBackRequest() }
    ProgramEditorScreen(
        uiState = uiState,
        actions = viewModel,
        onAddExercise = onAddExercise,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramEditorScreen(
    uiState: ProgramEditorUiState,
    actions: ProgramEditorViewModel,
    onAddExercise: () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions::onBackRequest) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                if (uiState.isNew) "NEW PROGRAM" else "EDIT PROGRAM",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        when {
            uiState.isLoading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EmberRed)
            }
            uiState.loadError != null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(uiState.loadError, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
                Spacer(Modifier.height(12.dp))
                OutlineGlassButton("Retry", onClick = actions::onRetryLoad, modifier = Modifier.fillMaxWidth())
            }
            else -> EditorContent(uiState, actions, onAddExercise)
        }
    }

    uiState.editDraft?.let { draft ->
        ModalBottomSheet(
            onDismissRequest = actions::onDraftDismissed,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(color = TextMuted) },
        ) {
            ExerciseEditSheet(draft, actions::onDraftChange, actions::onDraftDone)
        }
    }

    if (uiState.showPreview) {
        ModalBottomSheet(
            onDismissRequest = actions::onPreviewDismissed,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(color = TextMuted) },
        ) {
            VolumePreviewSheet(actions.previewOf(uiState.program), uiState.gender)
        }
    }

    uiState.confirmRemoveDay?.let { pos ->
        AlertDialog(
            onDismissRequest = actions::onRemoveDayDismissed,
            containerColor = SheetSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Remove Day ${pos + 1}?") },
            text = { Text("Its exercises are removed too.", color = TextSecondary) },
            confirmButton = { TextButton(onClick = actions::onRemoveDayConfirmed) { Text("Remove", color = ErrorRed) } },
            dismissButton = { TextButton(onClick = actions::onRemoveDayDismissed) { Text("Cancel", color = TextSecondary) } },
        )
    }

    if (uiState.showDiscard) {
        AlertDialog(
            onDismissRequest = actions::onDiscardDismissed,
            containerColor = SheetSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Discard changes?") },
            text = { Text("Your unsaved changes to this program will be lost.", color = TextSecondary) },
            confirmButton = { TextButton(onClick = actions::onDiscardConfirmed) { Text("Discard", color = ErrorRed) } },
            dismissButton = { TextButton(onClick = actions::onDiscardDismissed) { Text("Keep editing", color = TextSecondary) } },
        )
    }
}

@Composable
private fun EditorContent(uiState: ProgramEditorUiState, actions: ProgramEditorViewModel, onAddExercise: () -> Unit) {
    val program = uiState.program
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IgnisTextField(
            label = "Program name",
            value = program.name,
            onValueChange = actions::onNameChange,
            error = uiState.errorFor(ProgramField.NAME),
            modifier = Modifier.fillMaxWidth(),
        )
        Text("GOAL", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        ProgramGoal.entries.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { goal -> ChoiceChip(goal.label, selected = program.goal == goal, onClick = { actions.onGoalSelected(goal) }, modifier = Modifier.weight(1f)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("WEEKS", style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.weight(1f))
            OutlineGlassButton("−", onClick = { actions.onWeeksChange(-1) }, modifier = Modifier.width(56.dp))
            Text("${program.weeks}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(horizontal = 16.dp))
            OutlineGlassButton("+", onClick = { actions.onWeeksChange(1) }, modifier = Modifier.width(56.dp))
        }
        IgnisTextField(label = "Notes (optional)", value = program.notes, onValueChange = actions::onNotesChange, modifier = Modifier.fillMaxWidth())

        // Day tabs
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(program.days) { i, d ->
                val bad = uiState.errors.any { it.dayIndex == d.dayIndex }
                FilterPill(if (bad) "Day ${i + 1} !" else "Day ${i + 1}", selected = i == uiState.selectedDay, onClick = { actions.onSelectDay(i) })
            }
            if (uiState.canAddDay) {
                item { FilterPill("+ Day", selected = false, onClick = actions::onAddDay) }
            }
        }
        uiState.errorFor(ProgramField.DAYS)?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium) }

        uiState.day?.let { day ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IgnisTextField(
                    label = "Day ${uiState.selectedDay + 1} title (e.g. Push)",
                    value = day.title,
                    onValueChange = actions::onDayTitleChange,
                    modifier = Modifier.weight(1f),
                )
                if (program.days.size > 1) {
                    TextButton(onClick = { actions.onRemoveDayRequest(uiState.selectedDay) }) { Text("Remove day", color = ErrorRed) }
                }
            }
            uiState.errors.filter { it.dayIndex == day.dayIndex }.forEach { e ->
                Text(e.message, color = ErrorRed, style = MaterialTheme.typography.bodyMedium)
            }
            day.exercises.forEachIndexed { pos, pe ->
                GlassCard(
                    Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { actions.onEditExercise(pos) },
                    highlighted = uiState.errors.any { it.dayIndex == day.dayIndex && it.position == pos },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ExerciseThumb(pe.exercise, uiState.gender, uiState.thumbnails[pe.exercise.slug])
                        Column(Modifier.weight(1f)) {
                            Text(pe.exercise.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pe.summary, style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
                        }
                        Column {
                            IconButton(onClick = { actions.onMoveExercise(pos, up = true) }, enabled = pos > 0, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move up", tint = if (pos > 0) TextSecondary else TextMuted.copy(alpha = 0.3f))
                            }
                            IconButton(onClick = { actions.onMoveExercise(pos, up = false) }, enabled = pos < day.exercises.lastIndex, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move down", tint = if (pos < day.exercises.lastIndex) TextSecondary else TextMuted.copy(alpha = 0.3f))
                            }
                        }
                        IconButton(onClick = { actions.onRemoveExercise(pos) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove", tint = TextSecondary)
                        }
                    }
                }
            }
            OutlineGlassButton("+ Add exercise", onClick = onAddExercise, modifier = Modifier.fillMaxWidth())
        }

        OutlineGlassButton("Volume preview", onClick = actions::onPreviewClick, modifier = Modifier.fillMaxWidth())
        uiState.saveError?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyLarge) }
        uiState.savedMessage?.let { Text(it, color = EmberRedText, style = MaterialTheme.typography.bodyLarge) }
        GlowButton("SAVE", onClick = actions::onSave, enabled = !uiState.isSaving, loading = uiState.isSaving, modifier = Modifier.fillMaxWidth())
    }
}

/** The gender-correct picture (END frame), else the body drawing (sleek for women). */
@Composable
private fun ExerciseThumb(exercise: Exercise, gender: Gender?, thumbnail: String?) {
    val m = Modifier.size(56.dp, 48.dp).clip(RoundedCornerShape(10.dp))
    when {
        thumbnail != null -> ExercisePicture(thumbnail, contentDescription = null, modifier = m)
        gender == Gender.FEMALE -> SleekFemaleBody(exercise, m, Crop.TARGETS)
        else -> BodyThumbnail(exercise = exercise, gender = gender, cropTo = Crop.TARGETS, modifier = m)
    }
}

@Composable
private fun ExerciseEditSheet(draft: ExerciseEditDraft, onChange: (ExerciseEditDraft) -> Unit, onDone: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(draft.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IgnisTextField("Sets", draft.sets, { onChange(draft.copy(sets = it)) }, Modifier.weight(1f), keyboardType = KeyboardType.Number)
            IgnisTextField("Rest (s)", draft.rest, { onChange(draft.copy(rest = it)) }, Modifier.weight(1f), keyboardType = KeyboardType.Number)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IgnisTextField("Reps min", draft.repsMin, { onChange(draft.copy(repsMin = it)) }, Modifier.weight(1f), keyboardType = KeyboardType.Number)
            IgnisTextField("Reps max", draft.repsMax, { onChange(draft.copy(repsMax = it)) }, Modifier.weight(1f), keyboardType = KeyboardType.Number)
        }
        IgnisTextField("Target RPE (optional, 5–10)", draft.rpe, { onChange(draft.copy(rpe = it)) }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Decimal)
        IgnisTextField("Notes (optional)", draft.notes, { onChange(draft.copy(notes = it)) }, Modifier.fillMaxWidth())
        draft.error?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyLarge) }
        GlowButton("DONE", onClick = onDone, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
    }
}

/** The week's planned volume on the Fire Map, in the coach's palette and the coach's own body. */
@Composable
private fun VolumePreviewSheet(preview: ProgramVolumePreviewUseCase.Preview, gender: Gender?) {
    var view by remember { mutableStateOf(FireBodyView.FRONT) }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("WEEKLY VOLUME PREVIEW", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "Planned sets per muscle against ${ProgramVolumePreviewUseCase.DEFAULT_WEEKLY_SET_TARGET.toInt()} sets a week.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterPill("Front", selected = view == FireBodyView.FRONT, onClick = { view = FireBodyView.FRONT })
            FilterPill("Back", selected = view == FireBodyView.BACK, onClick = { view = FireBodyView.BACK })
        }
        // The body is drawn to its width: keep it at a body-like aspect inside the box so it never covers the header.
        Box(Modifier.fillMaxWidth().height(420.dp).clipToBounds(), contentAlignment = Alignment.Center) {
            FireBody(view = view, levels = preview.bodyLevels, selectedGroup = null, onGroupTap = null, modifier = Modifier.fillMaxHeight().aspectRatio(0.5f), gender = gender)
        }
        FireLegend(Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
    }
}
