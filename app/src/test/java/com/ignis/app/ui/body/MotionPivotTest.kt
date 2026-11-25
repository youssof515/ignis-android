package com.ignis.app.ui.body

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.ignis.app.core.designsystem.firemap.BodyMapParser
import com.ignis.app.core.designsystem.firemap.BodyViewJson
import com.ignis.app.core.designsystem.firemap.PathBounds
import com.ignis.app.domain.model.Gender
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPivotTest {

    private class Parts(
        val mid: Float,
        val forearm: Map<ArmSide, Rect>,
        val biceps: Map<ArmSide, Rect>,
        val hand: Map<ArmSide, Rect>,
    )

    private fun partsOf(asset: String, gender: Gender): Parts {
        val data = BodyMapParser.parse(File("src/main/assets/body/$asset").readText())
        val view: BodyViewJson = data.views.getValue("front")
        val shift = Offset(view.translateX, view.translateY)
        val mid = data.widthOf("front") / 2f

        fun regionBounds(group: String) = view.regions.filter { it.group == group }.map { r ->
            val path = PathBounds.of(r.path).translate(shift)
            val clip = r.clip?.let { Rect(it[0], it[1], it[0] + it[2], it[1] + it[3]) }
            if (clip == null) path else path.intersect(clip).takeIf { !it.isEmpty } ?: clip
        }
        fun bySide(rects: List<Rect>) = ArmSide.entries.associateWith { side ->
            PathBounds.union(rects.filter { MotionGeometry.sideOf(it, mid) == side })!!
        }
        val handBounds = view.base.map { PathBounds.of(it).translate(shift) }
        val hands = ArmSide.entries.associateWith { side ->
            PathBounds.union(MotionGeometry.handIndices(gender, side).map { handBounds[it] })!!
        }
        return Parts(mid, bySide(regionBounds("forearms")), bySide(regionBounds("biceps")), hands)
    }

    @Test
    fun curlPivot_isAboveTheHand_andBelowTheBiceps_forBothGenders() {
        listOf("body_paths.json" to Gender.MALE, "body_paths_female.json" to Gender.FEMALE).forEach { (asset, gender) ->
            val p = partsOf(asset, gender)
            ArmSide.entries.forEach { side ->
                val pivot = MotionGeometry.curlPivot(p.forearm.getValue(side), side)
                val hand = p.hand.getValue(side)
                val biceps = p.biceps.getValue(side)
                assertTrue("$asset $side: pivot y ${pivot.y} must be above the hand (top ${hand.top})", pivot.y < hand.top)
                assertTrue("$asset $side: pivot y ${pivot.y} must be below the biceps centre (${biceps.center.y})", pivot.y > biceps.center.y)
            }
        }
    }

    @Test
    fun handIndices_pickRealHands_onTheirOwnSide() {
        listOf("body_paths.json" to Gender.MALE, "body_paths_female.json" to Gender.FEMALE).forEach { (asset, gender) ->
            val p = partsOf(asset, gender)
            assertTrue("$asset left hand must be left of the midline", p.hand.getValue(ArmSide.LEFT).center.x < p.mid)
            assertTrue("$asset right hand must be right of the midline", p.hand.getValue(ArmSide.RIGHT).center.x > p.mid)
            // the hands hang below the elbow
            ArmSide.entries.forEach { assertTrue(p.hand.getValue(it).top > p.forearm.getValue(it).top) }
        }
    }

    @Test
    fun pivotsAreNudgedTowardTheBody() {
        val forearm = Rect(100f, 500f, 140f, 680f)
        assertEquals(120f + 12f, MotionGeometry.curlPivot(forearm, ArmSide.LEFT).x, 1e-4f)
        assertEquals(120f - 12f, MotionGeometry.curlPivot(forearm, ArmSide.RIGHT).x, 1e-4f)
        assertEquals(500f, MotionGeometry.curlPivot(forearm, ArmSide.LEFT).y, 1e-4f)
        val biceps = Rect(100f, 400f, 140f, 500f)
        val shoulder = MotionGeometry.raisePivot(biceps, ArmSide.LEFT)
        assertEquals(400f - 34f, shoulder.y, 1e-4f)
        assertEquals(120f + 14f, shoulder.x, 1e-4f)
        assertEquals(120f - 14f, MotionGeometry.raisePivot(biceps, ArmSide.RIGHT).x, 1e-4f)
    }

    @Test
    fun curlScale_followsTheKeyframes() {
        val rest = MotionGeometry.curlScale(0f)
        assertEquals(1f, rest.first, 1e-4f); assertEquals(1f, rest.second, 1e-4f)
        val top = MotionGeometry.curlScale(0.42f) // held at the top
        assertEquals(0.64f, top.first, 1e-4f); assertEquals(-0.86f, top.second, 1e-4f)
        val back = MotionGeometry.curlScale(0.9f) // back at rest
        assertEquals(1f, back.second, 1e-4f)
        // going up passes the forearm through y = 0.02 region: it keeps decreasing
        var last = 2f
        for (i in 0..34) {
            val y = MotionGeometry.curlScale(i / 100f).second
            assertTrue(y <= last + 1e-4f); last = y
        }
    }

    @Test
    fun raiseAngle_risesOutward_toSeventyEightDegrees() {
        assertEquals(0f, MotionGeometry.raiseAngle(0f, ArmSide.LEFT), 1e-4f)
        assertEquals(78f, MotionGeometry.raiseAngle(0.42f, ArmSide.LEFT), 1e-3f)
        assertEquals(-78f, MotionGeometry.raiseAngle(0.42f, ArmSide.RIGHT), 1e-3f)
        assertEquals(0f, MotionGeometry.raiseAngle(0.95f, ArmSide.LEFT), 1e-4f)
    }

    @Test
    fun pulse_keyframes() {
        assertEquals(0f, MotionGeometry.pulseAlpha(0f), 1e-4f)
        assertEquals(0f, MotionGeometry.pulseAlpha(0.15f), 1e-4f)
        assertEquals(1f, MotionGeometry.pulseAlpha(0.34f), 1e-4f)
        assertEquals(1f, MotionGeometry.pulseAlpha(0.5f), 1e-4f)
        assertEquals(0f, MotionGeometry.pulseAlpha(0.7f), 1e-4f)
        assertEquals(0f, MotionGeometry.pulseAlpha(0.9f), 1e-4f)
        // the reduced-motion frame is at the hottest point
        assertEquals(1f, MotionGeometry.pulseAlpha(MotionGeometry.TOP_FRAME), 1e-4f)
    }

    @Test
    fun handIndices_matchTheSpec() {
        assertEquals(17..22, MotionGeometry.handIndices(Gender.MALE, ArmSide.LEFT))
        assertEquals(23..28, MotionGeometry.handIndices(Gender.MALE, ArmSide.RIGHT))
        assertEquals(8..13, MotionGeometry.handIndices(Gender.FEMALE, ArmSide.LEFT))
        assertEquals(14..19, MotionGeometry.handIndices(Gender.FEMALE, ArmSide.RIGHT))
        assertEquals(17..22, MotionGeometry.handIndices(null, ArmSide.LEFT)) // unknown gender uses the male body
    }
}