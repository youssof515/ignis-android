package com.ignis.app.domain.progress

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressMathTest {
    private val now = Instant.parse("2026-12-06T12:00:00Z")

    private fun pr(weight: Double? = 100.0, reps: Int? = 5, bodyReps: Int? = null, on: Instant = now) = ExercisePr(
        exerciseId = "e1", bestWeightKg = weight, bestWeightReps = reps, bestWeightOn = on, bestE1rmKg = null, bestE1rmOn = null,
        bestSetVolumeKg = 500.0, bestReps = bodyReps, sessions = 3, lastDoneOn = on,
    )

    private fun point(day: Int, top: Double?) = ExerciseSessionPoint(
        "s$day", Instant.parse("2026-11-%02dT10:00:00Z".format(day)), top, if (top == null) null else 5, null, 0.0, 3, 0,
    )

    @Test
    fun isRecent_within14Days_only() {
        assertTrue(ProgressMath.isRecent(now.minusSeconds(13 * 86_400L), now))
        assertFalse(ProgressMath.isRecent(now.minusSeconds(15 * 86_400L), now))
        assertFalse(ProgressMath.isRecent(null, now))
    }

    @Test
    fun headline_loaded_bodyweight_andEmpty() {
        assertEquals("100 kg × 5", ProgressMath.headline(pr()))
        assertEquals("62.5 kg × 8", ProgressMath.headline(pr(62.5, 8)))
        assertEquals("12 reps", ProgressMath.headline(pr(weight = null, reps = null, bodyReps = 12)))
        assertNull(ProgressMath.headline(pr(weight = null, reps = null)))
    }

    @Test
    fun numbers_areFormattedForTheScreen() {
        assertEquals("60", ProgressMath.kg(60.0))
        assertEquals("62.5", ProgressMath.kg(62.5))
        assertEquals("12,400", ProgressMath.volume(12_400.0))
        assertEquals("0", ProgressMath.volume(0.0))
    }

    @Test
    fun weightChange_firstToLast_needsTwoSessions() {
        assertNull(ProgressMath.weightChange(listOf(point(1, 60.0))))
        assertEquals(5.0, ProgressMath.weightChange(listOf(point(20, 65.0), point(1, 60.0), point(10, null)))!!, 1e-9) // order and nulls do not matter
        assertEquals("+5 kg", ProgressMath.changeLabel(5.0))
        assertEquals("-2.5 kg", ProgressMath.changeLabel(-2.5))
        assertEquals("no change", ProgressMath.changeLabel(0.0))
        assertNull(ProgressMath.changeLabel(null))
    }

    @Test
    fun weightPoints_dropSessionsWithoutAWeight_oldestFirst() {
        val p = ProgressMath.weightPoints(listOf(point(20, 65.0), point(10, null), point(1, 60.0)))
        assertEquals(listOf("s1", "s20"), p.map { it.sessionId })
    }

    @Test
    fun weeks_thisWeekIsTheNewest_andTheScaleNeverZero() {
        val w = listOf(
            WeekVolume(LocalDate.of(2026, 11, 30), 2, 20, 5_000.0),
            WeekVolume(LocalDate.of(2026, 11, 23), 0, 0, 0.0),
            WeekVolume(LocalDate.of(2026, 12, 7).minusDays(7), 3, 30, 8_000.0),
        )
        assertEquals(LocalDate.of(2026, 11, 30), ProgressMath.thisWeek(w)!!.weekStart)
        assertEquals(8_000.0, ProgressMath.maxVolume(w), 1e-9)
        assertEquals(1.0, ProgressMath.maxVolume(emptyList()), 1e-9)
        assertEquals(1.0, ProgressMath.maxVolume(listOf(WeekVolume(LocalDate.of(2026, 11, 30), 0, 0, 0.0))), 1e-9)
    }
}

class StreakAndGridTest {
    private fun w(monday: String, sessions: Int) = WeekVolume(LocalDate.parse(monday), sessions, sessions * 10, sessions * 1_000.0)

    @Test
    fun streak_countsConsecutiveWeeks_currentCountsOnlyWithAWorkout() {
        val weeks = listOf(w("2026-11-16", 1), w("2026-11-23", 2), w("2026-11-30", 1), w("2026-12-07", 1))
        assertEquals(4, ProgressMath.streak(weeks))
    }

    @Test
    fun streak_emptyCurrentWeekDoesNotBreakIt() {
        val weeks = listOf(w("2026-11-16", 1), w("2026-11-23", 2), w("2026-11-30", 1), w("2026-12-07", 0))
        assertEquals(3, ProgressMath.streak(weeks))
    }

    @Test
    fun streak_aGapBreaksIt_andNoWorkoutsIsZero() {
        assertEquals(1, ProgressMath.streak(listOf(w("2026-11-09", 3), w("2026-11-16", 0), w("2026-11-23", 0), w("2026-11-30", 1), w("2026-12-07", 0))))
        assertEquals(0, ProgressMath.streak(listOf(w("2026-11-30", 0), w("2026-12-07", 0))))
        assertEquals(0, ProgressMath.streak(emptyList()))
        // unsorted input is handled
        assertEquals(2, ProgressMath.streak(listOf(w("2026-12-07", 1), w("2026-11-30", 1))))
    }

    @Test
    fun grid_is8WeeksBy7Days_mondayFirst_futureIsNull() {
        val today = LocalDate.of(2026, 12, 2) // a Wednesday
        val trained = setOf(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 2), LocalDate.of(2026, 10, 12))
        val grid = ProgressMath.consistencyGrid(trained, today, 8)
        assertEquals(8, grid.size)
        assertTrue(grid.all { it.size == 7 })
        val last = grid.last() // this week: Mon 30 Nov .. Sun 6 Dec
        assertEquals(listOf(true, false, true, null, null, null, null), last)
        assertEquals(true, grid.first()[0]) // Mon 12 Oct is the first cell: 7 weeks before 30 Nov
    }
}

class RecordsTest {
    private fun set(id: String, w: Double, r: Int, failed: Boolean = false) = RecordSet(id, w, r, failed)
    private val names = mapOf("bench" to "Barbell bench press")

    @Test
    fun e1rm_followsTheServerRules() {
        assertEquals(116.7, Records.e1rm(100.0, 5)!!, 1e-9)
        assertNull(Records.e1rm(100.0, 13)) // too many reps
        assertNull(Records.e1rm(0.0, 8)) // bodyweight
        assertNull(Records.e1rm(100.0, 0))
    }

    @Test
    fun heavierSet_isANewHeaviest_andAHigherE1rmIsReported() {
        val cache = mapOf("bench" to CachedRecord("bench", 60.0, 70.0))
        val r = DetectNewRecords.detect(listOf(set("bench", 62.5, 8)), cache, names)
        assertEquals(listOf(NewRecord.Kind.HEAVIEST, NewRecord.Kind.E1RM), r.map { it.kind })
        assertEquals("Barbell bench press · new heaviest 62.5 kg", r[0].text)
        assertEquals("Barbell bench press · e1RM 79.2 kg (+9.2)", r[1].text)
    }

    @Test
    fun sameWeightMoreReps_isOnlyAnE1rmRecord() {
        val cache = mapOf("bench" to CachedRecord("bench", 60.0, 72.0)) // 60 x 10 = 80? no: stored 72
        val r = DetectNewRecords.detect(listOf(set("bench", 60.0, 10)), cache, names)
        assertEquals(listOf(NewRecord.Kind.E1RM), r.map { it.kind })
        assertEquals(80.0, r[0].valueKg, 1e-9)
    }

    @Test
    fun failedSets_neverCount() {
        val cache = mapOf("bench" to CachedRecord("bench", 60.0, 70.0))
        assertTrue(DetectNewRecords.detect(listOf(set("bench", 100.0, 5, failed = true)), cache, names).isEmpty())
    }

    @Test
    fun noCache_orAFirstTimeExercise_orNoImprovement_givesNoCards() {
        assertTrue(DetectNewRecords.detect(listOf(set("bench", 100.0, 5)), null, names).isEmpty())
        assertTrue(DetectNewRecords.detect(listOf(set("bench", 100.0, 5)), emptyMap(), names).isEmpty())
        val cache = mapOf("bench" to CachedRecord("bench", 100.0, 120.0))
        assertTrue(DetectNewRecords.detect(listOf(set("bench", 100.0, 5)), cache, names).isEmpty()) // equal is not a record
    }

    @Test
    fun merge_keepsTheBest_andAddsNewExercises() {
        val cache = mapOf("bench" to CachedRecord("bench", 60.0, 70.0))
        val merged = Records.merge(cache, listOf(set("bench", 65.0, 5), set("squat", 100.0, 5), set("squat", 200.0, 1, failed = true)))
        assertEquals(65.0, merged["bench"]!!.bestWeightKg!!, 1e-9)
        assertEquals(100.0, merged["squat"]!!.bestWeightKg!!, 1e-9)
    }
}
