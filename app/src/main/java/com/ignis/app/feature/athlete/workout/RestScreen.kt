package com.ignis.app.feature.athlete.workout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import com.ignis.app.core.designsystem.components.LocalBottomBarHidden
import kotlinx.coroutines.delay
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ignis.app.core.designsystem.components.GlowButton
import com.ignis.app.core.designsystem.components.OutlineGlassButton
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.usecase.SuggestNextWeightUseCase
import com.ignis.app.domain.usecase.WorkoutDraftEdits
import com.ignis.app.ui.theme.AccentLight
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.SheetSurface
import com.ignis.app.ui.theme.TextSecondary

/**
 * The full-screen rest screen (above the workout, which stays composed and does not recompose).
 * [now] ticks once a second; it is read in the ring's DRAW phase and in [RestCountdown] only.
 * [go] is true for ~600 ms when the countdown reached 0.
 */
@Composable
fun RestScreen(
    draft: WorkoutDraft,
    now: State<Long>,
    go: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onSkip: () -> Unit,
    onMinimize: () -> Unit,
) {
    val endsAt = draft.restEndsAtMs ?: return
    val total = (draft.restTotalMs ?: 0L).coerceAtLeast(1L)
    val accent = EmberRed // the palette accent: Ember #FF3B26 / Violet #B13BFF
    val ex = draft.restAfterExercise ?: 0
    val set = draft.restAfterSet ?: 0
    val exercise = draft.exercises.getOrNull(ex)
    val next = remember(draft) { WorkoutDraftEdits.nextSet(draft, ex, set) }

    BackHandler(onBack = onMinimize)
    // Keep the screen on, and hide the bottom tab bar, only while the rest screen is visible.
    val view = LocalView.current
    val barHidden = LocalBottomBarHidden.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        barHidden?.value = true
        onDispose {
            view.keepScreenOn = false
            barHidden?.value = false
        }
    }
    val context = LocalContext.current
    val reduceMotion = remember { animationsOff(context) }

    val dragged = remember { floatArrayOf(0f) }
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            // The rest screen is opaque to touches: a tap on its empty area must never reach the set rows underneath.
            .pointerInput(Unit) { detectTapGestures { } }
            .pointerInput(Unit) {
                // Swipe down = minimize to the pill.
                detectVerticalDragGestures(
                    onDragStart = { dragged[0] = 0f },
                    onDragEnd = { if (dragged[0] > 150f) onMinimize() },
                ) { _, dy -> dragged[0] += dy }
            }
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (reduceMotion) "REST" else "REST · BREATHE",
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 3.sp,
                color = TextSecondary,
                modifier = Modifier.weight(1f),
            )
            if (exercise != null) {
                Text("Set ${set + 1} of ${exercise.sets.size} done", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
        // The content sits in the vertical middle of the screen (the header stays at the top).
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {

        // Breathing circle (~150 dp) inside a thin 3 dp progress ring that EMPTIES clockwise. The circle's scale is applied in
        // a graphicsLayer lambda (draw phase only: no recomposition, no relayout); the ring is read in the draw phase;
        // only the countdown text recomposes once a second.
        val announce by remember(endsAt) { derivedStateOf { announcement(endsAt - now.value) } }
        val breatheIn = remember { mutableStateOf(true) }
        Box(
            Modifier
                .size(252.dp)
                .semantics {
                    contentDescription = announce
                    liveRegion = LiveRegionMode.Polite
                },
            contentAlignment = Alignment.Center,
        ) {
            val scale = if (reduceMotion) null else rememberInfiniteTransition(label = "breathe").animateFloat(
                initialValue = BREATHE_MIN,
                targetValue = BREATHE_MAX,
                animationSpec = infiniteRepeatable(tween(BREATHE_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "breatheScale",
            )
            if (scale != null) BreatheClock(breatheIn)
            Box(
                Modifier
                    .size(180.dp)
                    .graphicsLayer {
                        val s = scale?.value ?: 1f
                        scaleX = s
                        scaleY = s
                    }
                    .background(accent.copy(alpha = 0.10f), CircleShape)
                    .border(2.dp, accent.copy(alpha = 0.45f), CircleShape),
            )
            Canvas(Modifier.size(252.dp)) {
                val stroke = 3.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(accent.copy(alpha = 0.10f), 0f, 360f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
                val left = (endsAt - now.value).coerceAtLeast(0L)
                val fraction = (left.toFloat() / total).coerceIn(0f, 1f)
                // From 12 o'clock; the remaining arc shrinks toward 12 o'clock as the time passes (it empties clockwise).
                drawArc(accent.copy(alpha = 0.40f), -90f + 360f * (1f - fraction), 360f * fraction, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
            // Static centre: NOT scaled with the circle.
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
                if (go) {
                    Text("Go", fontSize = 48.sp, fontWeight = FontWeight.Medium, color = AccentLight)
                    Text("Ready", fontSize = 13.sp, fontWeight = FontWeight.Light, color = EmberRedText)
                } else {
                    RestCountdown(endsAt, now)
                    BreatheLabel(breatheIn, reduceMotion)
                }
            }
        }
        Spacer(Modifier.height(32.dp))

        if (next != null) {
            val ne = draft.exercises[next.first]
            val ns = ne.sets[next.second]
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(accent.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    .padding(16.dp),
            ) {
                Text("NEXT", style = MaterialTheme.typography.labelSmall, color = EmberRedText)
                Text("${ne.name} · Set ${next.second + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "${ns.weightKg?.let { SuggestNextWeightUseCase.kg(it) } ?: "—"} kg × ${ns.reps}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                )
            }
            Spacer(Modifier.height(20.dp))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlineGlassButton("−15 s", onClick = onMinus, modifier = Modifier.weight(1f).semantics { contentDescription = "15 seconds less rest" })
            OutlineGlassButton("+15 s", onClick = onPlus, modifier = Modifier.weight(1f).semantics { contentDescription = "15 seconds more rest" })
        }
        Spacer(Modifier.height(12.dp))
        GlowButton("SKIP REST", onClick = onSkip, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** The big number: the only composable that recomposes every second. The last 10 s use the light accent. */
@Composable
private fun RestCountdown(endsAt: Long, now: State<Long>) {
    val left = (endsAt - now.value).coerceAtLeast(0L)
    Text(
        WorkoutDraftEdits.formatRest(left),
        fontSize = 48.sp,
        fontWeight = FontWeight.Medium,
        color = if (left <= 10_000) AccentLight else MaterialTheme.colorScheme.onBackground,
    )
}

/** The minimized rest: a small pill at the bottom of the workout ("REST 1:12"); tap to reopen. */
@Composable
fun RestPill(endsAt: Long, now: State<Long>, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .heightIn(min = 48.dp)
            .background(SheetSurface, RoundedCornerShape(24.dp))
            .border(1.dp, EmberRed.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClickLabel = "Open rest timer", onClick = onOpen)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        PillText(endsAt, now)
    }
}

@Composable
private fun PillText(endsAt: Long, now: State<Long>) {
    val left = (endsAt - now.value).coerceAtLeast(0L)
    Text("REST " + WorkoutDraftEdits.formatRest(left), style = MaterialTheme.typography.titleMedium, color = if (left <= 10_000) AccentLight else MaterialTheme.colorScheme.onSurface)
}

/**
 * What screen readers hear: every 15 s ("Rest, 1 minute 15 seconds left"), then at 10 s and at 0, never every second.
 * Pure, for tests.
 */
fun announcement(leftMs: Long): String {
    val secs = ((leftMs.coerceAtLeast(0) + 999) / 1000).toInt()
    if (secs <= 0) return "Rest over"
    val spoken = if (secs <= 10) 10 else ((secs + 14) / 15) * 15
    val m = spoken / 60
    val s = spoken % 60
    val parts = listOfNotNull(
        if (m > 0) "$m minute" + (if (m > 1) "s" else "") else null,
        if (s > 0) "$s seconds" else null,
    )
    return "Rest, ${parts.joinToString(" ")} left"
}

private const val BREATHE_MS = 4000
private const val BREATHE_MIN = 0.82f
private const val BREATHE_MAX = 1.12f

/** "Breathe in" / "Breathe out" in the muted light accent (small, light weight). Not announced by screen readers. */
@Composable
private fun BreatheLabel(breatheIn: State<Boolean>, reduceMotion: Boolean) {
    Text(
        if (reduceMotion) "Rest" else if (breatheIn.value) "Breathe in" else "Breathe out",
        fontSize = 13.sp,
        fontWeight = FontWeight.Light,
        color = EmberRedText,
    )
}

/** Flips [breatheIn] every 4 s from the same start as the circle's transition, against absolute times (no drift). */
@Composable
private fun BreatheClock(breatheIn: androidx.compose.runtime.MutableState<Boolean>) {
    LaunchedEffect(Unit) {
        val start = System.nanoTime()
        var i = 1
        while (true) {
            val wait = (start / 1_000_000L + i * BREATHE_MS.toLong()) - System.nanoTime() / 1_000_000L
            if (wait > 0) delay(wait)
            breatheIn.value = i % 2 == 0
            i++
        }
    }
}

/** System "remove animations" / animator duration scale 0: no breathing, a static circle. */
internal fun animationsOff(context: android.content.Context): Boolean =
    android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
