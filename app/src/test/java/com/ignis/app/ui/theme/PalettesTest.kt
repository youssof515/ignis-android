package com.ignis.app.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PalettesTest {

    private fun Color.r() = (red * 255).roundToInt()
    private fun Color.g() = (green * 255).roundToInt()
    private fun Color.b() = (blue * 255).roundToInt()

    private fun allFireStops(p: FirePalette): List<Color> = listOf(p.l1, p.l2, p.l3, p.l4).flatten() + p.glow + p.legend

    @Test
    fun emberFire_hasNoOrangeOrYellow() {
        // Mono red: green must not rise far above blue, unless the stop is near-white.
        allFireStops(EmberPalette.fire).forEach { c ->
            val nearWhite = c.r() > 200 && c.g() > 190 && c.b() > 190
            assertTrue("stop #%02X%02X%02X looks orange/yellow".format(c.r(), c.g(), c.b()), nearWhite || c.g() <= c.b() + 0x30)
        }
    }

    @Test
    fun emberFire_isStillRedAtTheTopLevels() {
        EmberPalette.fire.l4.forEach { assertTrue(it.r() >= it.b()) }
    }

    @Test
    fun fireStopCounts_areTheSameForEveryPalette() {
        listOf(EmberPalette, VioletPalette, BlendPalette).forEach { p ->
            assertEquals(2, p.fire.l1.size)
            assertEquals(3, p.fire.l2.size)
            assertEquals(3, p.fire.l3.size)
            assertEquals(4, p.fire.l4.size)
            assertEquals(2, p.fire.legend.size)
        }
    }

    @Test
    fun blendFire_isTheEmberFire_andGradientHasThreeStops() {
        assertEquals(EmberPalette.fire, BlendPalette.fire)
        assertEquals(3, BlendPalette.primaryGradient.size)
        assertEquals(2, EmberPalette.primaryGradient.size)
        assertEquals(2, VioletPalette.primaryGradient.size)
    }

    @Test
    fun variantsMapToTheirPalettes() {
        assertEquals(EmberPalette, paletteFor(IgnisVariant.EMBER))
        assertEquals(VioletPalette, paletteFor(IgnisVariant.VIOLET))
        assertEquals(BlendPalette, paletteFor(IgnisVariant.BLEND))
    }

    @Test
    fun violetIsReallyViolet_notRed() {
        assertTrue(VioletPalette.accent.b() > VioletPalette.accent.r())
        assertTrue(VioletPalette.fire.l3.all { it.b() >= it.g() })
    }

    @Test
    fun levelGradients_matchTheLevels() {
        val f = EmberPalette.fire
        assertTrue(f.gradient(0).isEmpty())
        assertEquals(f.l1, f.gradient(1))
        assertEquals(f.l4, f.gradient(4))
    }
}