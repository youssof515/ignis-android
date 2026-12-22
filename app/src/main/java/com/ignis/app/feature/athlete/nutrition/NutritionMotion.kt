package com.ignis.app.feature.athlete.nutrition

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import com.ignis.app.domain.nutrition.DaySummary
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * What the Food tab's kcal ring and macro bars animate to, and how ("E + C": sweep + count, staggered bars, pop).
 * Pure: no Compose state here, so the targets and timings are unit-tested. The screen keeps the animated values in
 * [NutritionAnimation] and reads them only in the draw phase (the centre number is the one Text that recomposes).
 */
internal object NutritionMotion {
    const val RING_MS = 750
    const val BAR_MS = 750
    /** The bars start when the ring is half way. */
    const val BAR_START_MS = RING_MS / 2
    const val BAR_STAGGER_MS = 130
    const val POP_MS = 320
    const val POP_SCALE = 1.15f
    /** Switching days: everything at once, quick, no pop. */
    const val DAY_SWITCH_MS = 350
    /**
     * First open: the logs and then the targets load in steps (two server calls on a cold start). Wait for the targets,
     * at most this long, so the ring fills once, with them. Offline (the load failed) it doesn't wait.
     */
    const val TARGETS_WAIT_MS = 2_500L

    /** Whether the first open should still wait for its data (see [TARGETS_WAIT_MS]). */
    fun waitForData(isLoading: Boolean, targetsKnown: Boolean, loadFailed: Boolean): Boolean =
        isLoading || (!targetsKnown && !loadFailed)

    /** Cubic ease-out. */
    val EaseOut = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

    /** The ring's fill for [consumedKcal] eaten against [targetKcal]: 0..1, full when over, empty without a target. */
    fun ringFraction(consumedKcal: Float, targetKcal: Int?): Float =
        if (targetKcal == null || targetKcal <= 0) 0f else (consumedKcal / targetKcal).coerceIn(0f, 1f)

    /** "Remove animations" (animator duration scale 0) means: jump straight to the final values. */
    fun shouldAnimate(animatorDurationScale: Float): Boolean = animatorDurationScale > 0f

    /**
     * Where the leading dot sits for a ring [fraction] (0 = top, clockwise). Null at 0 (no dot on an empty ring);
     * at or over target it sits at the top.
     */
    fun dotPosition(fraction: Float, center: Offset, radius: Float): Offset? {
        if (fraction <= 0f) return null
        val angle = Math.toRadians((-90.0 + 360.0 * fraction.coerceAtMost(1f)))
        return Offset(center.x + radius * cos(angle).toFloat(), center.y + radius * sin(angle).toFloat())
    }

    /** Full for a change on the same day (or the first open), quick when the day changed. */
    fun style(shownDate: LocalDate?, newDate: LocalDate): Style =
        if (shownDate != null && shownDate != newDate) Style.DAY_SWITCH else Style.FULL

    /** Delay before bar [index] (0 Protein, 1 Carbs, 2 Fat) starts, counted from the start of the ring. */
    fun barDelayMs(style: Style, index: Int): Int = when (style) {
        Style.FULL -> BAR_START_MS + index * BAR_STAGGER_MS
        Style.DAY_SWITCH -> 0
    }

    fun ringMs(style: Style): Int = if (style == Style.FULL) RING_MS else DAY_SWITCH_MS
    fun barMs(style: Style): Int = if (style == Style.FULL) BAR_MS else DAY_SWITCH_MS
    fun pops(style: Style): Boolean = style == Style.FULL

    /**
     * Where the kcal count starts. The ring only has a fill once there is a target, so when the target first appears
     * (first open: targets load after the logs) the ring fills from 0 and "kcal left" counts down from the target.
     * Otherwise it goes on from what is on screen now.
     */
    fun startConsumed(shown: NutritionFrame, currentConsumed: Float, to: NutritionFrame): Float =
        if (shown.targetKcal == null && to.targetKcal != null) 0f else currentConsumed

    /** The centre of the ring for [consumedKcal] (animated) against [targetKcal]. */
    fun center(consumedKcal: Float, targetKcal: Int?): Center {
        val eaten = consumedKcal.roundToInt()
        if (targetKcal == null) return Center(eaten, CenterLabel.EATEN)
        val left = targetKcal - eaten
        return if (left >= 0) Center(left, CenterLabel.LEFT) else Center(-left, CenterLabel.OVER)
    }

    enum class Style { FULL, DAY_SWITCH }
    enum class CenterLabel(val text: String) { EATEN("kcal eaten"), LEFT("kcal left"), OVER("kcal over") }
    data class Center(val number: Int, val label: CenterLabel)
}

/** The values the ring and bars show when nothing moves: what an animation starts from and goes to. */
@Immutable
internal data class NutritionFrame(
    val date: LocalDate?,
    val consumedKcal: Float,
    val targetKcal: Int?,
    val protein: Float,
    val carbs: Float,
    val fat: Float,
) {
    /** Same picture on screen (the date alone doesn't move anything). */
    fun sameValues(other: NutritionFrame): Boolean =
        consumedKcal == other.consumedKcal && targetKcal == other.targetKcal &&
            protein == other.protein && carbs == other.carbs && fat == other.fat

    companion object {
        /** Before anything was shown: the first open fills from here. */
        val EMPTY = NutritionFrame(null, 0f, null, 0f, 0f, 0f)

        fun of(date: LocalDate, summary: DaySummary) = NutritionFrame(
            date = date,
            consumedKcal = summary.consumed.kcal.toFloat(),
            targetKcal = summary.targets?.kcal,
            protein = summary.proteinFraction(),
            carbs = summary.carbsFraction(),
            fat = summary.fatFraction(),
        )
    }
}
