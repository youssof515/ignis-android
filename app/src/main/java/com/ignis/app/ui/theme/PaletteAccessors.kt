package com.ignis.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** The palette of the nearest [IgnisTheme]. Components read their colors from here. */
val LocalIgnisPalette = staticCompositionLocalOf { EmberPalette }

val EmberRed: Color @Composable @ReadOnlyComposable get() = LocalIgnisPalette.current.accent
val EmberRedDeep: Color @Composable @ReadOnlyComposable get() = LocalIgnisPalette.current.accentDeep
val EmberRedText: Color @Composable @ReadOnlyComposable get() = LocalIgnisPalette.current.accentSoft
val AccentLight: Color @Composable @ReadOnlyComposable get() = LocalIgnisPalette.current.accentLight
val EmberGlow: Color @Composable @ReadOnlyComposable get() = LocalIgnisPalette.current.glow

/** The primary gradient (2 stops, 3 in BLEND) as a horizontal brush. */
val EmberGradient: Brush @Composable get() = Brush.horizontalGradient(LocalIgnisPalette.current.primaryGradient)

/** Accent-tinted card border. */
val GlassBorder: Color @Composable @ReadOnlyComposable get() = LocalIgnisPalette.current.accent.copy(alpha = 0.35f)

val BottomBarSurface: Color
    @Composable @ReadOnlyComposable
    get() = lerp(EmberBlack, LocalIgnisPalette.current.accentDeep, 0.12f).copy(alpha = 0.92f)

val SheetSurface: Color
    @Composable @ReadOnlyComposable
    get() = lerp(EmberBlack, LocalIgnisPalette.current.accentDeep, 0.14f)

/** Logo tile gradient (deep accent fading to black). */
val IconGradientStart: Color @Composable @ReadOnlyComposable get() = LocalIgnisPalette.current.accentDeep
val IconGradientMid: Color
    @Composable @ReadOnlyComposable
    get() = lerp(LocalIgnisPalette.current.accentDeep, EmberBlack, 0.78f)