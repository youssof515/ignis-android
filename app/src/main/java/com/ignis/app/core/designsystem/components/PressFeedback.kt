package com.ignis.app.core.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Press feedback without any overlay layer: scale 0.97 and alpha 0.85 while pressed,
 * alpha 0.4 while disabled. Apply it FIRST so the glow shadow scales with the control.
 */
@Composable
fun Modifier.pressFeedback(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120), label = "pressScale")
    val alpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.4f
            pressed -> 0.85f
            else -> 1f
        },
        animationSpec = tween(120),
        label = "pressAlpha",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}