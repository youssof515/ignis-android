package com.ignis.app.core.designsystem.firemap

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.ignis.app.ui.theme.AshColor
import com.ignis.app.ui.theme.FirePalette

/** Fire map helpers. The colors themselves come from the active palette ([FirePalette]). */
object FireColors {
    /** A swatch brush for UI (top color at the top). Level 0 is ash. */
    fun swatch(fire: FirePalette, level: Int): Brush {
        val colors = fire.gradient(level)
        return if (colors.isEmpty()) Brush.verticalGradient(listOf(AshColor, AshColor)) else Brush.verticalGradient(colors)
    }

    /** Glow blur radius in view units. */
    fun glowRadius(level: Int): Float = when (level) {
        2 -> 3f
        3 -> 10f
        4 -> 16f
        else -> 0f
    }

    /** The moving flame texture color of a palette. */
    fun tint(fire: FirePalette): Color = Color(fire.textureTint.first, fire.textureTint.second, fire.textureTint.third)
}