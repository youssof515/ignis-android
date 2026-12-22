package com.ignis.app.feature.athlete.nutrition

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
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
import com.ignis.app.ui.theme.EmberBlack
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
 * The kcal ring. The arc sweeps to its new fill with a dot riding its tip, and the centre number counts along
 * ([NutritionAnimation], [NutritionMotion]). The animated values are read only in the draw phase (and by the centre
 * number), so neither this card nor the screen recomposes per frame. The content description always holds the final values.
 * Over target the ring is simply full with the dot at the top; the centre text shows the amount over.
 */
@Composable
internal fun KcalRing(summary: DaySummary, anim: NutritionAnimation, modifier: Modifier = Modifier, size: Dp = 176.dp) {
    val left = summary.kcalLeft
    val track = GlassBorderSoft
    val accent = EmberRed
    val light = AccentLight
    val description = when {
        left == null -> "${fmtKcal(summary.consumed.kcal)} kcal eaten, no target set"
        left >= 0 -> "${fmtKcal(summary.consumed.kcal)} of ${summary.targets?.kcal} kcal eaten, $left kcal left"
        else -> "${fmtKcal(summary.consumed.kcal)} of ${summary.targets?.kcal} kcal eaten, ${-left} kcal over"
    }
    Box(modifier.size(size).semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Spacer(
            Modifier.size(size).drawWithCache {
                // Built once per size / palette; only the reads in onDrawBehind change per frame.
                val stroke = 16.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
                val radius = arcSize.width / 2
                val mid = Offset(this.size.width / 2, this.size.height / 2)
                val trackStroke = Stroke(stroke)
                val arcStroke = Stroke(stroke, cap = StrokeCap.Round)
                val brush = Brush.sweepGradient(listOf(light, accent, light), center = mid)
                val dotRadius = stroke * 0.8f
                val dotRing = Stroke(stroke * 0.22f)
                onDrawBehind {
                    drawArc(track, 0f, 360f, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = trackStroke)
                    val fraction = NutritionMotion.ringFraction(anim.consumed.value, anim.target)
                    if (fraction > 0f) {
                        drawArc(brush, -90f, 360f * fraction, useCenter = false, topLeft = Offset(inset, inset), size = arcSize, style = arcStroke)
                        NutritionMotion.dotPosition(fraction, mid, radius)?.let { dot ->
                            drawCircle(EmberBlack, dotRadius, dot)
                            drawCircle(light, dotRadius, dot, style = dotRing)
                        }
                    }
                }
            },
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            RingNumber(anim)
            RingLabel(anim)
            if (summary.targets != null) {
                Text("${fmtKcal(summary.consumed.kcal)} / ${summary.targets.kcal}", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            }
        }
    }
}

/** The counting number: the only thing that recomposes while the ring moves (once per new integer). Tabular digits, so it doesn't shake. */
@Composable
private fun RingNumber(anim: NutritionAnimation) {
    val number by remember(anim) { derivedStateOf { NutritionMotion.center(anim.consumed.value, anim.target).number } }
    Text(
        number.toString(),
        style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.graphicsLayer {
            val s = anim.pop.value
            scaleX = s
            scaleY = s
            alpha = if (anim.started) 1f else 0f
        },
    )
}

/** "kcal left" / "kcal over" / "kcal eaten": recomposes only when the count crosses the target. */
@Composable
private fun RingLabel(anim: NutritionAnimation) {
    val label by remember(anim) { derivedStateOf { NutritionMotion.center(anim.consumed.value, anim.target).label } }
    Text(label.text, style = MaterialTheme.typography.labelSmall, color = if (label == NutritionMotion.CenterLabel.OVER) EmberRedText else TextSecondary, modifier = Modifier.graphicsLayer { alpha = if (anim.started) 1f else 0f })
}

/**
 * Protein / Carbs / Fat as three bars in the theme colours (accent, light accent, soft accent), each filling after the
 * ring is half way ([NutritionMotion.barDelayMs]). Over target: "12 g over", not an error colour. Texts show the final values.
 */
@Composable
internal fun MacroBars(summary: DaySummary, anim: NutritionAnimation, modifier: Modifier = Modifier) {
    val t = summary.targets
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MacroBar("Protein", summary.consumed.proteinG, t?.proteinG, anim.protein, EmberRed)
        MacroBar("Carbs", summary.consumed.carbsG, t?.carbsG, anim.carbs, AccentLight)
        MacroBar("Fat", summary.consumed.fatG, t?.fatG, anim.fat, EmberRedText)
    }
}

@Composable
private fun MacroBar(label: String, eaten: Double, target: Int?, fill: Animatable<Float, AnimationVector1D>, color: Color) {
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
                val fraction = fill.value.coerceIn(0f, 1f)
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
