package com.ignis.app.core.designsystem.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ignis.app.core.designsystem.firemap.FLAME_PATH
import com.ignis.app.core.designsystem.firemap.isReducedMotion
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.IgnisVariant
import com.ignis.app.ui.theme.LocalIgnisPalette

/** Flame icon and the IGNIS wordmark, both filled with the primary gradient (red, pink, violet in BLEND). */
@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    val palette = LocalIgnisPalette.current
    val reduceMotion = remember { false }
    val context = LocalContext.current
    val still = remember { isReducedMotion(context) }
    val breathe: State<Float> = if (still || reduceMotion) {
        remember { mutableStateOf(0.6f) }
    } else {
        rememberInfiniteTransition(label = "breathe").animateFloat(
            initialValue = 0.35f,
            targetValue = 0.9f,
            animationSpec = infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "breathe",
        )
    }
    val path = remember { PathParser().parsePathString(FLAME_PATH).toPath() }
    val gradient = palette.primaryGradient

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            // Soft breathing glow behind the flame.
            Canvas(Modifier.size(200.dp)) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(palette.glow.copy(alpha = breathe.value * 0.7f), Color.Transparent)),
                    radius = size.minDimension / 2f,
                )
            }
            Canvas(Modifier.size(120.dp)) {
                val s = size.width / 24f
                scale(s, s, pivot = Offset.Zero) {
                    drawPath(path, Brush.linearGradient(gradient, start = Offset(0f, 24f), end = Offset(24f, 0f)))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "IGNIS",
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = 48.sp,
                letterSpacing = 14.sp,
                brush = Brush.linearGradient(gradient),
                shadow = Shadow(palette.glow, Offset.Zero, 24f),
            ),
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun BrandMarkPreview() {
    IgnisTheme(IgnisVariant.BLEND) { BrandMark() }
}