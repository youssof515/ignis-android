package com.ignis.app.feature.exercises

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.core.designsystem.components.GlassCard
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.components.Pill
import com.ignis.app.core.designsystem.firemap.FlameMeter
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.BodyView
import com.ignis.app.domain.model.Motion
import com.ignis.app.ui.body.ExerciseMotion
import com.ignis.app.ui.body.SleekFemaleBody
import com.ignis.app.ui.body.BodyRegionsView
import com.ignis.app.ui.body.BodyThumbnail
import com.ignis.app.ui.body.Crop
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.ErrorRed
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary

@Composable
fun ExerciseCardRoute(
    onBack: () -> Unit,
    onOpenBestFor: (groupServerValue: String) -> Unit,
    viewModel: ExerciseCardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    ExerciseCardScreen(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::onRetry,
        onOpenBestFor = onOpenBestFor,
        onSwapClick = viewModel::onSwapClick,
        onSwapDismissed = viewModel::onSwapDismissed,
        onSwapChosen = viewModel::onSwapChosen,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseCardScreen(
    uiState: ExerciseCardUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenBestFor: (String) -> Unit,
    onSwapClick: () -> Unit,
    onSwapDismissed: () -> Unit,
    onSwapChosen: (Exercise) -> Unit,
) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
        BackButton(onBack)
        val exercise = uiState.exercise
        when {
            uiState.isLoading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EmberRed)
            }
            exercise == null -> GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
                Text(uiState.errorMessage ?: "This exercise was not found.", style = MaterialTheme.typography.bodyLarge, color = ErrorRed)
                Spacer(Modifier.height(12.dp))
                OutlineGlassButton("Retry", onClick = onRetry, modifier = Modifier.fillMaxWidth())
            }
            else -> CardContent(exercise, uiState, onOpenBestFor, onSwapClick)
        }
    }

    if (uiState.swapSheetOpen && uiState.exercise != null) {
        ModalBottomSheet(
            onDismissRequest = onSwapDismissed,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SheetSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            dragHandle = { BottomSheetDefaults.DragHandle(color = TextMuted) },
        ) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("SWAP EXERCISE", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                uiState.alternatives.forEach { alt -> ExerciseRow(alt, uiState.gender, uiState.thumbnails[alt.slug], onClick = { onSwapChosen(alt) }) }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun CardContent(
    exercise: Exercise,
    uiState: ExerciseCardUiState,
    onOpenBestFor: (String) -> Unit,
    onSwapClick: () -> Unit,
) {
    val media = uiState.media
    val context = androidx.compose.ui.platform.LocalContext.current
    // Coil keeps decoded pictures in its memory cache: load this card's pair and the next card's pair once.
    LaunchedEffect(media, uiState.nextMedia) {
        listOfNotNull(media, uiState.nextMedia)
            .flatMap { listOfNotNull(it.start, it.end, it.single) }
            .forEach { preloadExercisePicture(context, it) }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (exercise.isTopPick) Row { Pill("Top pick") }
        Text(
            text = listOfNotNull(exercise.group.label, exercise.focus).joinToString(" \u00B7 ").uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
            color = EmberRedText,
        )
        Text(
            exercise.name,
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 34.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (uiState.swappedFrom != null) {
            Text("Swapped for this workout only", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }

        // MOVE PANEL: Start -> End pictures of the athlete's own body; no picture -> the body drawing, large.
        if (media != null) {
            if (uiState.gender == Gender.FEMALE) {
                MovePanel(media, exercise.name, holdMs = 1_200L, fadeMs = 400)
            } else {
                MovePanel(media, exercise.name)
            }
        } else {
            Box(
                Modifier.fillMaxWidth().height(352.dp).clip(RoundedCornerShape(24.dp)).background(GlassSurface),
                contentAlignment = Alignment.Center,
            ) {
                // No picture: the animated body for curls and raises (9F), the still body for everything else. Never a male picture.
                if (uiState.gender == Gender.FEMALE) {
                    // 9H: the IGNIS sleek female body, strongest muscles burning.
                    SleekFemaleBody(exercise, Modifier.fillMaxSize(), Crop.FULL, animated = true)
                } else if (exercise.motion != Motion.NONE) {
                    ExerciseMotion(exercise, uiState.gender, Modifier.fillMaxSize())
                } else {
                    BodyThumbnail(exercise, Modifier.fillMaxSize(), Crop.FULL, uiState.gender, glow = true)
                }
            }
        }

        // MUSCLES PANEL: front and back bodies, only the muscles of this exercise lit; the rest ash.
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BodyRegionsView(BodyView.FRONT, exercise.regions, Modifier.size(84.dp, 196.dp), Crop.FULL, uiState.gender)
                    BodyRegionsView(BodyView.BACK, exercise.regions, Modifier.size(84.dp, 196.dp), Crop.FULL, uiState.gender)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    exercise.regionsByLevel.forEach { (region, level) ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                stringResource(region.nameRes()),
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            FlameMeter(level = Exercise.flamesForLevel(level), total = 3, size = 14.dp)
                        }
                    }
                }
            }
        }

        if (exercise.tips.isNotEmpty()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                exercise.tips.take(3).forEach { tip ->
                    GlassCard(Modifier.weight(1f)) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(painterResource(tip.iconRes()), contentDescription = null, tint = EmberRed, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(tip.labelRes()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        if (uiState.inWorkout) {
            GlowButton("START SET", onClick = onSwapClick, modifier = Modifier.fillMaxWidth())
            OutlineGlassButton("SWAP EXERCISE", onClick = onSwapClick, modifier = Modifier.fillMaxWidth())
        } else {
            OutlineGlassButton(
                "SEE BEST FOR ${exercise.group.label.uppercase()}",
                onClick = { onOpenBestFor(exercise.group.serverValue) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (media?.credit == "RepDB") {
            Text(
                "Exercise pictures: RepDB (repdb.co)",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                color = TextMuted,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}