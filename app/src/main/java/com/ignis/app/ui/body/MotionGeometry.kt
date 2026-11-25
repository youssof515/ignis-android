package com.ignis.app.ui.body

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.ignis.app.domain.model.Gender

enum class ArmSide { LEFT, RIGHT }

/**
 * The maths of the exercise motion, free of any drawing so it can be tested.
 * One cycle is t = 0..1: up to the top 0..0.34, hold 0.34..0.5, down 0.5..0.84, rest 0.84..1.
 */
object MotionGeometry {
    const val CYCLE_MS = 2600
    const val CURL_NUDGE = 12f
    const val RAISE_UP = 34f
    const val RAISE_NUDGE = 14f
    const val RAISE_DEGREES = 78f

    /** The reduced-motion frame: the top of the rep. */
    const val TOP_FRAME = 0.42f

    /** (x, y) scale of the forearm at the keyframes of a curl. Negative y = flipped up = the top of the curl. */
    val CURL_KEYFRAMES: List<Pair<Float, Float>> = listOf(
        1f to 1f,
        0.9f to 0.55f,
        0.72f to 0.02f,
        0.66f to -0.55f,
        0.64f to -0.86f,
    )

    /** Where each hand sits in the list of neutral (base) body paths of the FRONT view. */
    fun handIndices(gender: Gender?, side: ArmSide): IntRange = when (gender) {
        Gender.FEMALE -> if (side == ArmSide.LEFT) 8..13 else 14..19
        else -> if (side == ArmSide.LEFT) 17..22 else 23..28
    }

    /** A region on the left half of the body (smaller x) is the LEFT arm. */
    fun sideOf(bounds: Rect, bodyMidX: Float): ArmSide = if (bounds.center.x < bodyMidX) ArmSide.LEFT else ArmSide.RIGHT

    private fun towardBody(side: ArmSide, units: Float) = if (side == ArmSide.LEFT) units else -units

    /** The elbow: the top centre of that side's forearm, nudged 12 units toward the body. */
    fun curlPivot(forearm: Rect, side: ArmSide): Offset =
        Offset(forearm.center.x + towardBody(side, CURL_NUDGE), forearm.top)

    /** The shoulder: the top centre of that side's biceps, 34 units up and 14 toward the body. */
    fun raisePivot(biceps: Rect, side: ArmSide): Offset =
        Offset(biceps.center.x + towardBody(side, RAISE_NUDGE), biceps.top - RAISE_UP)

    /** 0 = rest, 1 = top of the rep, eased. */
    fun progress(t: Float): Float {
        val c = ((t % 1f) + 1f) % 1f
        fun smooth(x: Float) = x * x * (3f - 2f * x)
        return when {
            c < 0.34f -> smooth(c / 0.34f)
            c < 0.5f -> 1f
            c < 0.84f -> 1f - smooth((c - 0.5f) / 0.34f)
            else -> 0f
        }
    }

    /** The (x, y) scale of the curling forearm at time [t]. */
    fun curlScale(t: Float): Pair<Float, Float> {
        val p = progress(t) * (CURL_KEYFRAMES.size - 1)
        val i = p.toInt().coerceAtMost(CURL_KEYFRAMES.size - 2)
        val f = p - i
        val a = CURL_KEYFRAMES[i]
        val b = CURL_KEYFRAMES[i + 1]
        return (a.first + (b.first - a.first) * f) to (a.second + (b.second - a.second) * f)
    }

    /** Arm rotation in degrees: + (clockwise) for the left arm, - for the right, so both rise outward. */
    fun raiseAngle(t: Float, side: ArmSide): Float =
        progress(t) * RAISE_DEGREES * (if (side == ArmSide.LEFT) 1f else -1f)

    /** Alpha of the "burns hotter" overlay: 0, 0 until 0.15, 1 at 0.34, 1 until 0.5, 0 at 0.7. */
    fun pulseAlpha(t: Float): Float {
        val c = ((t % 1f) + 1f) % 1f
        return when {
            c < 0.15f -> 0f
            c < 0.34f -> (c - 0.15f) / 0.19f
            c < 0.5f -> 1f
            c < 0.7f -> 1f - (c - 0.5f) / 0.2f
            else -> 0f
        }
    }
}