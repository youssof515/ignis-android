package com.ignis.app.ui.body

import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max

enum class Crop {
    /** Zoom to the regions the exercise works hardest (level 3 and 4). */
    TARGETS,

    /** Head to hips. */
    UPPER,

    /** The whole body. */
    FULL,
}

/** Units of the body drawing. */
object CropRules {
    const val PADDING = 60f
    const val MIN_WIDTH = 330f
    /** A target this close to the midline (as a share of the body width) is centred, so both sides show. */
    const val CENTRE_ZONE = 0.35f
    const val UPPER_SHARE = 0.55f
}

/**
 * The part of the body drawing (a rectangle in view units) to show in a box of the given [aspect] (width / height).
 *
 * [targets] are the bounds of the regions to show. They are padded by 60 units; the result is at least 330 units wide.
 * If the targets are within 35% of the body width from the body midline, the view is centred on the midline and made
 * wide enough for both sides. The result always contains every target, and stays inside the drawing when it fits.
 */
fun cropViewport(
    targets: List<Rect>,
    bodyWidth: Float,
    bodyHeight: Float,
    aspect: Float,
): Rect {
    if (targets.isEmpty()) return fitAspect(Rect(0f, 0f, bodyWidth, bodyHeight), bodyWidth, bodyHeight, aspect)
    val padded = Rect(
        targets.minOf { it.left } - CropRules.PADDING,
        targets.minOf { it.top } - CropRules.PADDING,
        targets.maxOf { it.right } + CropRules.PADDING,
        targets.maxOf { it.bottom } + CropRules.PADDING,
    )
    val mid = bodyWidth / 2f
    var left = padded.left
    var right = padded.right
    if (abs(padded.center.x - mid) <= bodyWidth * CropRules.CENTRE_ZONE) {
        val half = max(mid - padded.left, padded.right - mid)
        left = mid - half
        right = mid + half
    }
    if (right - left < CropRules.MIN_WIDTH) {
        val c = (left + right) / 2f
        left = c - CropRules.MIN_WIDTH / 2f
        right = c + CropRules.MIN_WIDTH / 2f
    }
    return fitAspect(Rect(left, padded.top, right, padded.bottom), bodyWidth, bodyHeight, aspect)
}

fun upperViewport(bodyWidth: Float, bodyHeight: Float, aspect: Float): Rect =
    fitAspect(Rect(0f, 0f, bodyWidth, bodyHeight * CropRules.UPPER_SHARE), bodyWidth, bodyHeight, aspect)

fun fullViewport(bodyWidth: Float, bodyHeight: Float, aspect: Float): Rect =
    fitAspect(Rect(0f, 0f, bodyWidth, bodyHeight), bodyWidth, bodyHeight, aspect)

/** Grows [want] (never shrinks it) to [aspect], keeping its centre, then slides it back inside the drawing if it fits. */
internal fun fitAspect(want: Rect, bodyWidth: Float, bodyHeight: Float, aspect: Float): Rect {
    var w = want.width
    var h = want.height
    if (w / h < aspect) w = h * aspect else h = w / aspect
    val cx = want.center.x
    val cy = want.center.y
    var left = cx - w / 2f
    var top = cy - h / 2f
    if (w <= bodyWidth) left = left.coerceIn(0f, bodyWidth - w)
    if (h <= bodyHeight) top = top.coerceIn(0f, bodyHeight - h)
    return Rect(left, top, left + w, top + h)
}