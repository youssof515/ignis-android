package com.ignis.app.data.exercise

import com.ignis.app.domain.model.Gender
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class MediaRepoTest {

    private val maleOnly = MediaPair("exercise_media/male/x_start.webp", "exercise_media/male/x_end.webp", null, "RepDB")
    private val female = MediaPair("exercise_media/female/y_start.webp", "exercise_media/female/y_end.webp", null, "IGNIS")
    private val plank = MediaPair(null, null, "exercise_media/male/plank_single.webp", "RepDB")

    private val repo = ExerciseMediaRepository {
        mapOf(
            "male_only" to ExerciseMedia(maleOnly, null),
            "both" to ExerciseMedia(maleOnly, female),
            "plank" to ExerciseMedia(plank, null),
        )
    }

    @Test
    fun femaleAthlete_neverGetsAMalePicture() {
        assertNull(repo.mediaFor("male_only", Gender.FEMALE))
        assertNull(repo.mediaFor("plank", Gender.FEMALE))
        assertEquals(female, repo.mediaFor("both", Gender.FEMALE))
    }

    @Test
    fun maleAthlete_getsTheMalePicture() {
        assertEquals(maleOnly, repo.mediaFor("male_only", Gender.MALE))
        assertEquals(maleOnly, repo.mediaFor("both", Gender.MALE))
        assertEquals(plank, repo.mediaFor("plank", Gender.MALE))
    }

    @Test
    fun missingMedia_isNull() {
        assertNull(repo.mediaFor("no_such_exercise", Gender.MALE))
        assertNull(repo.mediaFor("no_such_exercise", Gender.FEMALE))
        assertNull(repo.mediaFor("no_such_exercise", null))
    }

    @Test
    fun unknownGender_usesTheMaleSet() {
        assertEquals(maleOnly, repo.mediaFor("both", null))
    }

    @Test
    fun brokenManifest_isTreatedAsNoMedia() {
        val broken = ExerciseMediaRepository { throw IllegalStateException("boom") }
        assertNull(broken.mediaFor("both", Gender.MALE))
    }

    @Test
    fun noManifestFile_isTreatedAsNoMedia() {
        // A checkout without the exercise media: every screen falls back to the body drawing.
        val none = ExerciseMediaRepository {
            ExerciseMediaParser.parse(File("src/main/assets/no_such_folder/manifest.json").readText())
        }
        assertNull(none.mediaFor("dumbbell_curl", Gender.MALE))
        assertNull(none.mediaFor("dumbbell_curl", Gender.FEMALE))
        assertTrue(none.femaleEntries().isEmpty())
    }

    @Test
    fun thumbnail_isTheEndPicture_orTheSingle() {
        assertEquals("exercise_media/male/x_end.webp", maleOnly.thumbnail)
        assertEquals("exercise_media/male/plank_single.webp", plank.thumbnail)
        assertTrue(maleOnly.hasPair)
        assertTrue(!plank.hasPair)
    }

    @Test
    fun withTheRealManifest_hipThrustHasNoFemalePicture_andCurlHasBoth() {
        val file = File("src/main/assets/exercise_media/manifest.json")
        assumeTrue("exercise media not in this checkout", file.isFile)
        val real = ExerciseMediaRepository { ExerciseMediaParser.parse(file.readText()) }
        assertNull("female hip thrust must not fall back to the male picture", real.mediaFor("hip_thrust", Gender.FEMALE))
        assertNotNull(real.mediaFor("hip_thrust", Gender.MALE))
        assertTrue(real.mediaFor("dumbbell_curl", Gender.FEMALE)!!.hasPair)
        assertEquals("IGNIS", real.mediaFor("dumbbell_curl", Gender.FEMALE)!!.credit)
        assertEquals("RepDB", real.mediaFor("dumbbell_curl", Gender.MALE)!!.credit)
        assertNotNull(real.mediaFor("plank", Gender.MALE)!!.single)
    }
}