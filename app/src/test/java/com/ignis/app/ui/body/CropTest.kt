package com.ignis.app.ui.body

import androidx.compose.ui.geometry.Rect
import com.ignis.app.core.designsystem.firemap.BodyMapParser
import com.ignis.app.core.designsystem.firemap.PathBounds
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropTest {

    private fun Rect.contains(other: Rect) =
        other.left >= left - 0.01f && other.top >= top - 0.01f && other.right <= right + 0.01f && other.bottom <= bottom + 0.01f

    private val bodyW = 724f
    private val bodyH = 1448f

    @Test
    fun targetsCrop_containsEveryTargetRegion() {
        val targets = listOf(Rect(255f, 317f, 359f, 436f), Rect(369f, 317f, 473f, 436f))
        val v = cropViewport(targets, bodyW, bodyH, aspect = 80f / 66f)
        targets.forEach { assertTrue("$v must contain $it", v.contains(it)) }
    }

    @Test
    fun targetsCrop_isPadded_andAtLeast330Wide() {
        val tiny = listOf(Rect(350f, 500f, 360f, 510f))
        val v = cropViewport(tiny, bodyW, bodyH, aspect = 1f)
        assertTrue(v.width >= 330f - 0.01f)
        assertTrue(v.contains(Rect(290f, 440f, 420f, 570f))) // the target plus 60 units on every side
    }

    @Test
    fun aTargetNearTheMidline_isCentredSoBothSidesShow() {
        // only the LEFT chest, but it is close to the middle: the view is centred on the body
        val leftChest = listOf(Rect(255f, 317f, 359f, 436f))
        val v = cropViewport(leftChest, bodyW, bodyH, aspect = 1f)
        assertEquals(bodyW / 2f, v.center.x, 1f)
        assertTrue(v.contains(Rect(369f, 317f, 473f, 436f).let { Rect(it.left, it.top, it.left + 1f, it.bottom) })) // right side shows too
    }

    @Test
    fun aTargetFarFromTheMidline_isNotRecentred() {
        // far right of the body: more than 35% of the width (253 units) from the midline even after padding
        val rightForearm = listOf(Rect(650f, 500f, 700f, 690f))
        val v = cropViewport(rightForearm, bodyW, bodyH, aspect = 1f)
        assertTrue(v.center.x > bodyW / 2f + 100f)
        assertTrue(v.contains(rightForearm.first()))
    }

    @Test
    fun theViewportMatchesTheBoxAspect_andStaysInsideTheDrawing() {
        listOf(80f / 66f, 1f, 0.5f, 2f).forEach { aspect ->
            val v = cropViewport(listOf(Rect(255f, 317f, 359f, 436f)), bodyW, bodyH, aspect)
            assertEquals(aspect, v.width / v.height, 0.01f)
            assertTrue(v.left >= -0.01f && v.top >= -0.01f && v.right <= bodyW + 0.01f && v.bottom <= bodyH + 0.01f)
        }
    }

    @Test
    fun upperAndFullCrops() {
        val upper = upperViewport(bodyW, bodyH, 1f)
        assertTrue(upper.top < 1f)
        assertTrue(upper.height < bodyH)
        val full = fullViewport(bodyW, bodyH, bodyW / bodyH)
        assertEquals(bodyW, full.width, 0.5f)
        assertEquals(bodyH, full.height, 0.5f)
    }

    @Test
    fun noTargets_showsTheWholeBody() {
        val v = cropViewport(emptyList(), bodyW, bodyH, bodyW / bodyH)
        assertEquals(bodyH, v.height, 0.5f)
    }

    @Test
    fun realChestRegions_areInsideTheirCrop_bothGenders() {
        listOf("body_paths.json", "body_paths_female.json").forEach { asset ->
            val data = BodyMapParser.parse(File("src/main/assets/body/$asset").readText())
            val view = data.views.getValue("front")
            val shift = androidx.compose.ui.geometry.Offset(view.translateX, view.translateY)
            val chest = view.regions.filter { it.region.startsWith("chest_") }.map { r ->
                val path = PathBounds.of(r.path).translate(shift)
                val clip = r.clip?.let { Rect(it[0], it[1], it[0] + it[2], it[1] + it[3]) }
                if (clip == null) path else path.intersect(clip).takeIf { !it.isEmpty } ?: clip
            }
            val v = cropViewport(chest, data.widthOf("front"), data.heightOf("front"), 80f / 66f)
            chest.forEach { assertTrue("$asset: $v must contain $it", v.contains(it)) }
            assertTrue(abs(v.width / v.height - 80f / 66f) < 0.01f)
        }
    }
}