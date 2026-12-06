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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.domain.progress.ProgressMath
import com.ignis.app.domain.progress.WeekVolume
import com.ignis.app.feature.exercises.BackButton
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val DAY = DateTimeFormatter.ofPattern("d MMM")

@Composable
fun ProgressRoute(onBack: () -> Unit, viewModel: ProgressViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load() }
    ProgressScreen(state, onBack, onRetry = viewModel::load, onSelectExercise = viewModel::onSelectExercise)
}

@Composable
fun ProgressScreen(
    state: ProgressUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectExercise: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BackButton(onBack)
        Text("PROGRESS", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        when {
            state.isLoading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed) }
            else -> {
                state.error?.let { message ->
                    GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                        Text(message, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
                        Spacer(Modifier.height(12.dp))
                        OutlineGlassButton("Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
                    }
                }
                WeeklyVolumeCard(state.weeks)
                RecordsCard(state, onSelectExercise)
                BodyWeightCard(state.weights)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ------------------------------------------------------------------ weekly volume

@Composable
private fun WeeklyVolumeCard(weeks: List<WeekVolume>) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("WEEKLY VOLUME", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        val now = ProgressMath.thisWeek(weeks)
        if (weeks.isEmpty() || weeks.all { it.sets == 0 }) {
            Spacer(Modifier.height(6.dp))
            Text("No workouts in the last ${ProgressViewModel.WEEKS} weeks. Your volume shows up here after your first one.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@GlassCard
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "${ProgressMath.volume(now?.volumeKg ?: 0.0)} kg this week",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "${now?.sessions ?: 0} workouts · ${now?.sets ?: 0} sets",
            style = MaterialTheme.typography.bodyMedium,
            color = EmberRedText,
        )
        Spacer(Modifier.height(12.dp))
        BarChart(
            values = weeks.map { it.volumeKg },
            max = ProgressMath.maxVolume(weeks),
            description = "Weekly volume, last ${weeks.size} weeks. This week ${ProgressMath.volume(now?.volumeKg ?: 0.0)} kilograms.",
        )
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            weeks.forEachIndexed { i, w ->
                Text(
                    if (i % 2 == weeks.lastIndex % 2) w.weekStart.format(DAY) else "",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ records + trend

@Composable
private fun RecordsCard(state: ProgressUiState, onSelect: (String) -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("PERSONAL RECORDS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        if (state.prs.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Your records show up after your first workout. Failed sets never count.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@GlassCard
        }
        Spacer(Modifier.height(4.dp))
        state.prs.forEach { pr ->
            val open = state.trend?.exerciseId == pr.exerciseId
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onSelect(pr.exerciseId) }
                    .padding(vertical = 8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                if (open) TrendPanel(state.trend)
            }
        }
    }
}

@Composable
private fun TrendPanel(trend: ExerciseTrend?) {
    if (trend == null) return
    Spacer(Modifier.height(10.dp))
    when {
        trend.isLoading -> Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmberRed, modifier = Modifier.height(28.dp)) }
        trend.error != null -> Text(trend.error, style = MaterialTheme.typography.bodyMedium, color = ErrorRed)
        else -> {
            val points = ProgressMath.weightPoints(trend.points)
            if (points.isEmpty()) {
                Text("No weighted sets yet for this exercise.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                return
            }
            val values = points.map { it.topWeightKg!! }
            val change = ProgressMath.changeLabel(ProgressMath.weightChange(points))
            Text(
                "Top weight per workout" + (change?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
            val lo = values.min()
            val hi = values.max()
            LineChart(
                values = values,
                min = if (lo == hi) lo - 1 else lo,
                max = if (lo == hi) hi + 1 else hi,
                description = "Top weight per workout for ${trend.name}, ${points.size} workouts, from ${ProgressMath.kg(values.first())} to ${ProgressMath.kg(values.last())} kilograms.",
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(points.first().performedOn.atZone(ZoneId.systemDefault()).format(DAY), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${ProgressMath.kg(lo)}–${ProgressMath.kg(hi)} kg", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(points.last().performedOn.atZone(ZoneId.systemDefault()).format(DAY), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
    }
}

// ------------------------------------------------------------------ body weight

@Composable
private fun BodyWeightCard(weights: List<WeightEntry>) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("BODY WEIGHT · ${ProgressViewModel.WEIGHT_DAYS} DAYS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        if (weights.isEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text("Log your weight on Today and the chart shows up here.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
            return@GlassCard
        }
        val latest = weights.last()
        val first = weights.first()
        Spacer(Modifier.height(4.dp))
        Text("${ProgressMath.kg(latest.weightKg)} kg", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        val delta = if (weights.size >= 2) ProgressMath.changeLabel(latest.weightKg - first.weightKg) else null
        Text(
            listOfNotNull("Latest ${latest.date.format(DAY)}", delta?.let { "$it since ${first.date.format(DAY)}" }).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = EmberRedText,
        )
        if (weights.size >= 2) {
            Spacer(Modifier.height(12.dp))
            val values = weights.map { it.weightKg }
            val lo = values.min()
            val hi = values.max()
            LineChart(
                values = values,
                min = if (lo == hi) lo - 1 else lo,
                max = if (lo == hi) hi + 1 else hi,
                description = "Body weight, ${weights.size} entries, from ${ProgressMath.kg(first.weightKg)} to ${ProgressMath.kg(latest.weightKg)} kilograms.",
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(first.date.format(DAY), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text("${ProgressMath.kg(lo)}–${ProgressMath.kg(hi)} kg", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                Text(latest.date.format(DAY), style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }
        }
    }
}
