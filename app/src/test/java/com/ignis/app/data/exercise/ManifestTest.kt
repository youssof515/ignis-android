package com.ignis.app.data.exercise

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

class ManifestTest {

    // Unit tests run with the module directory as the working directory.
    private val assets = File("src/main/assets")
    private val manifest by lazy { ExerciseMediaParser.parse(File(assets, "exercise_media/manifest.json").readText()) }

    /** Checkouts without the exercise media (third-party licence) skip these checks instead of failing. */
    @Before
    fun mediaIsInThisCheckout() {
        assumeTrue("exercise media not in this checkout", File(assets, "exercise_media/manifest.json").isFile)
    }

    private fun paths(pair: MediaPair?) = listOfNotNull(pair?.start, pair?.end, pair?.single)

    @Test
    fun manifestParses_andHasExercises() {
        assertTrue(manifest.isNotEmpty())
        assertNotNull(manifest["dumbbell_curl"]?.male)
        assertNotNull(manifest["dumbbell_curl"]?.female)
    }

    @Test
    fun everyPathInTheManifest_existsInAssets() {
        val missing = manifest.flatMap { (slug, media) ->
            (paths(media.male) + paths(media.female)).filterNot { File(assets, it).isFile }.map { "$slug: $it" }
        }
        assertEquals("manifest points to files that do not exist", emptyList<String>(), missing)
    }

    @Test
    fun noFemaleEntry_pointsToTheMaleFolder() {
        manifest.forEach { (slug, media) ->
            paths(media.female).forEach {
                assertFalse("$slug: female picture '$it' points to male/", "/male/" in it || it.startsWith("exercise_media/male"))
                assertTrue("$slug: female picture '$it' must be in exercise_media/female/", it.startsWith("exercise_media/female/"))
            }
            paths(media.male).forEach {
                assertTrue("$slug: male picture '$it' must be in exercise_media/male/", it.startsWith("exercise_media/male/"))
            }
        }
    }

    @Test
    fun everyPair_hasBothStartAndEnd_orIsASingle() {
        manifest.forEach { (slug, media) ->
            listOfNotNull(media.male, media.female).forEach { pair ->
                val ok = pair.hasPair || (pair.single != null && pair.start == null && pair.end == null)
                assertTrue("$slug has an incomplete picture entry", ok)
                assertTrue("$slug has no credit", pair.credit.isNotBlank())
            }
        }
    }

    @Test
    fun everyManifestSlug_isInTheExerciseLibrarySeed() {
        val seed = checkNotNull(javaClass.getResource("/exercise_seed.json")).readText()
        manifest.keys.forEach { slug -> assertTrue("'$slug' is not an exercise slug", "\"slug\":\"$slug\"" in seed) }
    }

    @Test
    fun creditFile_namesBothSources() {
        val text = File(assets, "exercise_media/ATTRIBUTION.md").readText()
        assertTrue("RepDB" in text)
        assertTrue("react-native-body-highlighter" in text)
        assertTrue("MIT" in text)
    }

    @Test
    fun everyAssetFile_isListedInTheManifest() {
        val listed = manifest.values.flatMap { paths(it.male) + paths(it.female) }.toSet()
        val onDisk = File(assets, "exercise_media").walkTopDown().filter { it.isFile && it.extension == "webp" }
            .map { it.relativeTo(assets).invariantSeparatorsPath }.toSet()
        assertEquals("pictures on disk that no manifest entry uses", emptySet<String>(), onDisk - listed)
    }
}