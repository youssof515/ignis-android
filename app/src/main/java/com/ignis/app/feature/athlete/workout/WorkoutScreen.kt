package com.ignis.app.feature.athlete.workout

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.ChoiceChip
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.ListCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.model.DraftExercise
import com.ignis.app.domain.model.DraftSet
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.usecase.SuggestNextWeightUseCase
import com.ignis.app.domain.usecase.WorkoutDraftEdits
import androidx.compose.material.icons.outlined.SelfImprovement
import com.ignis.app.feature.exercises.ExercisePicture
import com.ignis.app.ui.body.BodyThumbnail
import com.ignis.app.ui.body.Crop
import com.ignis.app.ui.body.SleekFemaleBody
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

private fun kg(v: Double) = SuggestNextWeightUseCase.kg(v)

@Composable
fun WorkoutRoute(
    pickedSlug: String?,
    onPickedConsumed: () -> Unit,
    onAddExercise: () -> Unit,
    onFinished: () -> Unit,
    viewModel: WorkoutViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(pickedSlug) {
        if (pickedSlug != null) {
            viewModel.onExercisePicked(pickedSlug)
            onPickedConsumed()
        }
    }
    LaunchedEffect(state.finishedNav) {
        if (state.finishedNav) {
            viewModel.onFinishedNavDone()
            onFinished()
        }
    }
    WorkoutScreen(state, viewModel, onAddExercise)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(state: WorkoutUiState, vm: WorkoutViewModel, onAddExercise: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        when (state.phase) {
            WorkoutPhase.LOADING -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed) }
            WorkoutPhase.ERROR -> Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp)) {
                Text(state.loadError ?: "Couldn't load. Try again", color = ErrorRed, style = MaterialTheme.typography.bodyLarge)
            }
            WorkoutPhase.START -> StartContent(state, vm)
            WorkoutPhase.RESUME_PROMPT -> ResumeContent(state, vm)
            WorkoutPhase.ACTIVE -> ActiveContent(state, vm, onAddExercise)
        }
    }

    state.finishSummary?.let { s ->
        ModalBottomSheet(
            onDismissRequest = vm::onFinishDismissed,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(color = TextMuted) },
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("FINISH WORKOUT", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                SummaryRow("Duration", "${s.durationMinutes} min")
                SummaryRow("Sets", "${s.sets}")
                SummaryRow("Volume", "${kg(Math.round(s.volumeKg).toDouble())} kg")
                if (s.prs.isNotEmpty()) {
                    Text("PERSONAL BESTS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    s.prs.forEach { Text(it, style = MaterialTheme.typography.bodyLarge, color = EmberRedText) }
                }
                if (s.restHeader != null) {
                    Text("REST", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(s.restHeader, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                    s.restLines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
                }
                GlowButton("SAVE WORKOUT", onClick = vm::onFinishConfirmed, loading = state.isSaving, enabled = !state.isSaving, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (state.confirmDiscard) {
        AlertDialog(
            onDismissRequest = vm::onDiscardDismissed,
            containerColor = SheetSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text("Discard this workout?") },
            text = { Text("The sets you logged are deleted from this phone.", color = TextSecondary) },
            confirmButton = { TextButton(onClick = vm::onDiscardConfirmed) { Text("Discard", color = ErrorRed) } },
            dismissButton = { TextButton(onClick = vm::onDiscardDismissed) { Text("Keep it", color = TextSecondary) } },
        )
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ================================================================== start / resume

@Composable
private fun StartContent(state: WorkoutUiState, vm: WorkoutViewModel) {
    val start = state.start
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("WORKOUT", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        state.message?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = EmberRedText) }
        val program = start.assigned?.program
        val today = start.todayDay
        when {
            program != null && today != null -> {
                Text("${program.name} Â· ${today.label}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                GlowButton("START WORKOUT", onClick = { vm.onStartDay(today.dayIndex) }, modifier = Modifier.fillMaxWidth())
            }
            program != null -> {
                Text(if (start.isRestDay) "Rest day" else program.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Text("Train anyway:", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                program.days.forEach { d -> OutlineGlassButton(d.label, onClick = { vm.onStartDay(d.dayIndex) }, modifier = Modifier.fillMaxWidth()) }
            }
            else -> Text("No program from your coach yet.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        }
        OutlineGlassButton("Empty workout", onClick = vm::onStartEmpty, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun ResumeContent(state: WorkoutUiState, vm: WorkoutViewModel) {
    val d = state.draft ?: return
    val time = Instant.ofEpochMilli(d.startedAtMs).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("WORKOUT", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        ListCard(Modifier.fillMaxWidth()) {
            Text("Resume workout (started $time)?", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text("${d.title} Â· ${d.doneSets} sets logged", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Spacer(Modifier.height(12.dp))
            GlowButton("RESUME", onClick = vm::onResume, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlineGlassButton("Discard", onClick = vm::onDiscardRequest, modifier = Modifier.fillMaxWidth())
        }
    }
}

// ================================================================== the workout

@Composable
private fun ActiveContent(state: WorkoutUiState, vm: WorkoutViewModel, onAddExercise: () -> Unit) {
    val d = state.draft ?: return
    // The clock state is passed down, never read here: the list does not recompose on ticks.
    val now = rememberNowMs()
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val context = LocalContext.current
    var go by remember { mutableStateOf(false) }

    // The rest ends: one short vibration (not in silent mode), "Go" for ~600 ms, close, scroll to the next set.
    val restEnd = d.restEndsAtMs
    LaunchedEffect(restEnd) {
        if (restEnd == null) return@LaunchedEffect
        val wait = restEnd - System.currentTimeMillis()
        if (wait > 0) {
            delay(wait)
            vibrateIfAllowed(context)
            go = true
            delay(600)
            go = false
        }
        vm.onRestFinished(restEnd)
    }
    LaunchedEffect(state.scrollToExercise) {
        state.scrollToExercise?.let {
            listState.animateScrollToItem(it)
            vm.onScrolled()
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Top bar: timer, day title, Finish
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    WorkoutClock(d.startedAtMs, now)
                    Text(d.title, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                TextButton(onClick = vm::onDiscardRequest, modifier = Modifier.heightIn(min = 48.dp)) { Text("Discard", color = TextMuted) }
                GlowButton("FINISH", onClick = vm::onFinishRequest, modifier = Modifier.width(120.dp))
            }
            state.message?.let { Text(it, color = EmberRedText, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp)) }

            LazyColumn(
                Modifier.weight(1f),
                state = listState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(d.exercises, key = { i, e -> "${e.exerciseId}-$i" }, contentType = { _, _ -> "exercise" }) { ex, e ->
                    ExerciseBlock(ex, e, state, vm)
                }
                item(contentType = "add") {
                    OutlineGlassButton("+ Add exercise", onClick = onAddExercise, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        // âœ“ Done does not start the timer: the athlete does, with this button (hidden by any edit, a new Done, or the last set)
        val offered = WorkoutDraftEdits.offeredRestSeconds(d)
        if (offered != null) {
            GlowButton(
                "Start rest Â· " + WorkoutDraftEdits.formatRest(offered * 1000L),
                onClick = vm::onStartRest,
                leadingIcon = androidx.compose.material.icons.Icons.Outlined.SelfImprovement,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 96.dp).fillMaxWidth().heightIn(min = 56.dp),
            )
        }
        if (restEnd != null && d.restMinimized) {
            RestPill(restEnd, now, onOpen = vm::onReopenRest, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
        }
        if (restEnd != null && !d.restMinimized) {
            RestScreen(d, now, go, onMinus = vm::onRemoveRest, onPlus = vm::onAddRest, onSkip = vm::onSkipRest, onMinimize = vm::onMinimizeRest)
        }
    }
}
@Composable
private fun ExerciseBlock(ex: Int, e: DraftExercise, state: WorkoutUiState, vm: WorkoutViewModel) {
    RecomposeCounter("exercise $ex")
    ListCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val m = Modifier.size(64.dp, 54.dp)
            val thumb = state.thumbnails[e.slug]
            val exercise = state.exercises[e.slug]
            when {
                thumb != null -> ExercisePicture(thumb, null, m, listSize = androidx.compose.ui.unit.DpSize(64.dp, 54.dp), cornerRadius = 10.dp)
                exercise != null && state.gender == Gender.FEMALE -> SleekFemaleBody(exercise, m.clip(RoundedCornerShape(10.dp)), Crop.TARGETS)
                exercise != null -> BodyThumbnail(exercise, m.clip(RoundedCornerShape(10.dp)), Crop.TARGETS, state.gender)
                else -> Box(m.background(GlassSurface, RoundedCornerShape(10.dp)))
            }
            Column(Modifier.weight(1f)) {
                Text(e.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(e.target, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            TextButton(onClick = { vm.onSkip(ex, !e.skipped) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (e.skipped) "Undo skip" else "Skip", color = TextMuted)
            }
        }
        state.last[e.exerciseId]?.firstOrNull()?.let { Text(it.label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
        state.suggestions[e.exerciseId]?.let { s ->
            Text("Suggested ${kg(s.weightKg)} kg Â· ${s.reason}", style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
        }
        if (e.skipped) {
            Text("Skipped", style = MaterialTheme.typography.bodyLarge, color = TextMuted, modifier = Modifier.padding(top = 8.dp))
            return@ListCard
        }
        e.sets.forEachIndexed { i, s ->
            Spacer(Modifier.height(10.dp))
            SetRow(ex, i, s, e.sets.size > 1, vm)
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { vm.onAddSet(ex) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("+ Add set", color = EmberRedText) }
    }
}

/**
 * One set, three rows, so nothing wraps at font scale 1.3:
 * [weight stepper Â· reps stepper] / [set number Â· RPE 7â€“10 Â· âœ“] / [Bodyweight (when blank) Â· Failed Â· remove Ã—].
 */
@Composable
private fun SetRow(ex: Int, i: Int, s: DraftSet, canRemove: Boolean, vm: WorkoutViewModel) {
    var typing by remember { mutableStateOf(false) }
    val doneColor = if (s.done) EmberRedText else MaterialTheme.colorScheme.onSurface
    // A blank weight can't be logged: Done stays disabled until a weight (or Bodyweight) is set.
    val canLog = s.done || s.weightKg != null
    Column(
        Modifier.fillMaxWidth().background(if (s.done) EmberRed.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(12.dp)).padding(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Stepper(
                number = s.weightKg?.let { kg(it) } ?: "\u2014",
                unit = "kg",
                onMinus = { vm.onWeightStep(ex, i, -2.5) },
                onPlus = { vm.onWeightStep(ex, i, 2.5) },
                onValueTap = { typing = true },
                what = "weight, set ${i + 1}",
                modifier = Modifier.weight(1.25f),
            )
            Stepper(
                number = "${s.reps}",
                unit = "reps",
                onMinus = { vm.onRepsStep(ex, i, -1) },
                onPlus = { vm.onRepsStep(ex, i, 1) },
                onValueTap = null,
                what = "reps, set ${i + 1}",
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "${i + 1}",
                style = MaterialTheme.typography.titleMedium,
                color = doneColor,
                modifier = Modifier.width(28.dp).semantics { contentDescription = "Set ${i + 1}" },
            )
            listOf(7.0, 8.0, 9.0, 10.0).forEach { r ->
                ChoiceChip(
                    kg(r),
                    selected = s.rpe == r,
                    onClick = { vm.onRpe(ex, i, if (s.rpe == r) null else r) },
                    modifier = Modifier.weight(1f).semantics { contentDescription = "RPE ${kg(r)}, set ${i + 1}" },
                )
            }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (s.done) EmberRed else GlassSurface)
                    .clickable(enabled = canLog, role = Role.Button, onClickLabel = if (s.done) "Undo set ${i + 1}" else "Done, set ${i + 1}") {
                        if (s.done) vm.onUndo(ex, i) else vm.onDone(ex, i)
                    }
                    .semantics {
                        contentDescription = when {
                            s.done -> "Set ${i + 1} done. Tap to undo"
                            canLog -> "Mark set ${i + 1} done"
                            else -> "Set ${i + 1}: enter a weight first"
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = if (s.done) MaterialTheme.colorScheme.onPrimary else if (canLog) TextSecondary else TextMuted.copy(alpha = 0.35f))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (s.weightKg == null && !s.done) {
                TextButton(onClick = { vm.onBodyweight(ex, i) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Bodyweight", color = EmberRedText, maxLines = 1, softWrap = false)
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = { vm.onFailedToggle(ex, i, !s.failed) },
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = if (s.failed) "Set ${i + 1} failed. Tap to clear" else "Mark set ${i + 1} failed" },
            ) {
                Text(if (s.failed) "\u2717 Failed" else "Failed?", color = if (s.failed) ErrorRed else TextMuted, maxLines = 1, softWrap = false)
            }
            if (canRemove) {
                IconButton(onClick = { vm.onRemoveSet(ex, i) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove set ${i + 1}", tint = TextMuted)
                }
            }
        }
    }
    if (typing) {
        WeightDialog(s.weightKg, onDone = { text -> vm.onWeightTyped(ex, i, text); typing = false }, onDismiss = { typing = false })
    }
}
/** âˆ’ value + with 48 dp buttons. The value is the number with its unit under it, so it fits at font scale 1.3. */
@Composable
private fun Stepper(number: String, unit: String, onMinus: () -> Unit, onPlus: () -> Unit, onValueTap: (() -> Unit)?, what: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onMinus, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Remove, contentDescription = "Less $what", tint = MaterialTheme.colorScheme.onSurface)
        }
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .then(if (onValueTap != null) Modifier.clickable(onClickLabel = "Type $what", role = Role.Button, onClick = onValueTap) else Modifier)
                .semantics(mergeDescendants = true) { contentDescription = "$number $unit" },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(number, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
            Text(unit, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, softWrap = false)
        }
        IconButton(onClick = onPlus, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.Add, contentDescription = "More $what", tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}
@Composable
private fun WeightDialog(current: Double?, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(current?.let { kg(it) }.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetSurface,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Weight (kg)") },
        text = {
            OutlinedTextField(text, { text = it }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        },
        confirmButton = { TextButton(onClick = { onDone(text) }) { Text("OK", color = EmberRedText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } },
    )
}

/**
 * The time now, ticking once a second ONLY while this screen is at least STARTED (visible): no work, no battery,
 * while the app is in the background. Only the composables that read it recompose (clock, rest bar), not the rows.
 */
@Composable
internal fun rememberNowMs(): androidx.compose.runtime.State<Long> {
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    return androidx.compose.runtime.produceState(System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(1_000 - System.currentTimeMillis() % 1_000)
            }
        }
    }
}

@Composable
private fun WorkoutClock(startedAtMs: Long, now: androidx.compose.runtime.State<Long>) {
    val elapsed = ((now.value - startedAtMs) / 1000).coerceAtLeast(0)
    Text(
        "%d:%02d".format(elapsed / 60, elapsed % 60),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { contentDescription = "Workout time ${elapsed / 60} minutes" },
    )
}

/** Debug only (adb shell setprop debug.ignis.perf countrecompose): logs "RECOMPOSE <name>: n" on every recomposition. */
@Composable
private fun RecomposeCounter(name: String) {
    if (!com.ignis.app.core.common.PerfSwitches.off("countrecompose")) return
    val count = remember { intArrayOf(0) }
    androidx.compose.runtime.SideEffect {
        count[0]++
        com.ignis.app.core.common.debugLog { "RECOMPOSE $name: ${count[0]}" }
    }
}

private fun vibrateIfAllowed(context: Context) {
    val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    if (audio?.ringerMode == AudioManager.RINGER_MODE_SILENT) return
    val vibrator = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    runCatching { vibrator?.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE)) }
}
