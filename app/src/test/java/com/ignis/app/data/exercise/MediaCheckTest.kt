package com.ignis.app.data.exercise

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class MediaCheckTest {

    private val pair = MediaPair("exercise_media/female/a_start.webp", "exercise_media/female/a_end.webp", null, "IGNIS")

    @Test
    fun reportsUnknownSlugs_andMissingFiles() {
        val female = mapOf(
            "ok" to pair,
            "not_in_library" to pair,
            "no_end_file" to pair.copy(end = "exercise_media/female/gone_end.webp"),
            "no_end_entry" to pair.copy(end = null),
        )
        val missing = missingFemaleMedia(female, setOf("ok", "no_end_file", "no_end_entry")) { !it.contains("gone") }
        assertEquals(listOf("no_end_entry", "no_end_file", "not_in_library"), missing)
    }

    @Test
    fun theShippedManifest_hasNoMissingFemaleMedia_and20Slugs() {
        val file = File("src/main/assets/exercise_media/manifest.json")
        assumeTrue("exercise media not in this checkout", file.isFile)
        val manifest = ExerciseMediaParser.parse(file.readText())
        val female = manifest.mapNotNull { (slug, m) -> m.female?.let { slug to it } }.toMap()
        val seed = checkNotNull(javaClass.getResource("/exercise_seed.json")).readText()
        val library = Regex("\"slug\":\"([a-z_]+)\"").findAll(seed).map { it.groupValues[1] }.toSet()

        assertEquals(20, female.size)
        assertEquals(emptyList<String>(), missingFemaleMedia(female, library) { File("src/main/assets", it).isFile })
        female.values.forEach { assertEquals("IGNIS", it.credit) }
    }
}
