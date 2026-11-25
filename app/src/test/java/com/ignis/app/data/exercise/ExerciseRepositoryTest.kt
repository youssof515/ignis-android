package com.ignis.app.data.exercise

import com.ignis.app.domain.model.BodyView
import com.ignis.app.domain.model.Equipment
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.domain.model.Motion
import com.ignis.app.domain.model.TechniqueTip
import com.ignis.app.domain.volume.Muscle
import com.ignis.app.domain.volume.MuscleRegion
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ExerciseRepositoryTest {

    private class FakeRemote(var rows: List<ExerciseDto>, var fail: Boolean = false) : ExerciseRemoteSource {
        var calls = 0
        override suspend fun fetchAll(): List<ExerciseDto> {
            calls++
            if (fail) throw java.io.IOException("offline")
            return rows
        }
    }

    private class FakeCache(var stored: CachedExercises? = null) : ExerciseCache {
        override suspend fun read() = stored
        override suspend fun write(json: String, savedAtMillis: Long) {
            stored = CachedExercises(json, savedAtMillis)
        }
    }

    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant() = now
    }

    private val seed: List<ExerciseDto> by lazy {
        val text = checkNotNull(javaClass.getResource("/exercise_seed.json")).readText()
        Json { ignoreUnknownKeys = true }.decodeFromString(ListSerializer(ExerciseDto.serializer()), text)
    }

    private val start = Instant.parse("2026-11-19T10:00:00Z")

    private fun repo(remote: FakeRemote, cache: FakeCache = FakeCache(), clock: Clock = MutableClock(start)) =
        ExerciseRepository(remote, cache, clock)

    private fun dto(slug: String?, group: String, rank: Int, name: String = slug ?: "x") =
        ExerciseDto(id = "id-$name", slug = slug, name = name, muscleGroup = group, rank = rank)

    @Test
    fun seedRows_mapToDomain() = runTest {
        val all = repo(FakeRemote(seed)).all()
        assertEquals(seed.size, all.size)

        val bench = all.first { it.slug == "barbell_bench_press" }
        assertEquals(ExerciseGroup.CHEST, bench.group)
        assertEquals(1, bench.rank)
        assertTrue(bench.isTopPick)
        assertEquals(BodyView.FRONT, bench.view)
        assertEquals(Equipment.BARBELL, bench.equipment)
        assertTrue(bench.regions.isNotEmpty())
        assertTrue(bench.regions.values.all { it in 1..4 })
        assertTrue(bench.flames in 1..3)

        val curl = all.first { it.slug == "dumbbell_curl" }
        assertEquals(Motion.CURL, curl.motion)
        assertEquals(Equipment.DUMBBELL, curl.equipment)
        assertTrue(all.first { it.slug == "dumbbell_lateral_raise" }.motion == Motion.RAISE)
        assertTrue(all.any { it.view == BodyView.BACK })
        assertTrue(all.flatMap { it.tips }.toSet().containsAll(listOf(TechniqueTip.ELBOW_STILL, TechniqueTip.NO_SWING)))
    }

    @Test
    fun everyGroupHasOneTopPick_andSixOrFewerExercises() = runTest {
        val all = repo(FakeRemote(seed)).all()
        ExerciseGroup.entries.forEach { group ->
            val inGroup = all.filter { it.group == group }
            assertTrue("$group is empty", inGroup.isNotEmpty())
            assertEquals("$group top picks", 1, inGroup.count { it.isTopPick })
        }
        assertEquals(6, all.count { it.group == ExerciseGroup.CHEST })
    }

    @Test
    fun byGroup_isSortedByRank() = runTest {
        val repository = repo(FakeRemote(seed))
        repository.all()
        val chest = repository.byGroup(ExerciseGroup.CHEST)
        assertEquals(chest.map { it.rank }.sorted(), chest.map { it.rank })
        assertEquals("barbell_bench_press", chest.first().slug)
    }

    @Test
    fun byGroup_andBySlug_workOnTheLoadedList_ordering() = runTest {
        val dtos = listOf(dto("c", "chest", 3), dto("a", "chest", 1), dto("b", "chest", 2), dto("d", "back", 1))
        val repository = repo(FakeRemote(dtos))
        assertTrue(repository.byGroup(ExerciseGroup.CHEST).isEmpty()) // nothing loaded yet
        repository.all()
        assertEquals(listOf("a", "b", "c"), repository.byGroup(ExerciseGroup.CHEST).map { it.slug })
        assertNotNull(repository.bySlug("d"))
        assertNull(repository.bySlug("zzz"))
    }

    @Test
    fun alternatives_excludeTheExercise_sameGroup_bestFirst() = runTest {
        val repository = repo(FakeRemote(seed))
        repository.all()
        val bench = repository.bySlug("barbell_bench_press")!!
        val alternatives = repository.alternatives(bench)
        assertFalse(alternatives.any { it.id == bench.id })
        assertTrue(alternatives.all { it.group == ExerciseGroup.CHEST })
        assertEquals(5, alternatives.size)
        assertEquals(alternatives.map { it.rank }.sorted(), alternatives.map { it.rank })
    }

    @Test
    fun rowsWithoutSlug_orUnknownGroup_areSkipped() = runTest {
        val dtos = listOf(dto("ok", "chest", 1), dto(null, "chest", 2), dto("odd", "wings", 3), dto("blank", "chest", 4).copy(slug = " "))
        assertEquals(listOf("ok"), repo(FakeRemote(dtos)).all().map { it.slug })
    }

    @Test
    fun levels_becomeCoefficients_forTheVolumeEngine() = runTest {
        val all = repo(FakeRemote(seed)).all()
        val bench = all.first { it.slug == "barbell_bench_press" }
        val muscles = bench.toExerciseMuscles()
        val chest = muscles.contributions.first { it.muscle == Muscle.CHEST }
        assertEquals(1.0, chest.coefficient, 1e-9) // a level-4 region is direct work
        assertTrue(muscles.contributions.all { it.coefficient in listOf(0.25, 0.5, 0.75, 1.0) })
        assertEquals(bench.equipment, muscles.equipment)
        assertTrue(muscles.regionEmphasis.keys.all { it is MuscleRegion })
        assertEquals(1.0, com.ignis.app.domain.model.Exercise.levelToCoefficient(4), 1e-9)
        assertEquals(0.75, com.ignis.app.domain.model.Exercise.levelToCoefficient(3), 1e-9)
        assertEquals(0.5, com.ignis.app.domain.model.Exercise.levelToCoefficient(2), 1e-9)
        assertEquals(0.25, com.ignis.app.domain.model.Exercise.levelToCoefficient(1), 1e-9)
        assertEquals(listOf(3, 2, 1, 1), listOf(4, 3, 2, 1).map { com.ignis.app.domain.model.Exercise.flamesForLevel(it) })
    }

    @Test
    fun secondLoad_usesMemory_andForceRefreshReloads() = runTest {
        val remote = FakeRemote(seed)
        val repository = repo(remote)
        repository.all(); repository.all()
        assertEquals(1, remote.calls)
        repository.all(forceRefresh = true)
        assertEquals(2, remote.calls)
    }

    @Test
    fun freshDeviceCopy_isUsedWithoutTheServer_forTwentyFourHours() = runTest {
        val clock = MutableClock(start)
        val cache = FakeCache()
        repo(FakeRemote(seed), cache, clock).all() // stores the copy

        val remote = FakeRemote(emptyList())
        val laterSameDay = repo(remote, cache, MutableClock(start.plusSeconds(23 * 3600L)))
        assertEquals(seed.size, laterSameDay.all().size)
        assertEquals(0, remote.calls)

        val nextDay = repo(remote, cache, MutableClock(start.plusSeconds(25 * 3600L)))
        nextDay.all()
        assertEquals(1, remote.calls) // older than 24 h: asked the server again
    }

    @Test
    fun offline_usesTheOldDeviceCopy_andOnlyFailsWithoutOne() = runTest {
        val cache = FakeCache()
        repo(FakeRemote(seed), cache).all()

        val offline = repo(FakeRemote(emptyList(), fail = true), cache, MutableClock(start.plusSeconds(72 * 3600L)))
        assertEquals(seed.size, offline.all().size) // 3 days old, server down: still works

        try {
            repo(FakeRemote(emptyList(), fail = true), FakeCache()).all()
            fail("no copy and no server must fail")
        } catch (e: java.io.IOException) {
            // expected
        }
    }
}