package com.ignis.app.core.designsystem.firemap

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.RuntimeShader
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.volume.FireLevel
import com.ignis.app.ui.theme.AshColor
import com.ignis.app.ui.theme.BodyBaseFill
import com.ignis.app.ui.theme.BodyBaseStroke
import com.ignis.app.ui.theme.FirePalette
import com.ignis.app.ui.theme.LocalIgnisPalette
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.MuscleRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val IGNITE_MS = 1000f

/**
 * The body drawing with muscles on fire.
 *
 * Layers (bottom to top): a cached static layer (neutral parts, ash, glow and fire gradients), an optional
 * ignite layer, living flames (animated, only while the screen is visible), the selection outline and
 * invisible tap targets. Only the flames layer redraws every frame, and only when there is fire at level 2+.
 *
 * @param levels fire level 0..4 per region (missing = 0).
 * @param selectedGroup id of the group to outline (for example "chest").
 * @param onGroupTap null makes the body read-only (no tap targets).
 * @param flamesActive set to false while the screen scrolls: the living flames pause (the fire itself stays)
 *   so scrolling stays smooth on weaker phones.
 * @param animateIgnite group id -> delay in ms. The fire of those groups starts invisible and flickers in
 *   (0 -> 1 -> 0.55 -> 1 over one second after its delay).
 */
@Composable
fun FireBody(
    view: FireBodyView,
    levels: Map<MuscleRegion, Int>,
    selectedGroup: String?,
    onGroupTap: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    animateIgnite: Map<String, Long>? = null,
    flamesActive: Boolean = true,
    gender: Gender? = null,
) {
    val context = LocalContext.current
    val fire = LocalIgnisPalette.current.fire
    val bodyMap by produceState(BodyPathsRepository.cachedOrNull(gender), gender) {
        value = BodyPathsRepository.cachedOrNull(gender)
            ?: withContext(Dispatchers.Default) { BodyPathsRepository.load(context, gender) }
    }
    val map = bodyMap
    if (map == null) {
        Box(modifier.aspectRatio(0.5f))
        return
    }
    val shapes = map.view(view)
    val reduceMotion = remember { isReducedMotion(context) }
    val resumed by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = resumed.isAtLeast(Lifecycle.State.STARTED)

    // Ignite: one timeline (ms) for all groups of this body.
    val igniting = animateIgnite != null && !reduceMotion
    val totalMs = (animateIgnite?.values?.maxOrNull() ?: 0L) + IGNITE_MS
    val elapsed = remember(animateIgnite) { Animatable(0f) }
    LaunchedEffect(animateIgnite) {
        if (igniting) {
            elapsed.snapTo(0f)
            elapsed.animateTo(totalMs.toFloat(), tween(totalMs.toInt(), easing = LinearEasing))
        }
    }
    val igniteRunning = igniting && elapsed.value < totalMs
    val igniteGroups: Set<String> = if (igniteRunning) animateIgnite!!.keys else emptySet()

    Box(modifier.aspectRatio(shapes.width / shapes.height)) {
        // 1. Static layer: rendered once into a texture, then only composited.
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            withBodyScale(shapes) { s ->
                drawBodyBase(shapes)
                shapes.regions.forEach { drawRegion(it, AshColor) }
                shapes.regions.forEach { shape ->
                    val level = levels[shape.region] ?: 0
                    if (level > 0 && shape.group.id !in igniteGroups) drawFire(shape, level, 1f, s, fire)
                }
            }
        }

        // 2. Ignite layer: fire of the groups that are flickering in.
        if (igniteRunning) {
            Canvas(Modifier.fillMaxSize()) {
                withBodyScale(shapes) { s ->
                    shapes.regions.forEach { shape ->
                        val level = levels[shape.region] ?: 0
                        val delay = animateIgnite!![shape.group.id]
                        if (level > 0 && delay != null) {
                            drawFire(shape, level, igniteAlpha((elapsed.value - delay) / IGNITE_MS), s, fire)
                        }
                    }
                }
            }
        }

        // 3. Living flames.
        if (visible && flamesActive && !reduceMotion && levels.values.any { it >= 2 }) {
            Flames(shapes, fire, levels, igniteGroups, animateIgnite, elapsed.value)
        }

        // 4. Selection outline.
        if (selectedGroup != null) {
            Canvas(Modifier.fillMaxSize()) {
                withBodyScale(shapes) { s ->
                    shapes.regions.filter { it.group.id == selectedGroup }.forEach { shape ->
                        withClip(shape) {
                            drawPath(shape.path, Color.White, style = Stroke(width = 3.dp.toPx() / s))
                        }
                    }
                }
            }
        }

        // 5. Tap targets: invisible, but real buttons for TalkBack.
        if (onGroupTap != null) {
            TapTargets(shapes, levels, onGroupTap)
        }
    }
}

// ---------------------------------------------------------------- drawing helpers

internal inline fun DrawScope.withBodyScale(shapes: BodyViewShapes, block: DrawScope.(Float) -> Unit) {
    val s = size.width / shapes.width
    scale(s, s, pivot = Offset.Zero) { block(s) }
}

internal fun DrawScope.drawBodyBase(shapes: BodyViewShapes) {
    shapes.base.forEach { path ->
        drawPath(path, BodyBaseFill)
        drawPath(path, BodyBaseStroke, style = Stroke(width = 1.5f))
    }
}

internal inline fun DrawScope.withClip(shape: RegionShape, block: DrawScope.() -> Unit) {
    val clip = shape.clip
    if (clip == null) block() else clipRect(clip.left, clip.top, clip.right, clip.bottom) { block() }
}

internal fun DrawScope.drawRegion(shape: RegionShape, color: Color) {
    withClip(shape) { drawPath(shape.path, color) }
}

/** Glow (level 2+) behind the vertical gradient of the level. [scale] converts view units to pixels. */
internal fun DrawScope.drawFire(shape: RegionShape, level: Int, alpha: Float, scale: Float, fire: FirePalette, glowFactor: Float = 1f) {
    if (alpha <= 0f) return
    withClip(shape) {
        val radius = FireColors.glowRadius(level) * glowFactor
        if (radius > 0f && Build.VERSION.SDK_INT >= 28) {
            drawIntoCanvas { canvas ->
                val paint = Paint().apply {
                    color = fire.glow.copy(alpha = 0.85f * alpha)
                    asFrameworkPaint().maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawPath(shape.path, paint)
            }
        }
        val bounds = shape.gradientBounds
        drawPath(
            path = shape.path,
            brush = Brush.verticalGradient(
                colors = fire.gradient(level).reversed(), // palette order is top -> bottom; the brush starts at the bottom
                startY = bounds.bottom,
                endY = bounds.top,
            ),
            alpha = alpha,
        )
    }
}

/** 0 -> 1 (first 30%), 1 -> 0.55 (next 30%), 0.55 -> 1 (last 40%). */
internal fun igniteAlpha(t: Float): Float = when {
    t <= 0f -> 0f
    t < 0.3f -> t / 0.3f
    t < 0.6f -> 1f - (t - 0.3f) / 0.3f * 0.45f
    t < 1f -> 0.55f + (t - 0.6f) / 0.4f * 0.45f
    else -> 1f
}

internal fun isReducedMotion(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

// ---------------------------------------------------------------- living flames

@Composable
private fun Flames(
    shapes: BodyViewShapes,
    fire: FirePalette,
    levels: Map<MuscleRegion, Int>,
    hiddenGroups: Set<String>,
    ignite: Map<String, Long>?,
    igniteElapsed: Float,
) {
    val transition = rememberInfiniteTransition(label = "flames")
    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "phase")
    val flicker by transition.animateFloat(0.85f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse), label = "flicker")
    val shaders = remember { if (Build.VERSION.SDK_INT >= 33) createShaders() else null }
    val tint = FireColors.tint(fire)

    Canvas(Modifier.fillMaxSize()) {
        withBodyScale(shapes) {
            shapes.regions.forEach { shape ->
                val level = levels[shape.region] ?: 0
                if (level < 2) return@forEach
                val delay = ignite?.get(shape.group.id)
                val alpha = if (delay != null) igniteAlpha((igniteElapsed - delay) / IGNITE_MS) else 1f
                if (alpha <= 0f) return@forEach
                val intensity = when (level) { 2 -> 0.22f; 3 -> 0.32f; else -> 0.45f } * alpha
                withClip(shape) {
                    if (shaders != null && Build.VERSION.SDK_INT >= 33) {
                        drawAgsl(shape, shaders, phase, intensity, tint)
                    } else {
                        drawGradientFlicker(shape, phase, flicker, intensity, tint)
                    }
                }
            }
        }
    }
}

/** Below Android 13: a soft orange band that drifts upward, with a gentle alpha flicker. */
internal fun DrawScope.drawGradientFlicker(shape: RegionShape, phase: Float, flicker: Float, intensity: Float, tint: Color) {
    val b = shape.gradientBounds
    val height = (b.bottom - b.top).coerceAtLeast(1f)
    val shift = -phase * height
    drawPath(
        path = shape.path,
        brush = Brush.verticalGradient(
            0f to Color.Transparent,
            0.5f to tint.copy(alpha = (intensity * 1.2f * flicker).coerceIn(0f, 1f)),
            1f to Color.Transparent,
            startY = b.bottom + shift,
            endY = b.bottom + shift + height,
            tileMode = TileMode.Repeated,
        ),
        blendMode = BlendMode.Plus,
    )
}

@RequiresApi(33)
private fun createShaders(): FlameShaders? = try {
    FlameShaders(HashMap())
} catch (e: Throwable) {
    null
}

@RequiresApi(33)
private class FlameShaders(val byRegion: HashMap<MuscleRegion, RuntimeShader>)

@RequiresApi(33)
private fun DrawScope.drawAgsl(shape: RegionShape, shaders: Any, phase: Float, intensity: Float, tint: Color) {
    val holder = shaders as? FlameShaders
    if (holder == null) {
        drawGradientFlicker(shape, phase, 1f, intensity, tint)
        return
    }
    val shader = holder.byRegion.getOrPut(shape.region) {
        try {
            RuntimeShader(FLAME_AGSL)
        } catch (e: Throwable) {
            null
        } ?: run {
            drawGradientFlicker(shape, phase, 1f, intensity, tint)
            return
        }
    }
    shader.setFloatUniform("time", phase)
    shader.setFloatUniform("intensity", intensity)
    shader.setFloatUniform("tint", tint.red, tint.green, tint.blue)
    drawPath(shape.path, ShaderBrush(shader), blendMode = BlendMode.Plus)
}

/**
 * Upward-drifting flame noise, orange (#FF8514), additive and low intensity. Built from three octaves of
 * periodic sine noise so it loops seamlessly every 2.6 s (time is 0..1).
 */
private const val FLAME_AGSL = """
uniform float time;
uniform float intensity;
uniform float3 tint;
float flame(float2 p, float t) {
    float y = p.y * 0.014 + t * 6.2831853;
    float n = 0.0;
    n += sin(p.x * 0.085 + y + sin(p.y * 0.04 - t * 12.5663706)) * 0.5;
    n += sin(p.x * 0.16 - y * 2.0 + 1.7) * 0.25;
    n += sin(p.x * 0.29 + y * 3.0 + 4.1) * 0.125;
    return n * 0.5 + 0.5;
}
half4 main(float2 fc) {
    float n = flame(fc, time);
    float a = smoothstep(0.52, 0.95, n) * intensity;
    return half4(half3(tint) * a, a);
}
"""

// ---------------------------------------------------------------- taps

@Composable
private fun TapTargets(
    shapes: BodyViewShapes,
    levels: Map<MuscleRegion, Int>,
    onGroupTap: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val s = maxWidth.value / shapes.width
        // Larger targets first, so smaller groups sit on top and win the tap.
        shapes.tapTargets.sortedByDescending { it.rect.width * it.rect.height }.forEach { target ->
            val level = FireLevel.fromLevel(groupLevel(target.group, levels))
            Box(
                Modifier
                    .offset((target.rect.left * s).dp, (target.rect.top * s).dp)
                    .size((target.rect.width * s).dp, (target.rect.height * s).dp)
                    .semantics { contentDescription = "${target.group.displayName}, ${level.displayName}" }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = { onGroupTap(target.group.id) },
                    ),
            )
        }
    }
}

/** The highest region level of a group. */
fun groupLevel(group: MuscleGroup, levels: Map<MuscleRegion, Int>): Int =
    group.regions.maxOfOrNull { levels[it] ?: 0 } ?: 0

@Preview(showBackground = true, backgroundColor = 0xFF050505, widthDp = 200, heightDp = 400)
@Composable
private fun FireBodyFrontPreview() {
    IgnisTheme {
        FireBody(
            view = FireBodyView.FRONT,
            levels = mapOf(MuscleRegion.CHEST_UPPER to 2, MuscleRegion.CHEST_MID to 4, MuscleRegion.CHEST_LOWER to 3, MuscleRegion.FRONT_DELTS to 4, MuscleRegion.BICEPS_LONG to 3),
            selectedGroup = "chest",
            onGroupTap = {},
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505, widthDp = 200, heightDp = 400)
@Composable
private fun FireBodyBackPreview() {
    IgnisTheme {
        FireBody(
            view = FireBodyView.BACK,
            levels = mapOf(MuscleRegion.LATS to 4, MuscleRegion.UPPER_BACK to 3, MuscleRegion.TRICEPS_LATERAL to 4, MuscleRegion.GLUTE_MAX to 3),
            selectedGroup = null,
            onGroupTap = null,
        )
    }
}