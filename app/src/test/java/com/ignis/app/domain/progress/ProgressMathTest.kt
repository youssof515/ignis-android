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
