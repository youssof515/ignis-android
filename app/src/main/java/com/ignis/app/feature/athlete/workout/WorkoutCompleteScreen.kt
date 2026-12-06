package com.ignis.app.feature.athlete.workout

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.LocalIgnisPalette
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.GlassBorder
import com.ignis.app.ui.theme.GlassBorderStrong
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.core.designsystem.firemap.FireBody
import com.ignis.app.core.designsystem.firemap.FireBodyView
import com.ignis.app.core.designsystem.firemap.FireColors
import com.ignis.app.core.designsystem.firemap.isReducedMotion
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.training.MuscleGain
import com.ignis.app.domain.training.WorkoutSummary
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Delay (ms) before each muscle group ignites. */
private val IGNITE_DELAYS: Map<String, Long> = mapOf(
    "chest" to 700L, "shoulders" to 1000L, "triceps" to 1300L, "back" to 1600L,
    "biceps" to 1900L, "traps" to 1900L, "forearms" to 2100L,
)
private const val SHOCKWAVE_START_MS = 900f
private const val SHOCKWAVE_MS = 800f
private const val EFFECTS_MS = 4000

@Composable
fun WorkoutCompleteRoute(
    onSeeFireMap: () -> Unit,
    viewModel: WorkoutCompleteViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.onScreenShown() }
    val summary = uiState.summary
    if (summary == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (uiState.isLoading) CircularProgressIndicator(color = EmberRed)
            else Text("No workout to show yet.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
        }
    } else {
        androidx.compose.foundation.layout.Box {
            WorkoutCompleteScreen(summary, uiState.replayKey, viewModel::onReplay, onSeeFireMap, uiState.gender)
            if (uiState.pendingUpload) {
                Text(
                    WorkoutViewModel.PENDING_MESSAGE,
                    style = MaterialTheme.typography.bodyMedium,
                    color = com.ignis.app.ui.theme.EmberRedText,
                    // Top of the screen (the bottom holds the buttons): never overlaps them.
                    modifier = Modifier.align(androidx.compose.ui.Alignment.TopCenter).statusBarsPadding().padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
fun WorkoutCompleteScreen(
    summary: WorkoutSummary,
    replayKey: Int,
    onReplay: () -> Unit,
    onSeeFireMap: () -> Unit,
    gender: Gender? = null,
) {
    val context = LocalContext.current
    val reduceMotion = remember { isReducedMotion(context) }
    val haptic = LocalHapticFeedback.current

    // Everything inside restarts when the replay key changes.
    key(replayKey) {
        // A short tick each time a muscle ignites.
        LaunchedEffect(Unit) {
            if (!reduceMotion) {
                var last = 0L
                for (at in IGNITE_DELAYS.values.distinct().sorted()) {
                    delay(at - last)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    last = at
                }
            }
        }

        val scroll = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scroll)
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "${summary.title} \u00B7 ${summary.durationMinutes} MIN \u00B7 ${summary.totalSets} SETS",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
            )
            SlamTitle(reduceMotion)

            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (!reduceMotion) Effects(Modifier.matchParentSize())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FireBody(
                        view = FireBodyView.FRONT,
                        levels = summary.regionLevels,
                        selectedGroup = null,
                        onGroupTap = null,
                        modifier = Modifier.weight(1f),
                        animateIgnite = IGNITE_DELAYS,
                        flamesActive = !scroll.isScrollInProgress,
                        gender = gender,
                    )
                    FireBody(
                        view = FireBodyView.BACK,
                        levels = summary.regionLevels,
                        selectedGroup = null,
                        onGroupTap = null,
                        modifier = Modifier.weight(1f),
                        animateIgnite = IGNITE_DELAYS,
                        flamesActive = !scroll.isScrollInProgress,
                        gender = gender,
                    )
                }
            }

            GainChips(summary.gains, reduceMotion)

            if (summary.newRecords.isNotEmpty()) NewRecordCards(summary.newRecords)

            Text(
                "${summary.highlightGroup.displayName} is now burning: " +
                    (if (summary.highlightSetsLeft == 1) "1 set left" else "${summary.highlightSetsLeft} sets left") +
                    " this week",
                style = MaterialTheme.typography.titleMedium,
                color = EmberRedText,
                textAlign = TextAlign.Center,
            )

            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlineGlassButton("REPLAY", onClick = onReplay, modifier = Modifier.weight(1f))
                GlowButton("SEE FIRE MAP", onClick = onSeeFireMap, modifier = Modifier.weight(1.4f))
            }
        }
    }
}

/** "WORKOUT COMPLETE" slams in: scale 2.2 -> 1 over 500 ms. */
@Composable
private fun SlamTitle(reduceMotion: Boolean) {
    val scale = remember { Animatable(if (reduceMotion) 1f else 2.2f) }
    val alpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            kotlinx.coroutines.coroutineScope {
                launch { scale.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) }
                launch { alpha.animateTo(1f, tween(250)) }
            }
        }
    }
    Text(
        "WORKOUT COMPLETE",
        style = MaterialTheme.typography.headlineLarge.copy(shadow = Shadow(EmberGlow, Offset.Zero, 28f)),
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            this.alpha = alpha.value
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GainChips(gains: List<MuscleGain>, reduceMotion: Boolean) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        gains.forEachIndexed { index, gain ->
            val scale = remember { Animatable(if (reduceMotion) 1f else 0f) }
            LaunchedEffect(Unit) {
                if (!reduceMotion) {
                    delay(700L + index * 250L)
                    scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                }
            }
            GainChip(gain, Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = scale.value.coerceIn(0f, 1f) })
        }
    }
}

@Composable
private fun GainChip(gain: MuscleGain, modifier: Modifier) {
    val shape = RoundedCornerShape(50)
    if (gain.support) {
        Text(
            "${gain.group.displayName} \u00B7 support",
            style = MaterialTheme.typography.titleMedium,
            color = TextSecondary,
            modifier = modifier
                .clip(shape)
                .background(GlassSurface)
                .border(1.dp, GlassBorderStrong, shape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    } else {
        val sets = if (gain.directSets == 1) "1 set" else "${gain.directSets} sets"
        Text(
            "${gain.group.displayName} +$sets",
            style = MaterialTheme.typography.titleMedium.copy(shadow = Shadow(EmberGlow, Offset.Zero, 14f)),
            color = Color.White,
            modifier = modifier
                .clip(shape)
                .background(EmberRed.copy(alpha = 0.3f))
                .border(1.dp, GlassBorder, shape)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

/** Shockwave ring at 900 ms and sparks rising behind the bodies. */
@Composable
private fun Effects(modifier: Modifier) {
    val fire = LocalIgnisPalette.current.fire
    val flame = FireColors.tint(fire)
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) { time.animateTo(EFFECTS_MS.toFloat(), tween(EFFECTS_MS, easing = LinearEasing)) }
    val sparks = remember { List(28) { Spark(Random(it * 31L + 5)) } }

    Canvas(modifier) {
        val ms = time.value
        // Sparks
        sparks.forEach { s ->
            val t = ms - s.startMs
            if (t > 0f) {
                val life = t / s.lifeMs
                if (life < 1f) {
                    val x = size.width * s.x + kotlin.math.sin(life * 6f + s.wobble) * 8.dp.toPx()
                    val y = size.height * (0.95f - life * s.rise)
                    drawCircle(
                        color = flame.copy(alpha = (1f - life) * 0.9f),
                        radius = s.radius.dp.toPx(),
                        center = Offset(x, y),
                    )
                }
            }
        }
        // Shockwave
        val p = (ms - SHOCKWAVE_START_MS) / SHOCKWAVE_MS
        if (p in 0f..1f) {
            drawCircle(
                color = fire.glow.copy(alpha = (1f - p) * 0.8f),
                radius = size.maxDimension * 0.7f * p,
                center = center,
                style = Stroke(width = (4f * (1f - p) + 1f).dp.toPx()),
            )
        }
    }
}

private class Spark(random: Random) {
    val x = random.nextFloat()
    val startMs = 700f + random.nextFloat() * 2200f
    val lifeMs = 900f + random.nextFloat() * 900f
    val rise = 0.4f + random.nextFloat() * 0.5f
    val radius = 1.2f + random.nextFloat() * 1.8f
    val wobble = random.nextFloat() * 6f
}


/** "NEW PR!" with one line per record this workout beat (heaviest weight or higher estimated 1RM). */
@Composable
private fun NewRecordCards(records: List<com.ignis.app.domain.progress.NewRecord>) {
    com.ignis.app.core.designsystem.components.GlassCard(Modifier.fillMaxWidth(), highlighted = true) {
        Text("NEW PR!", style = MaterialTheme.typography.labelLarge, color = EmberRedText)
        records.forEach { r ->
            Text(
                r.text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}
