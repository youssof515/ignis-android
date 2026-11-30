package com.ignis.app.core.designsystem.firemap

import android.graphics.BlurMaskFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.FlameOff
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.LocalIgnisPalette

/** A flame outline in a 24 x 24 box (vector path, not an emoji). */
internal const val FLAME_PATH =
    "M12,2 C12,2 5,9 5,14.5 C5,18.6 8.1,22 12,22 C15.9,22 19,18.6 19,14.5 C19,12.3 18,10.4 16.6,8.9 " +
        "C16.5,10.7 15.5,12 14,12.4 C14.6,9.2 13.6,5 12,2 Z"

/**
 * [total] flames; the first [level] are lit (accent with a glow), the rest dark grey.
 * The whole meter is ONE cached bitmap per (level, total, size, colours): a list row makes one draw call, and nothing
 * is re-rasterised or re-blurred while the list scrolls.
 */
@Composable
fun FlameMeter(level: Int, modifier: Modifier = Modifier, size: Dp = 24.dp, total: Int = 4) {
    val lit = level.coerceIn(0, total)
    val palette = LocalIgnisPalette.current
    val gap = 4.dp
    Canvas(
        modifier
            .size(width = (size + gap) * total, height = size)
            .semantics { contentDescription = "$lit of $total flames" },
    ) {
        val sizePx = size.toPx().toInt().coerceAtLeast(1)
        val gapPx = gap.toPx().toInt()
        val meter = MeterCache.get(lit, total, sizePx, gapPx, palette.fire.glow.copy(alpha = 0.8f), palette.accent)
        drawImage(meter.bitmap, topLeft = Offset(-meter.pad.toFloat(), -meter.pad.toFloat()))
    }
}

internal object MeterCache {
    class Meter(val bitmap: ImageBitmap, val pad: Int)

    private data class Key(val lit: Int, val total: Int, val size: Int, val gap: Int, val glow: Int, val fill: Int)

    private val cache = object : android.util.LruCache<Key, Meter>(32) {}
    private val flame by lazy { PathParser().parsePathString(FLAME_PATH).toPath().asAndroidPath() }

    fun get(lit: Int, total: Int, sizePx: Int, gapPx: Int, glow: Color, fill: Color): Meter {
        val key = Key(lit, total, sizePx, gapPx, glow.toArgb(), fill.toArgb())
        cache.get(key)?.let { return it }
        val pad = (sizePx / 6).coerceAtLeast(2) // room for the glow
        val width = total * (sizePx + gapPx) + 2 * pad
        val bitmap = android.graphics.Bitmap.createBitmap(width, sizePx + 2 * pad, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val glowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = glow.toArgb()
            maskFilter = BlurMaskFilter(1.6f, BlurMaskFilter.Blur.NORMAL)
        }
        val onPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fill.toArgb() }
        val offPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = FlameOff.toArgb() }
        val s = sizePx / 24f
        repeat(total) { i ->
            canvas.save()
            canvas.translate((pad + i * (sizePx + gapPx)).toFloat(), pad.toFloat())
            canvas.scale(s, s)
            if (i < lit) {
                canvas.drawPath(flame, glowPaint)
                canvas.drawPath(flame, onPaint)
            } else {
                canvas.drawPath(flame, offPaint)
            }
            canvas.restore()
        }
        val meter = Meter(bitmap.asImageBitmap().also { it.prepareToDraw() }, pad)
        cache.put(key, meter)
        return meter
    }
}
@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun FlameMeterPreview() {
    IgnisTheme {
        Row(Modifier.padding(16.dp)) {
            FlameMeter(level = 0)
            FlameMeter(level = 2, modifier = Modifier.padding(start = 12.dp))
            FlameMeter(level = 4, modifier = Modifier.padding(start = 12.dp))
        }
    }
}