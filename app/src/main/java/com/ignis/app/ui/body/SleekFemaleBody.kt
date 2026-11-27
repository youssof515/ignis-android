package com.ignis.app.ui.body

import android.graphics.BlurMaskFilter
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ignis.app.core.designsystem.firemap.BodyMap
import com.ignis.app.core.designsystem.firemap.BodyPathsRepository
import com.ignis.app.core.designsystem.firemap.BodyViewShapes
import com.ignis.app.core.designsystem.firemap.FireBodyView
import com.ignis.app.core.designsystem.firemap.FireColors
import com.ignis.app.core.designsystem.firemap.RegionShape
import com.ignis.app.core.designsystem.firemap.drawFire
import com.ignis.app.core.designsystem.firemap.drawGradientFlicker
import com.ignis.app.core.designsystem.firemap.isReducedMotion
import com.ignis.app.core.designsystem.firemap.withClip
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.volume.Muscle
import com.ignis.app.domain.volume.MuscleRegion
import com.ignis.app.ui.theme.SleekBra
import com.ignis.app.ui.theme.SleekLeggings
import com.ignis.app.ui.theme.SleekRim
import com.ignis.app.ui.theme.SleekShoes
import com.ignis.app.ui.theme.SleekSkin
import com.ignis.app.ui.theme.SleekUnderlay
import com.ignis.app.ui.theme.VioletPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Which side of the body to draw: the side that has the exercise's highest-level region.
 * When that level appears on both sides (or nowhere), the front wins. Pure, for tests.
 */
fun pickSleekView(levels: Map<String, Int>, frontRegions: Set<String>, backRegions: Set<String>): FireBodyView {
    val top = levels.values.filter { it > 0 }.maxOrNull() ?: return FireBodyView.FRONT
    val topRegions = levels.filterValues { it == top }.keys
    return when {
        topRegions.any { it in frontRegions } -> FireBodyView.FRONT
        topRegions.any { it in backRegions } -> FireBodyView.BACK
        else -> FireBodyView.FRONT
    }
}

private fun BodyViewShapes.regionNames(): Set<String> = regions.mapTo(HashSet()) { it.region.serverValue }

fun BodyMap.sleekViewFor(levels: Map<String, Int>): FireBodyView =
    pickSleekView(levels, front.regionNames(), back.regionNames())

/** One path of the silhouette: its clothing color and its underlay stroke width (view units). */
private class SleekPart(val path: Path, val fill: Color, val stroke: Float, val clip: RegionShape?)

/** The parts of one view, sorted into clothing layers once. The Path objects are the shared ones from [BodyPathsRepository]. */
private class SleekLayers(shapes: BodyViewShapes, back: Boolean) {
    val parts: List<SleekPart>

    init {
        val legMuscles = setOf(Muscle.QUADRICEPS, Muscle.HAMSTRINGS, Muscle.GLUTES, Muscle.CALVES)
        val thighs = shapes.regions.filter { it.region.parent == Muscle.QUADRICEPS || it.region.parent == Muscle.HAMSTRINGS }
        val kneeY = thighs.maxOfOrNull { it.bounds.bottom } ?: (shapes.height * 0.65f)
        val hipY = shapes.regions.filter { it.region.parent in legMuscles }.minOfOrNull { it.bounds.top } ?: (shapes.height * 0.42f)
        val shoeLine = kneeY + 380f
        val all = shapes.baseBounds + shapes.regions.map { it.bounds }
        val minX = all.minOf { it.left }
        val maxX = all.maxOf { it.right }
        val handBand = (maxX - minX) * 0.15f

        val base = shapes.base.mapIndexed { i, path ->
            val b = shapes.baseBounds[i]
            val hand = b.center.x < minX + handBand || b.center.x > maxX - handBand
            val shoe = !hand && b.top >= shoeLine
            val legging = !hand && !shoe && b.center.y > hipY
            SleekPart(
                path = path,
                fill = when {
                    shoe -> SleekShoes
                    legging -> SleekLeggings
                    else -> SleekSkin
                },
                stroke = when {
                    hand -> 8f
                    b.center.y > hipY -> 20f
                    else -> 18f
                },
                clip = null,
            )
        }
        val bra = setOf(MuscleRegion.CHEST_UPPER, MuscleRegion.CHEST_MID, MuscleRegion.CHEST_LOWER) +
            (if (back) setOf(MuscleRegion.UPPER_BACK) else emptySet())
        val limbs = setOf(Muscle.BICEPS, Muscle.TRICEPS, Muscle.FRONT_DELTS, Muscle.SIDE_DELTS, Muscle.REAR_DELTS,
            Muscle.QUADRICEPS, Muscle.HAMSTRINGS, Muscle.CALVES)
        val regions = shapes.regions.map { shape ->
            SleekPart(
                path = shape.path,
                fill = when {
                    shape.region in bra -> SleekBra
                    shape.region.parent in legMuscles -> SleekLeggings
                    else -> SleekSkin
                },
                stroke = when (shape.region.parent) {
                    Muscle.FOREARMS -> 8f
                    in limbs -> 20f
                    else -> 18f
                },
                clip = shape,
            )
        }
        parts = base + regions
    }

    companion object {
        private val cache = HashMap<BodyViewShapes, SleekLayers>()

        @Synchronized
        fun of(shapes: BodyViewShapes, back: Boolean): SleekLayers = cache.getOrPut(shapes) { SleekLayers(shapes, back) }
    }
}

/** SleekFemaleBody for an exercise: its regions lit, on the side that shows its strongest region. */
@Composable
fun SleekFemaleBody(
    exercise: Exercise,
    modifier: Modifier = Modifier,
    crop: Crop = Crop.FULL,
    animated: Boolean = false,
) {
    SleekFemaleBody(exercise.regions, modifier, crop, animated)
}

/**
 * The IGNIS female fallback body (Mission 9H): a matte black silhouette in a sports bra and leggings with a violet rim,
 * and only the worked regions lit violet. Level 4 regions get the moving fire texture when [animated]
 * (never when the system asks for reduced motion).
 */
@Composable
fun SleekFemaleBody(
    levels: Map<String, Int>,
    modifier: Modifier = Modifier,
    crop: Crop = Crop.FULL,
    animated: Boolean = false,
    forcedView: FireBodyView? = null,
) {
    val context = LocalContext.current
    val bodyMap by produceState(BodyPathsRepository.cachedOrNull(Gender.FEMALE)) {
        value = BodyPathsRepository.cachedOrNull(Gender.FEMALE)
            ?: withContext(Dispatchers.Default) { BodyPathsRepository.load(context, Gender.FEMALE) }
    }
    val map = bodyMap
    if (map == null) {
        Box(modifier)
        return
    }
    val view = forcedView ?: remember(map, levels) { map.sleekViewFor(levels) }
    val shapes = map.view(view)
    val layers = remember(shapes) { SleekLayers.of(shapes, back = view == FireBodyView.BACK) }
    val byRegion = remember(levels) { levels.mapNotNull { (name, level) -> MuscleRegion.fromServer(name)?.let { it to level } }.toMap() }
    val rimRadiusPx = with(LocalDensity.current) { 9.dp.toPx() }
    val reduced = remember { isReducedMotion(context) }
    val moving = animated && !reduced && byRegion.values.any { it >= 4 }
    var phase = 0f
    var flicker = 1f
    if (moving) {
        val transition = rememberInfiniteTransition(label = "sleek-fire")
        val p by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "phase")
        val f by transition.animateFloat(0.85f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse), label = "flicker")
        phase = p
        flicker = f
    }
    val fire = VioletPalette.fire

    // The blurred rim is expensive; cropped thumbnails in scrolling lists get the cheap halo instead.
    val blurRim = crop == Crop.FULL
    Canvas(modifier.clipToBounds()) {
        val viewport = viewportFor(crop, shapes, byRegion, size.width / size.height)
        val s = size.width / viewport.width
        withTransform({
            translate(-viewport.left * s, -viewport.top * s)
            scale(s, s, pivot = Offset.Zero)
        }) {
            drawRim(layers, if (blurRim) rimRadiusPx / s else 0f) // g. rim glow, behind everything
            layers.parts.forEach { part -> // a. underlay fuses the parts into one silhouette
                drawPath(part.path, SleekUnderlay)
                drawPath(part.path, SleekUnderlay, style = Stroke(part.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            layers.parts.forEach { part -> // b-e. skin, leggings, sports bra, shoes
                val clip = part.clip
                if (clip == null) drawPath(part.path, part.fill) else withClip(clip) { drawPath(part.path, part.fill) }
            }
            val detail = Stroke(width = 1.2f / s) // f. detail lines, 1.2 px
            shapes.regions.forEach { shape -> drawPath(shape.path, Color.Black.copy(alpha = 0.35f), style = detail) }
            shapes.regions.forEach { shape -> // h. lit regions
                val level = byRegion[shape.region] ?: 0
                if (level <= 0) return@forEach
                drawFire(shape, level, 1f, s, fire, glowFactor = 0.5f)
                if (level >= 4 && moving) withClip(shape) { drawGradientFlicker(shape, phase, flicker, 0.45f, FireColors.tint(fire)) }
            }
        }
    }
}

/**
 * g. The violet rim: the whole silhouette in #B13BFF at 55% with a BlurMaskFilter, drawn behind the body.
 * A hardware canvas supports BlurMaskFilter from API 28; older phones (and list thumbnails, radius 0) get a soft unblurred halo.
 */
private fun DrawScope.drawRim(layers: SleekLayers, radius: Float) {
    if (Build.VERSION.SDK_INT < 28 || radius <= 0f) {
        layers.parts.forEach { drawPath(it.path, SleekRim.copy(alpha = 0.25f), style = Stroke(it.stroke + 10f, join = StrokeJoin.Round)) }
        return
    }
    drawIntoCanvas { canvas ->
        val fill = Paint().apply {
            color = SleekRim.copy(alpha = 0.55f)
            style = PaintingStyle.Fill
            asFrameworkPaint().maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
        }
        val stroke = Paint().apply {
            color = SleekRim.copy(alpha = 0.55f)
            style = PaintingStyle.Stroke
            strokeJoin = StrokeJoin.Round
            asFrameworkPaint().maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
        }
        layers.parts.forEach { part ->
            canvas.drawPath(part.path, fill)
            stroke.strokeWidth = part.stroke
            canvas.drawPath(part.path, stroke)
        }
    }
}
