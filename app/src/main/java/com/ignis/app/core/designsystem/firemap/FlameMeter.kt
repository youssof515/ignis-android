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

/** Four flames; the first [level] are lit (red with a glow), the rest are dark grey. */
@Composable
fun FlameMeter(level: Int, modifier: Modifier = Modifier, size: Dp = 24.dp, total: Int = 4) {
    val lit = level.coerceIn(0, total)
    val path = remember { PathParser().parsePathString(FLAME_PATH).toPath() }
    Row(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "$lit of $total flames" },
    ) {
        repeat(total) { index ->
            Flame(path, on = index < lit, modifier = Modifier.padding(end = 4.dp).size(size))
        }
    }
}

@Composable
private fun Flame(path: Path, on: Boolean, modifier: Modifier) {
    val palette = LocalIgnisPalette.current
    Canvas(modifier.clearAndSetSemantics { }) {
        if (on) {
            // The glow is a blur: drawing it live costs a GPU blur per flame per frame while a list scrolls.
            // It is rendered once per size and colour into a shared bitmap; rows just draw the bitmap.
            val sizePx = size.width.toInt().coerceAtLeast(1)
            val bitmap = LitFlameCache.get(sizePx, palette.fire.glow.copy(alpha = 0.8f), palette.accent)
            val pad = (bitmap.width - sizePx) / 2
            drawImage(bitmap, topLeft = Offset(-pad.toFloat(), -pad.toFloat()))
        } else {
            val s = size.width / 24f
            scale(s, s, pivot = Offset.Zero) { drawPath(path, FlameOff) }
        }
    }
}

/** Pre-rendered lit flames (flame + blurred glow), shared by every FlameMeter. Key: size in px and the two colours. */
internal object LitFlameCache {
    private val cache = object : android.util.LruCache<Triple<Int, Int, Int>, ImageBitmap>(24) {}
    private val flame by lazy { PathParser().parsePathString(FLAME_PATH).toPath() }

    fun get(sizePx: Int, glow: Color, fill: Color): ImageBitmap {
        val key = Triple(sizePx, glow.toArgb(), fill.toArgb())
        cache.get(key)?.let { return it }
        // Room around the flame for the glow to spread.
        val pad = (sizePx / 6).coerceAtLeast(2)
        val full = sizePx + 2 * pad
        val bitmap = android.graphics.Bitmap.createBitmap(full, full, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val s = sizePx / 24f
        canvas.translate(pad.toFloat(), pad.toFloat())
        canvas.scale(s, s)
        val androidPath = flame.asAndroidPath()
        canvas.drawPath(androidPath, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = glow.toArgb()
            maskFilter = BlurMaskFilter(1.6f, BlurMaskFilter.Blur.NORMAL)
        })
        canvas.drawPath(androidPath, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = fill.toArgb() })
        val image = bitmap.asImageBitmap().also { it.prepareToDraw() }
        cache.put(key, image)
        return image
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