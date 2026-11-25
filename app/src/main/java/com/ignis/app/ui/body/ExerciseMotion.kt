package com.ignis.app.ui.body

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ignis.app.core.designsystem.firemap.BodyMap
import com.ignis.app.core.designsystem.firemap.BodyPathsRepository
import com.ignis.app.core.designsystem.firemap.BodyViewShapes
import com.ignis.app.core.designsystem.firemap.RegionShape
import com.ignis.app.core.designsystem.firemap.drawFire
import com.ignis.app.core.designsystem.firemap.drawRegion
import com.ignis.app.core.designsystem.firemap.isReducedMotion
import com.ignis.app.domain.model.Exercise
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.Motion
import com.ignis.app.domain.volume.MuscleRegion
import com.ignis.app.ui.theme.AshColor
import com.ignis.app.ui.theme.BodyBaseFill
import com.ignis.app.ui.theme.BodyBaseStroke
import com.ignis.app.ui.theme.EmberBlack
import com.ignis.app.ui.theme.LocalIgnisPalette
import com.ignis.app.ui.theme.TextPrimary
import com.ignis.app.ui.theme.TextSecondary
import com.ignis.app.ui.theme.FirePalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The parts of the front body that move in a curl or a raise, split into the left arm, the right arm and the rest. */
private class Arm(
    val regions: List<RegionShape>,
    val hands: List<Path>,
    val pivot: Offset,
    val handCentre: Offset,
)

private class Rig(
    val staticBase: List<Path>,
    val staticRegions: List<RegionShape>,
    val arms: List<Pair<ArmSide, Arm>>,
)

private fun buildRig(shapes: BodyViewShapes, motion: Motion, gender: Gender?): Rig {
    val mid = shapes.width / 2f
    val movingGroups = when (motion) {
        Motion.CURL -> setOf("forearms")
        Motion.RAISE -> setOf("forearms", "biceps", "triceps")
        Motion.NONE -> emptySet()
    }
    val moving = shapes.regions.filter { it.group.id in movingGroups }
    val handRanges = ArmSide.entries.associateWith { side ->
        MotionGeometry.handIndices(gender, side).filter { it in shapes.base.indices }
    }
    val handIndexSet = handRanges.values.flatten().toSet()

    val arms = ArmSide.entries.mapNotNull { side ->
        val own = moving.filter { MotionGeometry.sideOf(it.bounds, mid) == side }
        val hands = handRanges.getValue(side)
        if (own.isEmpty() || hands.isEmpty()) return@mapNotNull null
        val pivotRegions = when (motion) {
            Motion.CURL -> own.filter { it.group.id == "forearms" }
            else -> own.filter { it.group.id == "biceps" }
        }.ifEmpty { own }
        val box = Rect(
            pivotRegions.minOf { it.bounds.left }, pivotRegions.minOf { it.bounds.top },
            pivotRegions.maxOf { it.bounds.right }, pivotRegions.maxOf { it.bounds.bottom },
        )
        val pivot = if (motion == Motion.CURL) MotionGeometry.curlPivot(box, side) else MotionGeometry.raisePivot(box, side)
        val handBounds = hands.map { shapes.baseBounds[it] }
        val handBox = Rect(
            handBounds.minOf { it.left }, handBounds.minOf { it.top }, handBounds.maxOf { it.right }, handBounds.maxOf { it.bottom },
        )
        side to Arm(own, hands.map { shapes.base[it] }, pivot, handBox.center)
    }
    return Rig(
        staticBase = shapes.base.filterIndexed { i, _ -> i !in handIndexSet },
        staticRegions = shapes.regions.filter { it !in moving },
        arms = arms,
    )
}

/**
 * The front body doing the exercise in a loop (2.6 s): a curl bends each forearm up at the elbow, a raise lifts
 * each arm sideways to shoulder height. The muscles at level 3 burn hotter at the top of the rep. With
 * "Remove animations" on, the top of the rep is shown still.
 */
@Composable
fun ExerciseMotion(exercise: Exercise, gender: Gender?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val fire = LocalIgnisPalette.current.fire
    val bodyMap by produceState<BodyMap?>(BodyPathsRepository.cachedOrNull(gender), gender) {
        value = BodyPathsRepository.cachedOrNull(gender)
            ?: withContext(Dispatchers.Default) { BodyPathsRepository.load(context, gender) }
    }
    val map = bodyMap
    if (map == null || exercise.motion == Motion.NONE) {
        Box(modifier)
        return
    }
    val shapes = map.front
    val levels = remember(exercise.regions) {
        exercise.regions.mapNotNull { (name, level) -> MuscleRegion.fromServer(name)?.let { it to level } }.toMap()
    }
    val rig = remember(shapes, exercise.motion, gender) { buildRig(shapes, exercise.motion, gender) }

    val reduceMotion = remember { isReducedMotion(context) }
    val transition = rememberInfiniteTransition(label = "motion")
    val animated by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(MotionGeometry.CYCLE_MS, easing = LinearEasing)), label = "t")
    val time: () -> Float = if (reduceMotion) ({ MotionGeometry.TOP_FRAME }) else ({ animated })

    BoxWithConstraints(modifier.clipToBounds()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val viewport = remember(shapes, widthPx, heightPx) {
            upperViewport(shapes.width, shapes.height, widthPx / heightPx)
        }
        val s = widthPx / viewport.width
        val hot = remember(levels) { levels.any { it.value == 3 } }

        fun DrawScope.inViewport(block: DrawScope.() -> Unit) = withTransform({
            translate(-viewport.left * s, -viewport.top * s)
            scale(s, s, pivot = Offset.Zero)
        }, block)

        // 1. Everything that does not move: still, drawn once into a texture.
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            inViewport {
                rig.staticBase.forEach { drawBase(it) }
                rig.staticRegions.forEach { drawRegion(it, AshColor) }
                rig.staticRegions.forEach { shape ->
                    val level = levels[shape.region] ?: 0
                    if (level > 0) drawFire(shape, level, 1f, s, fire, glowFactor = 0.5f)
                }
            }
        }
        if (hot) {
            Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = MotionGeometry.pulseAlpha(time()) }) {
                inViewport { drawHot(rig.staticRegions, levels, s, fire) }
            }
        }

        // 2. The moving arms: each is a cached layer that is only transformed (scaled or rotated) every frame.
        rig.arms.forEach { (side, arm) ->
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val originX = (arm.pivot.x - viewport.left) * s
                    val originY = (arm.pivot.y - viewport.top) * s
                    transformOrigin = TransformOrigin(originX / size.width, originY / size.height)
                    val t = time()
                    if (exercise.motion == Motion.CURL) {
                        val (sx, sy) = MotionGeometry.curlScale(t)
                        scaleX = sx
                        scaleY = sy
                    } else {
                        rotationZ = MotionGeometry.raiseAngle(t, side)
                    }
                },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    inViewport {
                        arm.hands.forEach { drawBase(it) }
                        arm.regions.forEach { drawRegion(it, AshColor) }
                        arm.regions.forEach { shape ->
                            val level = levels[shape.region] ?: 0
                            if (level > 0) drawFire(shape, level, 1f, s, fire, glowFactor = 0.5f)
                        }
                        drawDumbbell(exercise.motion, arm.handCentre)
                    }
                }
                if (hot) {
                    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = MotionGeometry.pulseAlpha(time()) }) {
                        inViewport { drawHot(arm.regions, levels, s, fire) }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawBase(path: Path) {
    drawPath(path, BodyBaseFill)
    drawPath(path, BodyBaseStroke, style = Stroke(width = 1.5f))
}

/** Level-3 regions drawn again at level 4: the overlay that fades in at the top of the rep. */
private fun DrawScope.drawHot(regions: List<RegionShape>, levels: Map<MuscleRegion, Int>, s: Float, fire: FirePalette) {
    regions.forEach { shape ->
        if ((levels[shape.region] ?: 0) == 3) drawFire(shape, 4, 1f, s, fire, glowFactor = 0.5f)
    }
}

/** A curl holds the dumbbell sideways (a bar with two plates); a raise shows it end-on (a disc). */
private fun DrawScope.drawDumbbell(motion: Motion, hand: Offset) {
    if (motion == Motion.CURL) {
        drawLine(TextSecondary, Offset(hand.x - 32f, hand.y), Offset(hand.x + 32f, hand.y), strokeWidth = 7f)
        listOf(-30f, 30f).forEach { dx ->
            drawRoundRect(TextPrimary, Offset(hand.x + dx - 6f, hand.y - 18f), Size(12f, 36f), CornerRadius(4f, 4f))
        }
    } else {
        drawCircle(TextPrimary, radius = 30f, center = hand)
        drawCircle(EmberBlack, radius = 10f, center = hand)
    }
}