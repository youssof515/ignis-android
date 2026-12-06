package com.ignis.app.feature.coach.athletedetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.common.formatKg
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.InitialsAvatar
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.components.Pill
import com.ignis.app.core.designsystem.components.StatTile
import com.ignis.app.core.designsystem.firemap.FireBody
import com.ignis.app.core.designsystem.firemap.FireBodyView
import com.ignis.app.feature.athlete.progress.FireBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.sp
import com.ignis.app.ui.theme.IgnisPaletteScope
import com.ignis.app.ui.theme.IgnisVariant
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.toVariant
import com.ignis.app.ui.theme.TrackGrey
import com.ignis.app.domain.model.ActivityLevel
import com.ignis.app.domain.model.AthleteProfile
import com.ignis.app.domain.model.Experience
import com.ignis.app.domain.model.Goal
import com.ignis.app.domain.model.Sex
import com.ignis.app.domain.model.WeightEntry
import com.ignis.app.feature.profile.label
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun CoachAthleteDetailRoute(onOpenWorkout: (String) -> Unit = {}, viewModel: CoachAthleteDetailViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    CoachAthleteDetailScreen(
        uiState,
        onRetry = viewModel::onScreenShown,
        programCard = {
        com.ignis.app.feature.coach.training.AthleteProgramCardRoute()
        com.ignis.app.feature.athlete.workout.RecentWorkoutsCardRoute(onOpen = onOpenWorkout)
        },
        progressTab = { com.ignis.app.feature.athlete.progress.CoachProgressTab() },
        nutritionTab = { com.ignis.app.feature.coach.nutrition.CoachNutritionTab() },
    )
}

/** View only: nothing on this screen can change data. */
@Composable
fun CoachAthleteDetailScreen(
    uiState: CoachAthleteDetailUiState,
    onRetry: () -> Unit,
    programCard: @Composable () -> Unit = {},
    progressTab: @Composable () -> Unit = {},
    nutritionTab: @Composable () -> Unit = {},
) {
    val scroll = rememberScrollState()
    var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(scroll)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InitialsAvatar(uiState.name, size = 56.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(uiState.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                Pill(if (tab == 2) "Targets editable" else "View only")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.ignis.app.core.designsystem.components.FilterPill("Overview", selected = tab == 0, onClick = { tab = 0 })
            com.ignis.app.core.designsystem.components.FilterPill("Progress", selected = tab == 1, onClick = { tab = 1 })
            com.ignis.app.core.designsystem.components.FilterPill("Nutrition", selected = tab == 2, onClick = { tab = 2 })
        }

        if (tab == 2) {
            nutritionTab()
            return@Column
        }

        if (tab == 1) {
            progressTab()
            return@Column
        }

        // The athlete's program (Mission 10). Ending it changes the coach's own assignment, never athlete data.
        programCard()

        when {
            uiState.isLoading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EmberRed)
            }
            uiState.errorMessage != null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(uiState.errorMessage, style = MaterialTheme.typography.bodyLarge, color = EmberRedText)
                Spacer(Modifier.height(12.dp))
                OutlineGlassButton("Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
            }
            else -> Details(uiState, flamesActive = !scroll.isScrollInProgress)
        }
    }
}

@Composable
private fun Details(uiState: CoachAthleteDetailUiState, flamesActive: Boolean) {
    val profile = uiState.profile
    if (profile == null) {
        GlassCard(Modifier.fillMaxWidth()) {
            Text("Profile not completed yet", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Age", uiState.age?.toString() ?: "-", Modifier.weight(1f))
            StatTile("Height", formatKg(profile.heightCm).removeSuffix(".0"), Modifier.weight(1f), unit = "cm")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatTile("Latest weight", uiState.latestWeightKg?.let(::formatKg) ?: "-", Modifier.weight(1f), unit = "kg")
            StatTile("7-day average", uiState.sevenDayAverageKg?.let(::formatKg) ?: "-", Modifier.weight(1f), unit = "kg")
        }
        GlassCard(Modifier.fillMaxWidth()) {
            InfoRow("Sex", profile.sex.label())
            InfoRow("Goal", profile.goal.label())
            InfoRow("Experience", profile.experience.label())
            InfoRow("Activity level", profile.activityLevel.label())
            InfoRow("Training days / week", profile.trainingDaysPerWeek.toString())
        }
    }

    FireMapCard(uiState, flamesActive)
    WeeklyVolume(uiState)

    Text("RECENT WEIGHTS", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    GlassCard(Modifier.fillMaxWidth()) {
        if (uiState.recentWeights.isEmpty()) {
            Text("No weights logged yet", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        } else {
            uiState.recentWeights.forEach { entry ->
                InfoRow(
                    label = entry.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                    value = "${formatKg(entry.weightKg)} kg",
                )
            }
        }
    }
}

@Composable
private fun FireMapCard(uiState: CoachAthleteDetailUiState, flamesActive: Boolean) {
    // The athlete's body and fire colors follow THEIR gender; the rest of the screen keeps the coach's theme.
    val variant = uiState.gender.toVariant().let { if (it == IgnisVariant.BLEND) IgnisVariant.EMBER else it }
    IgnisPaletteScope(variant) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("FIRE MAP", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text("What the athlete sees", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            FireBody(FireBodyView.FRONT, uiState.fireLevels, selectedGroup = null, onGroupTap = null, modifier = Modifier.width(120.dp), flamesActive = flamesActive, gender = uiState.gender)
            FireBody(FireBodyView.BACK, uiState.fireLevels, selectedGroup = null, onGroupTap = null, modifier = Modifier.width(120.dp), flamesActive = flamesActive, gender = uiState.gender)
        }
    }
    }
}

@Composable
private fun WeeklyVolume(uiState: CoachAthleteDetailUiState) {
    if (uiState.weeklyVolume.isEmpty()) return
    Text("WEEKLY VOLUME", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    GlassCard(Modifier.fillMaxWidth()) {
        uiState.weeklyVolume.forEachIndexed { index, row ->
            if (index > 0) Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.muscle.displayName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text(
                    "${Math.round(row.done)} / ${Math.round(row.planned)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.width(10.dp))
                StatusPill(row.status)
            }
            Spacer(Modifier.height(6.dp))
            FireBar(row.level.level)
            if (row.indirect > 0.0) {
                Spacer(Modifier.height(4.dp))
                Text("+${formatKg(row.indirect)} support", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp), color = TextMuted)
            }
        }
    }
    HowItsCalculated()
}

@Composable
private fun StatusPill(status: VolumeStatus) {
    val shape = RoundedCornerShape(50)
    val (label, color, background) = when (status) {
        VolumeStatus.DONE -> Triple("DONE", Color.White, EmberRed.copy(alpha = 0.55f))
        VolumeStatus.ON_TRACK -> Triple("ON TRACK", EmberRedText, EmberRed.copy(alpha = 0.16f))
        VolumeStatus.LOW -> Triple("LOW", TextSecondary, TrackGrey)
    }
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier.clip(shape).background(background).padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun HowItsCalculated() {
    var expanded by remember { mutableStateOf(false) }
    GlassCard(
        Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = if (expanded) "Collapse" else "Expand",
                onClick = { expanded = !expanded },
            ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("How is this calculated?", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text(if (expanded) "\u2212" else "+", style = MaterialTheme.typography.titleLarge, color = EmberRed)
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Each set counts toward a muscle: volume = sets \u00D7 how much the exercise works that muscle (its coefficient). " +
                    "Direct work has a coefficient of 1; helper muscles get less, for example 0.5.",
                style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Set weights: working set 1, drop set 0.5, warm-up 0. Failed sets still count when reps were completed.",
                style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Example: 3 working bench press sets = 3 direct sets for chest, plus 1.5 support sets each for triceps and front delts.",
                style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Muscle contributions are estimates. They vary with technique, range of motion and anatomy.",
                style = MaterialTheme.typography.bodyMedium, color = TextMuted,
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, heightDp = 900)
@Composable
private fun CoachAthleteDetailPreview() {
    IgnisTheme {
        CoachAthleteDetailScreen(
            CoachAthleteDetailUiState(
                name = "Sam Athlete",
                isLoading = false,
                profile = AthleteProfile("1", LocalDate.of(1998, 4, 2), Sex.MALE, 178.0, Experience.INTERMEDIATE, ActivityLevel.MODERATE, 4, Goal.MUSCLE_GAIN),
                age = 28,
                latestWeightKg = 82.4,
                sevenDayAverageKg = 82.1,
                recentWeights = listOf(WeightEntry(LocalDate.of(2026, 11, 17), 82.4)),
            ),
            onRetry = {},
        )
    }
}