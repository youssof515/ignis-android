package com.ignis.app.feature.athlete.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.GlassBorderSoft

/** Vertical bars, the last one (this week) in the full accent. Bars are scaled to [max]. */
@Composable
fun BarChart(values: List<Double>, max: Double, description: String, modifier: Modifier = Modifier) {
    val accent = EmberRed
    val soft = EmberRed.copy(alpha = 0.4f)
    val grid = GlassBorderSoft
    Box(modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            if (values.isEmpty()) return@Canvas
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
            val slot = size.width / values.size
            val barW = slot * 0.62f
            values.forEachIndexed { i, v ->
                val h = if (v <= 0.0) 3.dp.toPx() else ((v / max).toFloat() * (size.height - 6.dp.toPx())).coerceAtLeast(6.dp.toPx())
                drawRoundRect(
                    color = if (i == values.lastIndex) accent else soft,
                    topLeft = Offset(i * slot + (slot - barW) / 2f, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }
    }
}

/**
 * A line with dots over evenly spaced points (sessions, not calendar days: the x axis is "n-th workout").
 * [min]/[max] set the y scale; a single point is drawn as one dot.
 */
@Composable
fun LineChart(values: List<Double>, min: Double, max: Double, description: String, modifier: Modifier = Modifier) {
    val accent = EmberRed
    val fillTop = EmberRed.copy(alpha = 0.28f)
    val grid = GlassBorderSoft
    val dot = EmberRedText
    Box(modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            if (values.isEmpty()) return@Canvas
            val pad = 8.dp.toPx()
            val w = size.width - pad * 2
            val h = size.height - pad * 2
            val range = (max - min).takeIf { it > 1e-9 } ?: 1.0
            fun x(i: Int) = if (values.size == 1) size.width / 2f else pad + w * i / (values.size - 1)
            fun y(v: Double) = pad + h - ((v - min) / range).toFloat() * h
            listOf(0f, 0.5f, 1f).forEach { f ->
                val gy = pad + h * f
                drawLine(grid, Offset(pad, gy), Offset(size.width - pad, gy), strokeWidth = 1.5f)
            }
            if (values.size > 1) {
                val line = Path().apply {
                    moveTo(x(0), y(values[0]))
                    for (i in 1 until values.size) lineTo(x(i), y(values[i]))
                }
                val area = Path().apply {
                    addPath(line)
                    lineTo(x(values.lastIndex), size.height - pad)
                    lineTo(x(0), size.height - pad)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(fillTop, Color.Transparent), startY = pad, endY = size.height))
                drawPath(line, accent, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            }
            values.forEachIndexed { i, v ->
                drawCircle(dot, radius = 4.5.dp.toPx(), center = Offset(x(i), y(v)))
            }
        }
    }
}
