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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.ui.theme.EmberBlack
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberGradient
import com.ignis.app.ui.theme.LocalIgnisPalette
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.GlassBorderSoft
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.ui.theme.TrackGrey
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.feature.exercises.toExerciseGroup
import com.ignis.app.core.designsystem.components.outerGlow
import com.ignis.app.core.designsystem.firemap.FireBody
import com.ignis.app.core.designsystem.firemap.FireBodyView
import com.ignis.app.core.designsystem.firemap.FireLegend
import com.ignis.app.core.designsystem.firemap.FlameMeter
import com.ignis.app.domain.volume.FireLevel

@Composable
fun FireMapRoute(
    onOpenBestFor: (groupServerValue: String) -> Unit = {},
    onOpenProgress: () -> Unit = {},
    viewModel: FireMapViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    FireMapScreen(
        uiState = uiState,
        onViewToggled = viewModel::onViewToggled,
        onGroupSelected = { id ->
            // The first tap selects a muscle and shows its detail; tapping the selected muscle opens its best exercises.
            if (id == uiState.selectedGroup.id) {
                onOpenBestFor(uiState.selectedGroup.toExerciseGroup().serverValue)
            } else {
                viewModel.onGroupSelected(id)
            }
        },
        onOpenBestFor = { onOpenBestFor(uiState.selectedGroup.toExerciseGroup().serverValue) },
        onOpenProgress = onOpenProgress,
    )
}

@Composable
fun FireMapScreen(
    uiState: FireMapUiState,
    onViewToggled: (FireBodyView) -> Unit,
    onGroupSelected: (String) -> Unit,
    onOpenBestFor: () -> Unit = {},
    onOpenProgress: () -> Unit = {},
) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(scroll)
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(uiState.weekLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text("FIRE MAP", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
        }
        ViewToggle(uiState.view, onViewToggled)
        OutlineGlassButton("MY PROGRESS · RECORDS, VOLUME, WEIGHT", onClick = onOpenProgress, modifier = Modifier.fillMaxWidth())

        when {
            uiState.isLoading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EmberRed)
            }
            uiState.errorMessage != null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(uiState.errorMessage, style = MaterialTheme.typography.bodyLarge, color = EmberRedText)
            }
            else -> {
                FireBody(
                    view = uiState.view,
                    levels = uiState.regionLevels,
                    selectedGroup = uiState.selectedGroup.id,
                    onGroupTap = onGroupSelected,
                    modifier = Modifier.width(300.dp).align(Alignment.CenterHorizontally),
                    flamesActive = !scroll.isScrollInProgress,
                    gender = uiState.gender,
                )
                FireLegend()
                DetailCard(uiState, onOpenBestFor)
            }
        }
        Text(
            "Body illustration: react-native-body-highlighter (MIT)",
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ViewToggle(selected: FireBodyView, onToggle: (FireBodyView) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(EmberBlack.copy(alpha = 0.6f))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FireBodyView.entries.forEach { view ->
            val active = view == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .then(if (active) Modifier.outerGlow(EmberGlow.copy(alpha = 0.5f), 12.dp, 12.dp) else Modifier)
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (active) Modifier.background(EmberGradient) else Modifier.background(TrackGrey))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = { onToggle(view) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (view == FireBodyView.FRONT) "FRONT" else "BACK",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun DetailCard(uiState: FireMapUiState, onOpenBestFor: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Text("TAP A MUSCLE ON THE BODY", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                uiState.selectedGroup.displayName.uppercase(),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            FlameMeter(level = uiState.groupLevel.level)
        }
        Spacer(Modifier.height(4.dp))
        Text(uiState.sentence(), style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        Spacer(Modifier.height(16.dp))
        uiState.selectedGroup.regions.forEach { region ->
            RegionRow(region.displayName, uiState.regionLevel(region))
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(6.dp))
        OutlineGlassButton("BEST EXERCISES FOR ${uiState.selectedGroup.displayName.uppercase()}", onClick = onOpenBestFor, modifier = Modifier.fillMaxWidth())
        uiState.tip?.let { tip ->
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(EmberRed.copy(alpha = 0.14f))
                    .padding(14.dp),
            ) {
                Text(tip.toText(), style = MaterialTheme.typography.bodyLarge, color = EmberRedText)
            }
        }
    }
}

@Composable
private fun RegionRow(name: String, level: FireLevel) {
    Column {
        Row {
            Text(name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text(level.displayName, style = MaterialTheme.typography.bodyMedium, color = if (level.level > 0) EmberRedText else TextMuted)
        }
        Spacer(Modifier.height(6.dp))
        FireBar(level.level)
    }
}

/** A bar in the fire gradient; each level fills 25%. */
@Composable
fun FireBar(level: Int, modifier: Modifier = Modifier) {
    val fire = LocalIgnisPalette.current.fire
    val shape = RoundedCornerShape(50)
    Box(modifier.fillMaxWidth().height(10.dp).clip(shape).background(TrackGrey)) {
        if (level > 0) {
            Box(
                Modifier
                    .fillMaxWidth(level.coerceIn(0, 4) / 4f)
                    .height(10.dp)
                    .clip(shape)
                    .background(Brush.horizontalGradient(fire.gradient(level))),
            )
        }
    }
}