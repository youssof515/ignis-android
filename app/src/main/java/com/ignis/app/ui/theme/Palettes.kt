package com.ignis.app.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.ignis.app.R

/** Which color family is active. Gender alone decides it; there is no picker. */
enum class IgnisVariant { BLEND, EMBER, VIOLET }

/**
 * Fire colors per level. Every list runs from the FIRST = TOP of the muscle to the LAST = bottom
 * (the same stop order for every palette). [textureTint] is the (r, g, b) of the moving flame texture.
 * [legend] is a 2-color ramp from "embers" to "on fire".
 */
data class FirePalette(
    val l1: List<Color>,
    val l2: List<Color>,
    val l3: List<Color>,
    val l4: List<Color>,
    val glow: Color,
    val textureTint: Triple<Float, Float, Float>,
    val legend: List<Color>,
) {
    /** Colors of a fire level 1..4; empty for 0 (ash). */
    fun gradient(level: Int): List<Color> = when (level) {
        1 -> l1
        2 -> l2
        3 -> l3
        4 -> l4
        else -> emptyList()
    }
}

data class IgnisPalette(
    val accent: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    /** The light accent: the rest countdown in its last 10 s. */
    val accentLight: Color,
    val glow: Color,
    /** 2 colors, or 3 in BLEND. */
    val primaryGradient: List<Color>,
    @DrawableRes val bgRes: Int,
    val fire: FirePalette,
)

val EmberPalette = IgnisPalette(
    accent = Color(0xFFFF3B26),
    accentDeep = Color(0xFFC40800),
    accentSoft = Color(0xFFFF8A7E),
    accentLight = Color(0xFFFFD0C8),
    glow = Color(0xFFFF2814),
    primaryGradient = listOf(Color(0xFFFF3B26), Color(0xFFC40800)),
    bgRes = R.drawable.bg_smoke,
    // Mono-red fire: no orange and no yellow.
    fire = FirePalette(
        l1 = listOf(Color(0xFF78141A), Color(0xFF2E1012)),
        l2 = listOf(Color(0xFFFF3A40), Color(0xFFC41F28), Color(0xFF6A0F14)),
        l3 = listOf(Color(0xFFFF8A80), Color(0xFFFF3B3B), Color(0xFFC41212)),
        l4 = listOf(Color(0xFFFFD0C8), Color(0xFFFF6A60), Color(0xFFFF3B3B), Color(0xFFD81212)),
        glow = Color(0xFFFF4D4D),
        textureTint = Triple(1.0f, 0.30f, 0.30f),
        legend = listOf(Color(0xFF78141A), Color(0xFFE22B2B)),
    ),
)

val VioletPalette = IgnisPalette(
    accent = Color(0xFFB13BFF),
    accentDeep = Color(0xFF6A12C4),
    accentSoft = Color(0xFFD9A6FF),
    accentLight = Color(0xFFF2B0FF),
    glow = Color(0xFFA94DFF),
    primaryGradient = listOf(Color(0xFFB13BFF), Color(0xFF6A12C4)),
    bgRes = R.drawable.bg_smoke_violet,
    fire = FirePalette(
        l1 = listOf(Color(0xFF4E1A78), Color(0xFF24102E)),
        l2 = listOf(Color(0xFFB455FF), Color(0xFF7A1FC4), Color(0xFF3E0F6A)),
        l3 = listOf(Color(0xFFF2B0FF), Color(0xFFB13BFF), Color(0xFF6A12C4)),
        l4 = listOf(Color(0xFFFFE2FF), Color(0xFFE38BFF), Color(0xFFB13BFF), Color(0xFF7A12D8)),
        glow = Color(0xFFA94DFF),
        textureTint = Triple(0.85f, 0.50f, 1.0f),
        legend = listOf(Color(0xFF4E1A78), Color(0xFF8A2BE2)),
    ),
)

/** Gender unknown (signed out, or signed in without a gender): red and violet mixed together. */
val BlendPalette = IgnisPalette(
    accent = Color(0xFFE0249A),
    accentDeep = Color(0xFF7A12D8),
    accentSoft = Color(0xFFF59ACB),
    accentLight = Color(0xFFFFD0E6),
    glow = Color(0xFFE0249A),
    primaryGradient = listOf(Color(0xFFFF3B26), Color(0xFFE0249A), Color(0xFFB13BFF)),
    bgRes = R.drawable.bg_smoke_blend,
    fire = EmberPalette.fire, // the fire map is never shown before the gender is known
)

fun paletteFor(variant: IgnisVariant): IgnisPalette = when (variant) {
    IgnisVariant.EMBER -> EmberPalette
    IgnisVariant.VIOLET -> VioletPalette
    IgnisVariant.BLEND -> BlendPalette
}

// ----------------------------------------------------------------------------------------------
// Neutral colors: the same in every variant.
// ----------------------------------------------------------------------------------------------
val EmberBlack = Color(0xFF050505)
val GlassSurface = Color(0xBF0A0A0A)
val GlassBorderSoft = Color(0x1FFFFFFF)
val GlassBorderStrong = Color(0x40FFFFFF)
val TrackGrey = Color(0x14FFFFFF)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFCDB5B3)
val TextMuted = Color(0xFFB9A3A1)

/** Error text and error borders stay red in every variant so a problem always looks like a problem. */
val ErrorRed = Color(0xFFFF6A5C)

/** Fire map drawing: the neutral body parts, the unlit muscles, and the unlit flame. */
val BodyBaseFill = Color(0xFF1B1B1B)
val BodyBaseStroke = Color(0xFF0B0B0B)
val AshColor = Color(0xFF2C2A29)
val FlameOff = Color(0xFF3A3A3A)
/** SleekFemaleBody (Mission 9H): matte silhouette, sports bra and leggings, violet rim glow. */
val SleekUnderlay = Color(0xFF141115)
val SleekSkin = Color(0xFF161317)
val SleekLeggings = Color(0xFF221A29)
val SleekBra = Color(0xFF2A2032)
val SleekShoes = Color(0xFF3A3140)
val SleekRim = Color(0xFFB13BFF)
