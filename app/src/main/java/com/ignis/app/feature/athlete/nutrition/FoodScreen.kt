package com.ignis.app.feature.athlete.nutrition

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.FilterPill
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisTextField
import com.ignis.app.core.designsystem.components.ListCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.domain.nutrition.RejectReason
import com.ignis.app.domain.nutrition.SyncState
import com.ignis.app.feature.athlete.nutrition.scan.ScanMessages
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_LABEL = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

internal fun parseNumber(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

/** The Food tab: day picker, kcal ring, macro bars and the four meals. */
@Composable
fun FoodRoute(
    onAddFood: (LocalDate, MealType) -> Unit,
    onScanFood: (LocalDate, MealType) -> Unit,
    viewModel: FoodViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val online by viewModel.isOnline.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    FoodScreen(state, online, viewModel, onAddFood, onScanFood)
}

@Composable
private fun FoodScreen(
    state: FoodUiState,
    online: Boolean,
    vm: FoodViewModel,
    onAddFood: (LocalDate, MealType) -> Unit,
    onScanFood: (LocalDate, MealType) -> Unit,
) {
    var editing by remember { mutableStateOf<FoodLog?>(null) }
    val ring = rememberNutritionAnimation(state)
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text("FOOD", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        DayPicker(state, vm)

        if (state.isLoading) {
            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed) }
        } else {
            state.error?.let { Text("$it · showing what is saved on this phone", style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
            SummaryCard(state, vm, ring)
            if (!online && state.canEdit) Text(ScanMessages.OFFLINE, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            state.meals.forEach { section ->
                MealCard(
                    section = section,
                    state = state,
                    onAdd = { onAddFood(state.date, section.meal) },
                    online = online,
                    onScan = { onScanFood(state.date, section.meal) },
                    onCopy = { vm.onCopyYesterday(section.meal) },
                    onOpen = { editing = it },
                    onDiscard = vm::onDelete,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    editing?.let { log ->
        EditLogDialog(
            log = log,
            canEdit = state.canEdit,
            onDismiss = { editing = null },
            onSave = { grams, meal -> vm.onEdit(log, grams, meal); editing = null },
            onDelete = { vm.onDelete(log); editing = null },
        )
    }
    CalcDialogs(state, vm)
}

@Composable
private fun DayPicker(state: FoodUiState, vm: FoodViewModel) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        IconButton(onClick = vm::onPreviousDay) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous day", tint = MaterialTheme.colorScheme.onBackground) }
        Text(
            if (state.isToday) "Today" else if (state.date == state.today.minusDays(1)) "Yesterday" else state.date.format(DAY_LABEL),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        IconButton(onClick = vm::onNextDay, enabled = state.canGoNext) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next day", tint = if (state.canGoNext) MaterialTheme.colorScheme.onBackground else TextMuted)
        }
    }
}

@Composable
private fun SummaryCard(state: FoodUiState, vm: FoodViewModel, ring: NutritionAnimation) {
    GlassCard(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { KcalRing(state.summary, ring) }
        Spacer(Modifier.height(14.dp))
        MacroBars(state.summary, ring)
        if (state.targetsKnown && state.targets == null) {
            Spacer(Modifier.height(12.dp))
            when (state.hasCoach) {
                true -> Text("Your coach hasn't set targets yet.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                false -> {
                    Text("You have no coach. Calculate targets from your profile.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                    Spacer(Modifier.height(8.dp))
                    OutlineGlassButton("Calculate my targets", onClick = vm::onCalculateMyTargets, modifier = Modifier.fillMaxWidth())
                }
                null -> Text("No targets yet.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            }
            state.calcError?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = ErrorRed) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MealCard(
    section: MealSection,
    state: FoodUiState,
    onAdd: () -> Unit,
    online: Boolean,
    onScan: () -> Unit,
    onCopy: () -> Unit,
    onOpen: (FoodLog) -> Unit,
    onDiscard: (FoodLog) -> Unit,
) {
    ListCard(Modifier.fillMaxWidth()) {
        // A FlowRow, not a Row: with big fonts the buttons move under the meal name instead of squeezing it
        // ("BREAKF / AST" at font scale 1.3 on the A12).
        FlowRow(Modifier.fillMaxWidth()) {
            Column(Modifier.align(Alignment.CenterVertically).padding(end = 8.dp)) {
                Text(section.meal.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextSecondary, softWrap = false)
                if (section.logs.isNotEmpty()) Text("${section.kcal} kcal", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            if (state.canEdit) {
                Row(
                    Modifier.weight(1f).align(Alignment.CenterVertically),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScanButton(enabled = online, onClick = onScan)
                    TextButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp)) { Text("+ Add", color = EmberRedText, style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
        section.logs.forEach { log -> LogRow(log, state.canEdit, onOpen, onDiscard) }
        if (section.logs.isEmpty() && state.canEdit && section.meal in state.copyable) {
            TextButton(onClick = onCopy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Copy yesterday's ${section.meal.label.lowercase()}", color = EmberRedText)
            }
        } else if (section.logs.isEmpty()) {
            Text("Nothing logged", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LogRow(log: FoodLog, canEdit: Boolean, onOpen: (FoodLog) -> Unit, onDiscard: (FoodLog) -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .combinedClickable(role = Role.Button, onClickLabel = "Edit", onLongClickLabel = "Edit", onClick = { onOpen(log) }, onLongClick = { onOpen(log) })
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        LogTitle(log)
        Text(log.subtitle(), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        when (log.sync) {
            SyncState.PENDING -> Text("Waiting to sync", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            SyncState.REJECTED -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (log.rejection == RejectReason.OLDER_THAN_7_DAYS) "Couldn't sync — older than 7 days" else "Couldn't sync",
                    style = MaterialTheme.typography.labelSmall,
                    color = ErrorRed,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onDiscard(log) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete", color = ErrorRed) }
            }
            SyncState.SYNCED -> Unit
        }
    }
}

@Composable
private fun EditLogDialog(log: FoodLog, canEdit: Boolean, onDismiss: () -> Unit, onSave: (Double?, MealType?) -> Unit, onDelete: () -> Unit) {
    var grams by remember { mutableStateOf(log.grams?.let { fmtG(it) }.orEmpty()) }
    var meal by remember { mutableStateOf(log.meal) }
    val gramsEditable = canEdit && log.foodId != null && log.grams != null
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SheetSurface,
        shape = RoundedCornerShape(24.dp),
        title = { Text(log.foodName, maxLines = 2) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(log.subtitle(), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                if (gramsEditable) {
                    IgnisTextField("Grams", grams, { grams = it }, keyboardType = KeyboardType.Decimal)
                }
                if (canEdit) {
                    Text("Meal", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill("Breakfast", meal == MealType.BREAKFAST, { meal = MealType.BREAKFAST })
                            FilterPill("Lunch", meal == MealType.LUNCH, { meal = MealType.LUNCH })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterPill("Dinner", meal == MealType.DINNER, { meal = MealType.DINNER })
                            FilterPill("Snacks", meal == MealType.SNACK, { meal = MealType.SNACK })
                        }
                    }
                } else {
                    Text("Logs older than 7 days can't be changed.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                }
            }
        },
        confirmButton = {
            if (canEdit) TextButton(onClick = { onSave(parseNumber(grams).takeIf { gramsEditable }, meal) }) { Text("Save", color = EmberRedText) }
            else TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) }
        },
        dismissButton = {
            Row {
                if (canEdit) TextButton(onClick = onDelete) { Text("Delete", color = ErrorRed) }
                TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
            }
        },
    )
}

@Composable
private fun CalcDialogs(state: FoodUiState, vm: FoodViewModel) {
    val calc = state.calc ?: return
    var weight by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = vm::onDismissCalc,
        containerColor = SheetSurface,
        shape = RoundedCornerShape(24.dp),
        title = { Text("Your daily targets") },
        text = {
            when (calc) {
                CalcState.Loading -> Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed) }
                CalcState.NeedsWeight -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your weight first. It is also saved as today's weigh-in.", color = TextSecondary)
                    IgnisTextField("Weight (kg)", weight, { weight = it }, keyboardType = KeyboardType.Decimal)
                    state.calcError?.let { Text(it, color = ErrorRed, style = MaterialTheme.typography.bodyMedium) }
                }
                is CalcState.Confirm -> {
                    val c = calc.calculation
                    val t = c.targets
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${t.kcal} kcal", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text("Protein ${t.proteinG} g · Carbs ${t.carbsG} g · Fat ${t.fatG} g", color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            "From ${fmtG(c.inputs.weightKg)} kg, ${fmtG(c.inputs.heightCm)} cm, ${c.inputs.ageYears} years, goal ${c.inputs.goal.serverValue.replace('_', ' ')}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            when (calc) {
                CalcState.NeedsWeight -> TextButton(onClick = { vm.onSubmitWeight(parseNumber(weight)) }) { Text("Calculate", color = EmberRedText) }
                is CalcState.Confirm -> TextButton(onClick = vm::onConfirmTargets) { Text("Save targets", color = EmberRedText) }
                CalcState.Loading -> Unit
            }
        },
        dismissButton = { TextButton(onClick = vm::onDismissCalc) { Text("Cancel", color = TextSecondary) } },
    )
}
