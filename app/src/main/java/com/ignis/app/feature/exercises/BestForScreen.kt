package com.ignis.app.feature.exercises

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.firemap.FlameMeter
import com.ignis.app.ui.body.BodyRegionsView
import com.ignis.app.ui.body.Crop
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.TextSecondary

@Composable
fun BestForRoute(
    onOpenExercise: (slug: String) -> Unit,
    onBack: () -> Unit,
    viewModel: BestForViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    BestForScreen(uiState, onOpenExercise, onBack, viewModel::onRetry)
}

private const val ROW_CONTENT_TYPE = "exercise-row"

@Composable
fun BestForScreen(
    uiState: BestForUiState,
    onOpenExercise: (String) -> Unit,
    onBack: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        BackButton(onBack)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("BEST EXERCISES FOR", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(
                    uiState.group.label.uppercase(),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            if (!com.ignis.app.core.common.PerfSwitches.off("noheader")) BodyRegionsView(
                view = uiState.headerView,
                levels = uiState.headerLevels,
                crop = Crop.FULL,
                gender = uiState.gender,
                glow = false,
                // Static while the list scrolls: drawn once into a cached layer, not re-rasterised every frame.
                modifier = Modifier.size(96.dp, 122.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
            )
        }
        Spacer(Modifier.height(12.dp))

        when {
            uiState.isLoading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EmberRed)
            }
            uiState.errorMessage != null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(uiState.errorMessage, style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
                Spacer(Modifier.height(12.dp))
                OutlineGlassButton("Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
            }
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(uiState.exercises, key = { it.id }, contentType = { ROW_CONTENT_TYPE }) { exercise ->
                    ExerciseRow(exercise, uiState.gender, uiState.thumbnails[exercise.slug], onClick = { onOpenExercise(exercise.slug) })
                }
                item(contentType = "spacer") { Spacer(Modifier.height(4.dp)) }
            }
        }
        if (!com.ignis.app.core.common.PerfSwitches.off("nolegend")) FlameLegend(Modifier.padding(vertical = 14.dp))
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(top = 8.dp)
            .size(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "Back",
                onClick = onBack,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
    }
}

/** 3 flames best, 2 good, 1 some. */
@Composable
internal fun FlameLegend(modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(3 to "best", 2 to "good", 1 to "some").forEach { (flames, word) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FlameMeter(level = flames, total = 3, size = 14.dp)
                Text(word, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
    }
}