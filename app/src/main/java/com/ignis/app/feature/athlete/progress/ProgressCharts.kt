package com.ignis.app.feature.athlete.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ignis.app.ui.theme.AccentLight
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.GlassBorderSoft
import com.ignis.app.ui.theme.TrackGrey

/*
 * Chart composables only draw: all positions arrive precomputed (0..1) in an immutable data object built by ChartBuilder.
 * Reads of the data happen inside the Canvas draw lambda, so a recomposition never recomputes anything.
 */

/** Vertical bars, the last one (this week) in the full accent. */
@Composable
fun BarChart(data: BarsData, modifier: Modifier = Modifier) {
    val accent = EmberRed
    val soft = EmberRed.copy(alpha = 0.4f)
    val grid = GlassBorderSoft
    Box(modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = data.description }) {
        Canvas(Modifier.fillMaxSize()) {
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
            val n = data.fractions.size
            if (n == 0) return@Canvas
            val slot = size.width / n
            val barW = slot * 0.62f
            val minH = 4.dp.toPx()
            data.fractions.forEachIndexed { i, f ->
                val h = if (f <= 0f) 3.dp.toPx() else (f * (size.height - 6.dp.toPx())).coerceAtLeast(minH)
                drawRoundRect(
                    color = if (i == n - 1) accent else soft,
                    topLeft = Offset(i * slot + (slot - barW) / 2f, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
            }
        }
    }
}

/** One line with dots (body weight). */
@Composable
fun LineChart(data: LineData, modifier: Modifier = Modifier) {
    val accent = EmberRed
    val fillTop = EmberRed.copy(alpha = 0.28f)
    val grid = GlassBorderSoft
    val dot = EmberRedText
    Box(modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = data.description }) {
        Canvas(Modifier.fillMaxSize()) {
            val pad = 8.dp.toPx()
            drawGrid(grid, pad)
            val n = data.ys.size
            if (n == 0) return@Canvas
            val w = size.width - pad * 2
            val h = size.height - pad * 2
            fun x(i: Int) = if (n == 1) size.width / 2f else pad + w * i / (n - 1)
            fun y(f: Float) = pad + h - f * h
            if (n > 1) {
                val line = Path().apply {
                    moveTo(x(0), y(data.ys[0]))
                    for (i in 1 until n) lineTo(x(i), y(data.ys[i]))
                }
                val area = Path().apply {
                    addPath(line)
                    lineTo(x(n - 1), size.height - pad)
                    lineTo(x(0), size.height - pad)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(fillTop, Color.Transparent), startY = pad, endY = size.height))
                drawPath(line, accent, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            }
            // Many points: dots only on the ends, so a 90-day chart stays clean.
            data.ys.forEachIndexed { i, f -> if (n <= 12 || i == 0 || i == n - 1) drawCircle(dot, 4.5.dp.toPx(), Offset(x(i), y(f))) }
        }
    }
}

/**
 * The exercise trend: a thick e1RM line, a thinner top-weight line, a trophy ring on the record session and a tap
 * target per session ([selected] shows a vertical marker; the text for it is shown by the caller).
 */
@Composable
fun TrendChart(data: TrendChartData, selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val thick = EmberRed
    val thin = AccentLight.copy(alpha = 0.8f)
    val grid = GlassBorderSoft
    val marker = TrackGrey
    val trophy = Color(0xFFFFC857)
    Box(
        modifier
            .fillMaxWidth()
            .height(170.dp)
            .semantics { contentDescription = data.description }
            .pointerInput(data) {
                detectTapGestures { tap ->
                    val pad = 12.dp.toPx()
                    val w = size.width - pad * 2
                    var best = 0
                    var bestD = Float.MAX_VALUE
                    data.xs.forEachIndexed { i, fx ->
                        val d = kotlin.math.abs(pad + w * fx - tap.x)
                        if (d < bestD) { bestD = d; best = i }
                    }
                    onSelect(best)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val pad = 12.dp.toPx()
            drawGrid(grid, pad)
            val n = data.xs.size
            if (n == 0) return@Canvas
            val w = size.width - pad * 2
            val h = size.height - pad * 2
            fun x(i: Int) = pad + w * data.xs[i]
            fun y(f: Float) = pad + h - f * h
            selected?.takeIf { it in 0 until n }?.let { drawLine(marker, Offset(x(it), pad), Offset(x(it), size.height - pad), strokeWidth = 2.dp.toPx()) }
            fun line(values: List<Float?>, color: Color, width: Float) {
                val path = Path()
                var open = false
                values.forEachIndexed { i, f ->
                    if (f == null) { open = false; return@forEachIndexed }
                    if (!open) { path.moveTo(x(i), y(f)); open = true } else path.lineTo(x(i), y(f))
                }
                drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round))
                values.forEachIndexed { i, f -> if (f != null) drawCircle(color, width * 1.3f, Offset(x(i), y(f))) }
            }
            line(data.top, thin, 1.5.dp.toPx())
            line(data.e1rm, thick, 3.dp.toPx())
            data.prIndex?.let { i ->
                val f = data.e1rm.getOrNull(i) ?: data.top.getOrNull(i)
                if (f != null) {
                    drawCircle(trophy, 8.dp.toPx(), Offset(x(i), y(f)))
                    drawCircle(Color.Black, 3.dp.toPx(), Offset(x(i), y(f)))
                }
            }
        }
    }
}

private fun DrawScope.drawGrid(color: Color, pad: Float) {
    listOf(0f, 0.5f, 1f).forEach { f ->
        val gy = pad + (size.height - pad * 2) * f
        drawLine(color, Offset(pad, gy), Offset(size.width - pad, gy), strokeWidth = 1.5f)
    }
}

/** The consistency grid: [rows] weeks x 7 days. Filled accent dot = trained, faint ring = rest day, nothing = future. */
@Composable
fun ConsistencyGrid(rows: List<List<Boolean?>>, description: String, modifier: Modifier = Modifier) {
    val on = EmberRed
    val off = TrackGrey
    Box(modifier.fillMaxWidth().height((rows.size * 22).dp).semantics { contentDescription = description }) {
        Canvas(Modifier.fillMaxSize()) {
            if (rows.isEmpty()) return@Canvas
            val rowH = size.height / rows.size
            val colW = size.width / 7f
            val r = (minOf(rowH, colW) * 0.3f)
            rows.forEachIndexed { ri, row ->
                row.forEachIndexed { ci, v ->
                    val c = Offset(colW * (ci + 0.5f), rowH * (ri + 0.5f))
                    when (v) {
                        true -> drawCircle(on, r, c)
                        false -> drawCircle(off, r * 0.8f, c)
                        null -> Unit
                    }
                }
            }
        }
    }
}
