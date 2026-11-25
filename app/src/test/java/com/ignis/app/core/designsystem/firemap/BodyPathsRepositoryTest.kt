package com.ignis.app.core.designsystem.firemap

import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.volume.MuscleGroup
import com.ignis.app.domain.volume.MuscleRegion
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyPathsRepositoryTest {

    // Unit tests run with the module directory as the working directory.
    private fun load(asset: String) = BodyMapParser.parse(File("src/main/assets/$asset").readText())

    private val male by lazy { load(BodyPathsRepository.MALE_ASSET) }
    private val female by lazy { load(BodyPathsRepository.FEMALE_ASSET) }

    private fun regionNames(data: BodyMapJson) = data.views.values.flatMap { it.regions }.map { it.region }.toSet()

    @Test
    fun theRightFileIsChosenPerGender() {
        assertEquals(BodyPathsRepository.FEMALE_ASSET, BodyPathsRepository.assetFor(Gender.FEMALE))
        assertEquals(BodyPathsRepository.MALE_ASSET, BodyPathsRepository.assetFor(Gender.MALE))
        assertEquals(BodyPathsRepository.MALE_ASSET, BodyPathsRepository.assetFor(null))
    }

    @Test
    fun bothFilesLoad_withFrontAndBackRegions() {
        listOf(male, female).forEach { data ->
            assertEquals(setOf("front", "back"), data.views.keys)
            assertTrue(data.views.getValue("front").regions.isNotEmpty())
            assertTrue(data.views.getValue("back").regions.isNotEmpty())
            assertTrue(data.views.getValue("front").base.isNotEmpty())
        }
    }

    @Test
    fun maleFile_hasTheOriginalCounts_andOneGlobalSize() {
        assertEquals(60, male.views.getValue("front").regions.size)
        assertEquals(52, male.views.getValue("back").regions.size)
        assertEquals(724f, male.widthOf("front"), 0.001f)
        assertEquals(1448f, male.heightOf("back"), 0.001f)
        assertEquals(-724f, male.views.getValue("back").translateX, 0.001f)
    }

    @Test
    fun femaleFile_hasASizeAndOffsetPerView() {
        assertEquals(734f, female.widthOf("front"), 0.001f)
        assertEquals(1538f, female.heightOf("front"), 0.001f)
        assertEquals(774f, female.widthOf("back"), 0.001f)
        assertEquals(1448f, female.heightOf("back"), 0.001f)
        assertEquals(50f, female.views.getValue("front").translateX, 0.001f)
        assertEquals(40f, female.views.getValue("front").translateY, 0.001f)
        assertEquals(-756f, female.views.getValue("back").translateX, 0.001f)
    }

    @Test
    fun bothFilesHaveTheSameRegionSet_andEveryMuscleRegion() {
        assertEquals(regionNames(male), regionNames(female))
        assertEquals(MuscleRegion.entries.map { it.serverValue }.toSet(), regionNames(female))
    }

    @Test
    fun everyRegionAndGroupIsKnown_inBothFiles() {
        listOf(male, female).forEach { data ->
            data.views.values.forEach { view ->
                view.regions.forEach { r ->
                    val region = MuscleRegion.fromServer(r.region)
                    val group = MuscleGroup.fromId(r.group)
                    assertNotNull("unknown region '${r.region}'", region)
                    assertNotNull("unknown group '${r.group}'", group)
                    assertTrue("${r.region} is not part of ${r.group}", region!! in group!!.regions)
                }
                view.tapTargets.forEach { assertNotNull("unknown group '${it.group}'", MuscleGroup.fromId(it.group)) }
            }
        }
    }

    @Test
    fun tapTargetsAreTheSameGroups_inBothFiles() {
        listOf("front", "back").forEach { v ->
            assertEquals(
                male.views.getValue(v).tapTargets.map { it.group }.toSet(),
                female.views.getValue(v).tapTargets.map { it.group }.toSet(),
            )
            assertEquals(18, female.views.getValue(v).tapTargets.size)
        }
    }

    @Test
    fun clipsAreFourNumbers() {
        listOf(male, female).forEach { data ->
            data.views.values.flatMap { it.regions }.mapNotNull { it.clip }.forEach { assertEquals(4, it.size) }
        }
    }

    @Test
    fun igniteTimeline_matchesTheSpec() {
        assertEquals(0f, igniteAlpha(0f), 1e-6f)
        assertEquals(1f, igniteAlpha(0.3f), 1e-6f)
        assertEquals(0.55f, igniteAlpha(0.6f), 1e-6f)
        assertEquals(1f, igniteAlpha(1f), 1e-6f)
        assertEquals(0f, igniteAlpha(-2f), 1e-6f)
    }
}