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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
        val s = size.width / 24f
        scale(s, s, pivot = Offset.Zero) {
            if (on) {
                drawIntoCanvas { canvas ->
                    val paint = Paint().apply {
                        color = palette.fire.glow.copy(alpha = 0.8f)
                        asFrameworkPaint().maskFilter = BlurMaskFilter(1.6f, BlurMaskFilter.Blur.NORMAL)
                    }
                    canvas.drawPath(path, paint)
                }
            }
            drawPath(path, if (on) palette.accent else FlameOff)
        }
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