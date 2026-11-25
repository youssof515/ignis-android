package com.ignis.app.feature.exercises

import com.ignis.app.core.designsystem.firemap.BodyMapParser
import com.ignis.app.data.exercise.ExerciseDto
import com.ignis.app.domain.volume.MuscleRegion
import java.io.File
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionNamesTest {

    private val seed: List<ExerciseDto> by lazy {
        val text = checkNotNull(javaClass.getResource("/exercise_seed.json")).readText()
        Json { ignoreUnknownKeys = true }.decodeFromString(ListSerializer(ExerciseDto.serializer()), text)
    }

    private fun regionsIn(asset: String) =
        BodyMapParser.parse(File("src/main/assets/body/$asset").readText()).views.values.flatMap { it.regions }.map { it.region }.toSet()

    private val seedRegions get() = seed.flatMap { it.regions }.map { it.region }.toSet()

    @Test
    fun theSeedHasRegions() {
        assertTrue(seed.isNotEmpty())
        assertTrue(seedRegions.isNotEmpty())
    }

    @Test
    fun everySeedRegion_existsInTheMaleBodyFile() {
        val drawn = regionsIn("body_paths.json")
        seedRegions.forEach { assertTrue("'$it' is not in body_paths.json", it in drawn) }
    }

    @Test
    fun everySeedRegion_existsInTheFemaleBodyFile() {
        val drawn = regionsIn("body_paths_female.json")
        seedRegions.forEach { assertTrue("'$it' is not in body_paths_female.json", it in drawn) }
    }

    @Test
    fun everySeedRegion_isAKnownMuscleRegion() {
        seedRegions.forEach { assertNotNull("unknown region '$it'", MuscleRegion.fromServer(it)) }
    }

    @Test
    fun everyRegion_hasAHumanNameInStringsXml() {
        val xml = File("src/main/res/values/strings.xml").readText()
        MuscleRegion.entries.forEach { region ->
            assertTrue("strings.xml has no region_${region.serverValue}", xml.contains("name=\"region_${region.serverValue}\""))
        }
    }

    @Test
    fun everyTip_hasALabelInStringsXml_andAnIcon() {
        val xml = File("src/main/res/values/strings.xml").readText()
        com.ignis.app.domain.model.TechniqueTip.entries.forEach { tip ->
            assertTrue("strings.xml has no tip_${tip.serverValue}", xml.contains("name=\"tip_${tip.serverValue}\""))
            assertTrue("no icon for ${tip.serverValue}", File("src/main/res/drawable/ic_tip_${tip.serverValue}.xml").exists())
        }
    }

    @Test
    fun seedTips_areAllKnown() {
        val known = com.ignis.app.domain.model.TechniqueTip.entries.map { it.serverValue }.toSet()
        seed.flatMap { it.tips }.forEach { assertTrue("unknown tip '$it'", it in known) }
        assertEquals(30, MuscleRegion.entries.size)
    }
}