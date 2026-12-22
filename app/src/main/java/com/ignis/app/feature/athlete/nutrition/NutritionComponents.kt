package com.ignis.app.feature.athlete.nutrition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ignis.app.domain.nutrition.DaySummary
import com.ignis.app.domain.nutrition.FoodLog
import com.ignis.app.domain.nutrition.LogSource
import com.ignis.app.ui.theme.AccentLight
import com.ignis.app.ui.theme.EmberRed
import com.ignis.app.ui.theme.EmberRedText
import com.ignis.app.ui.theme.GlassBorder
import com.ignis.app.ui.theme.GlassBorderSoft
import com.ignis.app.ui.theme.GlassSurface
import com.ignis.app.ui.theme.TextMuted
import com.ignis.app.ui.theme.TextSecondary
import kotlin.math.roundToInt

internal fun fmtG(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)
internal fun fmtKcal(v: Double): String = v.roundToInt().toString()

/** "150 g · 205 kcal · P 12 g" or, for a quick add, "205 kcal · P 12 g". */
internal fun FoodLog.subtitle(): String {
    val amount = grams?.let { "${fmtG(it)} g · " }.orEmpty()
    return "$amount${fmtKcal(macros.kcal)} kcal · P ${fmtG(macros.proteinG)} g"
}

/**
 * The kcal ring. The arc is drawn in the draw phase from a ready 0..1 fraction (computed in the ViewModel's summary),
 * nothing is measured or animated per frame. Over target the ring is simply full; the centre text shows the amount over.
 */
@Composable
fun KcalRing(summary: DaySummary, modifier: Modifier = Modifier, size: Dp = 176.dp) {
    val left = summary.kcalLeft
    val fraction = summary.kcalFraction()
    val track = GlassBorderSoft
    val accent = EmberRed
    val light = AccentLight
    val description = when {
        left == null -> "${fmtKcal(summary.consumed.kcal)} kcal eaten, no target set"
        left >= 0 -> "${fmtKcal(summary.consumed.kcal)} of ${summary.targets?.kcal} kcal eaten, $left kcal left"
        else -> "${fmtKcal(summary.consumed.kcal)} of ${summary.targets?.kcal} kcal eaten, ${-left} kcal over"
    }
    Box(modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 16.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
            if (fraction > 0f) {
                drawArc(
                    brush = androidx.compose.ui.graphics.Brush.sweepGradient(listOf(light, accent, light), center = center),
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                left == null -> {
                    Text(fmtKcal(summary.consumed.kcal), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text("kcal eaten", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                left >= 0 -> {
                    Text("$left", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text("kcal left", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text("${fmtKcal(summary.consumed.kcal)} / ${summary.targets?.kcal}", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                }
                else -> {
                    Text("${-left}", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                    Text("kcal over", style = MaterialTheme.typography.labelSmall, color = EmberRedText)
                    Text("${fmtKcal(summary.consumed.kcal)} / ${summary.targets?.kcal}", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                }
            }
        }
    }
}

/** Protein / Carbs / Fat as three bars in the theme colours (accent, light accent, soft accent). Over target: "12 g over", not an error colour. */
@Composable
fun MacroBars(summary: DaySummary, modifier: Modifier = Modifier) {
    val t = summary.targets
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MacroBar("Protein", summary.consumed.proteinG, t?.proteinG, summary.proteinFraction(), EmberRed)
        MacroBar("Carbs", summary.consumed.carbsG, t?.carbsG, summary.carbsFraction(), AccentLight)
        MacroBar("Fat", summary.consumed.fatG, t?.fatG, summary.fatFraction(), EmberRedText)
    }
}

@Composable
private fun MacroBar(label: String, eaten: Double, target: Int?, fraction: Float, color: Color) {
    val over = if (target != null && eaten > target) eaten - target else null
    val text = when {
        target == null -> "${fmtG(eaten)} g"
        over != null -> "${fmtG(over)} g over"
        else -> "${fmtG(eaten)} / $target g"
    }
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "$label ${if (target == null) "${fmtG(eaten)} grams" else "${fmtG(eaten)} of $target grams"}" }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier.fillMaxWidth().height(8.dp).drawBehind {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(GlassBorderSoft, cornerRadius = r)
                if (fraction > 0f) drawRoundRect(color, size = Size(size.width * fraction, size.height), cornerRadius = r)
            },
        )
    }
}

/** The meal card's "Scan" button with its Beta chip. Disabled offline (the Food tab then says "Scanning needs internet."). */
@Composable
internal fun ScanButton(enabled: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = if (enabled) "Scan a meal photo, beta" else "Scan, needs internet" },
    ) {
        Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = if (enabled) EmberRedText else TextMuted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Scan", color = if (enabled) EmberRedText else TextMuted, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(6.dp))
        Text(
            "BETA",
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) EmberRedText else TextMuted,
            modifier = Modifier.background(GlassSurface, BetaShape).border(1.dp, GlassBorder, BetaShape).padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private val BetaShape = RoundedCornerShape(50)

/** A log's name; a log made with the scanner gets a small camera icon (the athlete's Food tab and the coach's read-only view). */
@Composable
fun LogTitle(log: FoodLog, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(log.foodName, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
        if (log.source == LogSource.SCAN) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Filled.PhotoCamera, contentDescription = "Logged with the food scanner", tint = TextSecondary, modifier = Modifier.size(16.dp))
        }
    }
}
