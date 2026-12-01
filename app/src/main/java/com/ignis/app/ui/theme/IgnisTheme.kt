package com.ignis.app.ui.theme

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.ignis.app.core.designsystem.IgnisTypography
import com.ignis.app.domain.model.Gender

private const val FADE_MS = 450

/** Gender alone decides the variant: unknown = BLEND, female = VIOLET, male = EMBER. */
fun Gender?.toVariant(): IgnisVariant = when (this) {
    Gender.MALE -> IgnisVariant.EMBER
    Gender.FEMALE -> IgnisVariant.VIOLET
    null -> IgnisVariant.BLEND
}

/**
 * Provides the palette of [variant] (every color animates over 450 ms when the variant changes),
 * draws the smoke background (cross-faded) and maps the accent to Material's primary color.
 * Always dark.
 */
@Composable
fun IgnisTheme(variant: IgnisVariant = IgnisVariant.EMBER, content: @Composable () -> Unit) {
    val target = paletteFor(variant)
    val palette = animatePalette(target)
    CompositionLocalProvider(LocalIgnisPalette provides palette) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = palette.accent,
                onPrimary = TextPrimary,
                background = EmberBlack,
                onBackground = TextPrimary,
                surface = GlassSurface,
                onSurface = TextPrimary,
                onSurfaceVariant = TextSecondary,
                outline = palette.accent.copy(alpha = 0.35f),
                error = ErrorRed,
            ),
            typography = IgnisTypography,
        ) {
            // No black fill here: the window background is already black and the smoke image is opaque and covers
            // the whole screen, so another full-screen fill would only cost GPU time on every frame.
            Box(Modifier.fillMaxSize()) {
                Crossfade(targetState = target.bgRes, animationSpec = tween(FADE_MS), label = "background") { res ->
                    if (!com.ignis.app.core.common.PerfSwitches.off("nobg")) ScreenBackground(res)
                }
                content()
            }
        }
    }
}

/** Provides the palette of [variant] without animation or background (e.g. an athlete's fire map on a coach screen). */
@Composable
fun IgnisPaletteScope(variant: IgnisVariant, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalIgnisPalette provides paletteFor(variant), content = content)
}

@Composable
private fun animated(target: Color): Color =
    animateColorAsState(target, tween(FADE_MS), label = "color").value

@Composable
private fun animated(target: List<Color>): List<Color> = target.map { animated(it) }

/** Primary gradients have 2 stops (EMBER, VIOLET) or 3 (BLEND); always animate 3 so the count never changes. */
private fun List<Color>.toThreeStops(): List<Color> =
    if (size >= 3) take(3) else listOf(this[0], lerp(this[0], this[1], 0.5f), this[1])

@Composable
private fun animatePalette(t: IgnisPalette): IgnisPalette {
    val tint = t.fire.textureTint
    val r = animateFloatAsState(tint.first, tween(FADE_MS), label = "tintR").value
    val g = animateFloatAsState(tint.second, tween(FADE_MS), label = "tintG").value
    val b = animateFloatAsState(tint.third, tween(FADE_MS), label = "tintB").value
    return IgnisPalette(
        accent = animated(t.accent),
        accentDeep = animated(t.accentDeep),
        accentSoft = animated(t.accentSoft),
        accentLight = animated(t.accentLight),
        glow = animated(t.glow),
        primaryGradient = animated(t.primaryGradient.toThreeStops()),
        bgRes = t.bgRes,
        fire = FirePalette(
            l1 = animated(t.fire.l1),
            l2 = animated(t.fire.l2),
            l3 = animated(t.fire.l3),
            l4 = animated(t.fire.l4),
            glow = animated(t.fire.glow),
            textureTint = Triple(r, g, b),
            legend = animated(t.fire.legend),
        ),
    )
}