package com.ignis.app.feature.coach.nutrition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.IgnisTextField
import com.ignis.app.core.designsystem.components.ListCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.feature.athlete.nutrition.fmtG
import com.ignis.app.feature.athlete.nutrition.fmtKcal
import com.ignis.app.feature.athlete.nutrition.parseNumber
import com.ignis.app.feature.athlete.nutrition.subtitle
import com.ignis.app.ui.theme.AccentLight
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.GlassBorderSoft
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary

/** The coach's Nutrition tab (lives inside the athlete detail screen's own scroll). Everything but the targets is read-only. */
@Composable
fun CoachNutritionTab(viewModel: CoachNutritionViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (state.isLoading) {
            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed) }
            return@Column
        }
        state.error?.let { message ->
            GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(message, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
                Spacer(Modifier.height(12.dp))
                OutlineGlassButton("Retry", onClick = viewModel::load, modifier = Modifier.fillMaxWidth())
            }
        }
        TargetsCard(state, viewModel)
        AdherenceCard(state)
        TodayCard(state)
    }
}

@Composable
private fun TargetsCard(state: CoachNutritionUiState, vm: CoachNutritionViewModel) {
    var weight by remember { mutableStateOf("") }
    GlassCard(Modifier.fillMaxWidth()) {
        Text("DAILY TARGETS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text(
            state.saved?.let { "Set: ${it.kcal} kcal · P ${it.proteinG} · C ${it.carbsG} · F ${it.fatG}${if (it.auto) " (auto)" else ""}" } ?: "No targets set yet",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(10.dp))
        OutlineGlassButton("Auto-calculate", onClick = { vm.onAutoCalculate(null) }, modifier = Modifier.fillMaxWidth())
        if (state.isCalculating) Text("Calculating…", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        state.calcMessage?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
        if (state.calcNeedsWeight) {
            IgnisTextField("Weight (kg)", weight, { weight = it }, keyboardType = KeyboardType.Decimal, modifier = Modifier.fillMaxWidth())
            OutlineGlassButton("Calculate with this weight", onClick = { vm.onAutoCalculate(parseNumber(weight)) }, modifier = Modifier.fillMaxWidth())
        }
        state.calculation?.let { c ->
            val i = c.inputs
            Spacer(Modifier.height(6.dp))
            Text(
                "Inputs: ${fmtG(i.weightKg)} kg · ${fmtG(i.heightCm)} cm · ${i.ageYears} y · ${i.sex.serverValue} · ${i.activity.serverValue.replace('_', ' ')} · ${i.goal.serverValue.replace('_', ' ')}\n" +
                    "BMR ${fmtKcal(c.bmr)} · TDEE ${fmtKcal(c.tdee)}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IgnisTextField("kcal", state.kcal, { vm.onFieldChange(kcal = it) }, keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
            IgnisTextField("Protein g", state.protein, { vm.onFieldChange(protein = it) }, keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IgnisTextField("Carbs g", state.carbs, { vm.onFieldChange(carbs = it) }, keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
            IgnisTextField("Fat g", state.fat, { vm.onFieldChange(fat = it) }, keyboardType = KeyboardType.Number, modifier = Modifier.weight(1f))
        }
        state.saveMessage?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = if (it == "Saved") EmberRedText else ErrorRed)
        }
        Spacer(Modifier.height(10.dp))
        GlowButton("Save targets", onClick = vm::onSave, enabled = !state.isSaving, loading = state.isSaving, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun AdherenceCard(state: CoachNutritionUiState) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("LAST 7 DAYS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        val a = state.adherence
        if (a == null || a.loggedDays == 0) {
            Spacer(Modifier.height(6.dp))
            Text("Nothing logged in the last 7 days.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@GlassCard
        }
        Text(
            if (a.targets != null) "Protein hit ${a.proteinHitDays}/7 days" else "No targets set",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text("Average ${a.averageKcal} kcal on ${a.loggedDays} logged days", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        state.bars?.let { AdherenceChart(it) }
    }
}

/** Seven bars and a dashed target line, drawn from the ready 0..1 values. */
@Composable
private fun AdherenceChart(bars: AdherenceBars) {
    val bar = AccentLight
    val line = EmberRed
    val track = GlassBorderSoft
    Spacer(Modifier.height(10.dp))
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = bars.description }) {
        val gap = 10.dp.toPx()
        val w = (size.width - gap * (bars.bars.size - 1)) / bars.bars.size
        bars.bars.forEachIndexed { i, v ->
            val x = i * (w + gap)
            drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(6.dp.toPx()))
            if (v > 0f) drawRoundRect(bar, Offset(x, size.height * (1f - v)), Size(w, size.height * v), CornerRadius(6.dp.toPx()))
        }
        bars.targetLine?.let { t ->
            val y = size.height * (1f - t)
            drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        bars.labels.forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = TextMuted) }
    }
    if (bars.targetLine != null) Text("Dashed line = calorie target", style = MaterialTheme.typography.labelSmall, color = TextMuted)
}

@Composable
private fun TodayCard(state: CoachNutritionUiState) {
    ListCard(Modifier.fillMaxWidth()) {
        Text("TODAY'S LOG", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        if (state.todayLogs.isEmpty()) {
            Text("Nothing logged today.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@ListCard
        }
        MealType.entries.forEach { meal ->
            val logs = state.todayLogs.filter { it.meal == meal }
            if (logs.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(meal.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                logs.forEach { log ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(log.foodName, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                        Text(log.subtitle(), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }
        }
    }
}

