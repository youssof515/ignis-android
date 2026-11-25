package com.ignis.app.ui.body

import com.ignis.app.core.designsystem.firemap.BodyMapParser
import com.ignis.app.core.designsystem.firemap.FireBodyView
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class SleekViewPickerTest {

    private val data = BodyMapParser.parse(File("src/main/assets/body/body_paths_female.json").readText())
    private val front = data.views.getValue("front").regions.map { it.region }.toSet()
    private val back = data.views.getValue("back").regions.map { it.region }.toSet()

    private fun pick(vararg levels: Pair<String, Int>) = pickSleekView(levels.toMap(), front, back)

    @Test
    fun backMuscles_pickTheBackView() {
        assertEquals(FireBodyView.BACK, pick("lats" to 4, "upper_back" to 2, "rear_delts" to 1)) // lat pulldown
        assertEquals(FireBodyView.BACK, pick("glute_max" to 4, "biceps_femoris" to 2))
        assertEquals(FireBodyView.BACK, pick("biceps_femoris" to 4, "semitendinosus" to 4))
        assertEquals(FireBodyView.BACK, pick("glute_med" to 4)) // hip abduction
    }

    @Test
    fun frontMuscles_pickTheFrontView() {
        assertEquals(FireBodyView.FRONT, pick("chest_mid" to 4, "chest_upper" to 3, "front_delts" to 3, "triceps_long" to 2))
        assertEquals(FireBodyView.FRONT, pick("biceps_short" to 3, "biceps_long" to 3, "brachialis" to 2))
        assertEquals(FireBodyView.FRONT, pick("rectus_femoris" to 4, "vastus_lateralis" to 4, "glute_max" to 3))
    }

    @Test
    fun regionsOnBothSides_orNothing_pickTheFront() {
        assertEquals(FireBodyView.FRONT, pick("side_delts" to 4)) // drawn on both sides
        assertEquals(FireBodyView.FRONT, pick())
    }

    @Test
    fun calves_areOnTheFrontOfTheFemaleDrawing() {
        // The female front view draws gastrocnemius and soleus, so a calf raise uses the front.
        assertEquals(FireBodyView.FRONT, pick("gastrocnemius" to 4, "soleus" to 3))
    }
}
