package com.ignis.app.feature.athlete.progress

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.ChoiceChip
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.progress.TrendRange
import com.ignis.app.feature.exercises.BackButton
import com.ignis.app.ui.theme.AccentLight
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary

/** The athlete's own Progress page (opened from the Fire Map). */
@Composable
fun ProgressRoute(onBack: () -> Unit, viewModel: ProgressViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BackButton(onBack)
        Text("PROGRESS", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        ProgressContent(state, viewModel)
        Spacer(Modifier.height(24.dp))
    }
}

/** The coach's "Progress" tab on the athlete detail screen: the same content, read-only (it lives inside the screen's own scroll). */
@Composable
fun CoachProgressTab(viewModel: ProgressViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ProgressContent(state, viewModel)
    }
}

@Composable
private fun ProgressContent(state: ProgressUiState, vm: ProgressViewModel) {
    if (state.isLoading) {
        Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed) }
        return
    }
    state.error?.let { message ->
        GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
            Text(message, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
            Spacer(Modifier.height(12.dp))
            OutlineGlassButton("Retry", onClick = vm::load, modifier = Modifier.fillMaxWidth())
        }
    }
    StreakAndGridCard(state)
    WeeklyVolumeCard(state)
    RecordsCard(state, vm)
    BodyWeightCard(state.weight)
}

// ------------------------------------------------------------------ streak + consistency

@Composable
private fun StreakAndGridCard(state: ProgressUiState) {
    GlassCard(Modifier.fillMaxWidth()) {
        val streak = state.streak
        Text(
            when {
                streak == null -> "CONSISTENCY"
                streak == 0 -> "NO STREAK YET"
                else -> "🔥 $streak-WEEK STREAK"
            },
            style = MaterialTheme.typography.titleMedium,
            color = if ((streak ?: 0) > 0) EmberRedText else TextSecondary,
        )
        Text(
            if (streak == 0) "Train once this week to start one." else "Weeks in a row with at least one workout.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        if (state.grid.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                    Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = TextMuted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            ConsistencyGrid(state.grid, state.gridDescription)
            Text("Last ${state.grid.size} weeks · this week at the bottom", style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}

// ------------------------------------------------------------------ weekly volume

@Composable
private fun WeeklyVolumeCard(state: ProgressUiState) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("WEEKLY VOLUME", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        val bars = state.weekBars
        if (bars == null) {
            Spacer(Modifier.height(6.dp))
            Text("No workouts in the last ${ProgressViewModel.BAR_WEEKS} weeks. Your volume shows up here after your first one.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@GlassCard
        }
        Spacer(Modifier.height(4.dp))
        Text(state.thisWeek ?: "Nothing yet this week", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(12.dp))
        BarChart(bars)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            bars.labels.forEach { label ->
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = TextMuted, maxLines = 1, softWrap = false)
            }
        }
    }
}

// ------------------------------------------------------------------ records + trend

@Composable
private fun RecordsCard(state: ProgressUiState, vm: ProgressViewModel) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("PERSONAL RECORDS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        if (state.prs.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Records show up after the first workout. Failed sets never count.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@GlassCard
        }
        Spacer(Modifier.height(4.dp))
        state.prs.forEach { pr ->
            val open = state.trend?.exerciseId == pr.exerciseId
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { vm.onSelectExercise(pr.exerciseId) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(pr.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        if (pr.detail.isNotBlank()) Text(pr.detail, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    if (pr.isNew) {
                        Text(
                            "NEW",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmberRedText,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(EmberRed.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                        Spacer(Modifier.padding(horizontal = 4.dp))
                    }
                    Text(pr.headline, style = MaterialTheme.typography.titleMedium, color = EmberRedText)
                }
                if (open) TrendPanel(state.trend, vm)
            }
        }
    }
}

@Composable
private fun TrendPanel(trend: ExerciseTrend?, vm: ProgressViewModel) {
    if (trend == null) return
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrendRange.entries.forEach { r -> ChoiceChip(r.label, selected = r == trend.range, onClick = { vm.onRange(r) }) }
        }
        Spacer(Modifier.height(10.dp))
        when {
            trend.isLoading -> Box(Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed, modifier = Modifier.size(28.dp)) }
            trend.error != null -> Text(trend.error, style = MaterialTheme.typography.bodyMedium, color = ErrorRed)
            trend.chart == null -> Text("No sets for this exercise in the last ${trend.range.label}.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            else -> {
                val chart = trend.chart
                Legend()
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${chart.maxLabel} kg", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text("${chart.minLabel} kg", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                TrendChart(chart, trend.selected, onSelect = vm::onSelectPoint)
                trend.selected?.let { i ->
                    chart.infos.getOrNull(i)?.let { info ->
                        Text(
                            (if (i == chart.prIndex) "🏆 " else "") + info.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = EmberRedText,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                } ?: Text(
                    if (chart.prIndex != null) "Tap a workout for details · 🏆 marks the record" else "Tap a workout for details",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
                // The text alternative to the chart: every session, newest first.
                Spacer(Modifier.height(10.dp))
                Text("HISTORY", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                chart.infos.asReversed().forEachIndexed { reversed, info ->
                    val index = chart.infos.lastIndex - reversed
                    Text(
                        (if (index == chart.prIndex) "🏆 " else "") + info.historyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LegendItem("Est. 1RM", EmberRed, 10.dp)
        LegendItem("Top weight", AccentLight.copy(alpha = 0.8f), 6.dp)
        LegendItem("Record", Color(0xFFFFC857), 10.dp)
    }
}

@Composable
private fun LegendItem(label: String, color: Color, dot: androidx.compose.ui.unit.Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(dot).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

// ------------------------------------------------------------------ body weight

@Composable
private fun BodyWeightCard(card: WeightCard?) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("BODY WEIGHT · ${ProgressViewModel.WEIGHT_DAYS} DAYS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        if (card == null) {
            Spacer(Modifier.height(6.dp))
            Text("No weight logged yet.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@GlassCard
        }
        Spacer(Modifier.height(4.dp))
        Text(card.latest, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(card.subtitle, style = MaterialTheme.typography.bodyMedium, color = EmberRedText)
        card.line?.let { line ->
            Spacer(Modifier.height(12.dp))
            LineChart(line)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(line.firstLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${line.minLabel}–${line.maxLabel} kg", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(line.lastLabel, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
    }
}
