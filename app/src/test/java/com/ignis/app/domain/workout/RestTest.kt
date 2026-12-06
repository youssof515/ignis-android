package com.ignis.app.domain.workout

import com.ignis.app.data.remote.setPayload
import com.ignis.app.domain.model.DraftExercise
import com.ignis.app.domain.model.DraftSet
import com.ignis.app.domain.model.LoggedSet
import com.ignis.app.domain.model.RestMath
import com.ignis.app.domain.model.RestStatus
import com.ignis.app.domain.model.RestSummary
import com.ignis.app.domain.model.WorkoutDraft
import com.ignis.app.domain.model.WorkoutSession
import com.ignis.app.domain.model.restStatus
import com.ignis.app.domain.model.restLabel
import com.ignis.app.domain.usecase.WorkoutDraftEdits
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RestTest {

    private fun ex(id: String, planned: Int = 90, vararg doneAt: Long?) = DraftExercise(
        exerciseId = id, slug = id, name = id, group = "upper", repsMin = 8, repsMax = 12, restSeconds = planned,
        sets = doneAt.map { DraftSet(weightKg = 20.0, reps = 10, done = it != null, doneAtMs = it) },
    )

    private fun draft(vararg e: DraftExercise) = WorkoutDraft("c", "u", "t", 0L, exercises = e.toList())

    @Test
    fun rest_isComputedFromDoneAt_andFirstSetIsNull() {
        val sets = RestMath.loggedSets(ex("a", 90, 1_000L, 96_000L, 211_000L))
        assertNull(sets[0].restSeconds)
        assertEquals(95, sets[1].restSeconds)
        assertEquals(115, sets[2].restSeconds)
        assertEquals(listOf(1, 2, 3), sets.map { it.setIndex })
    }

    @Test
    fun rest_isPerExercise_theFirstSetOfEachExerciseIsNull() {
        val sets = RestMath.loggedSets(draft(ex("a", 90, 0L, 60_000L), ex("b", 90, 120_000L, 200_000L)))
        assertEquals(listOf<Int?>(null, 60, null, 80), sets.map { it.restSeconds })
    }

    @Test
    fun over1800Seconds_isNull_exactly1800_isKept() {
        assertNull(RestMath.between(0L, 1_801_000L))
        assertEquals(1800, RestMath.between(0L, 1_800_000L))
        assertNull(RestMath.between(10_000L, 5_000L)) // a clock that went backwards
        assertNull(RestMath.between(null, 5_000L))
        assertNull(RestMath.between(5_000L, null))
    }

    @Test
    fun undoneSets_areSkipped_andUndoClearsTheTime() {
        val sets = RestMath.loggedSets(ex("a", 90, 0L, null, 100_000L))
        assertEquals(2, sets.size)
        assertEquals(100, sets[1].restSeconds) // measured from the previous DONE set
        val d = WorkoutDraftEdits.logSet(draft(ex("a", 90, null, null)).copy(), 0, 0, 5_000L)
        assertEquals(5_000L, d.exercises[0].sets[0].doneAtMs)
        assertNull(WorkoutDraftEdits.undoSet(d, 0, 0).exercises[0].sets[0].doneAtMs)
    }

    @Test
    fun skipAndPlusMinusDoNotChangeTheRecordedRest() {
        var d = WorkoutDraftEdits.logSet(draft(ex("a", 90, null, null, null)), 0, 0, 0L)
        d = WorkoutDraftEdits.addRest(d, 15, 1_000L)
        d = WorkoutDraftEdits.skipRest(d)
        d = WorkoutDraftEdits.logSet(d, 0, 1, 40_000L)
        assertEquals(40, RestMath.loggedSets(d)[1].restSeconds)
    }

    @Test
    fun status_thresholds() {
        assertEquals(RestStatus.SHORT, RestStatus.of(71, 90)) // 78.9 %
        assertEquals(RestStatus.OK, RestStatus.of(72, 90))    // exactly 80 %
        assertEquals(RestStatus.OK, RestStatus.of(135, 90))   // exactly 150 %
        assertEquals(RestStatus.LONG, RestStatus.of(136, 90))
        assertEquals(RestStatus.UNKNOWN, RestStatus.of(null, 90))
        assertEquals(RestStatus.UNKNOWN, RestStatus.of(60, null))
        assertEquals(RestStatus.UNKNOWN, RestStatus.of(60, 0))
    }

    @Test
    fun summary_average_planned_andShortCount() {
        val sets = listOf(
            LoggedSet("a", 1, 20.0, 10, null, false, null, 90),
            LoggedSet("a", 2, 20.0, 10, null, false, 60, 90),  // short (of 90)
            LoggedSet("a", 3, 20.0, 10, null, false, 84, 90),  // ok
            LoggedSet("a", 4, 20.0, 10, null, false, 60, 90),  // short
        )
        val s = RestSummary.of(sets)
        assertEquals(68, s.avgActualSeconds) // (60+84+60)/3
        assertEquals(90, s.avgPlannedSeconds)
        assertEquals(2, s.shortCount)
        assertEquals("Avg rest 1:08 (planned 1:30) · 2 short", s.label)
    }

    @Test
    fun summary_withoutRest_orPlan() {
        val none = RestSummary.of(listOf(LoggedSet("a", 1, 20.0, 10, null, false, null, 90)))
        assertTrue(!none.hasData)
        val noPlan = RestSummary.of(listOf(LoggedSet("x", 2, 20.0, 10, null, false, 70, null)))
        assertEquals("Avg rest 1:10 · 0 short", noPlan.label)
    }

    @Test
    fun label_hasTextNotOnlyColour() {
        assertEquals("rest 1:35 · ✓ ok", restLabel(95, RestStatus.OK))
        assertEquals("rest 0:50 · ⚠ short", restLabel(50, RestStatus.SHORT))
        assertEquals("rest 2:30 · ⏱ long", restLabel(150, RestStatus.LONG))
        assertEquals("rest 1:00", restLabel(60, RestStatus.UNKNOWN))
        assertNull(restLabel(null, RestStatus.UNKNOWN))
    }

    @Test
    fun finishWorkoutPayload_carriesRestSeconds_andNullForTheFirstSet() {
        val sets = RestMath.loggedSets(ex("a", 90, 0L, 95_000L))
        val first = setPayload(sets[0])
        val second = setPayload(sets[1])
        assertTrue(first["rest_seconds"] is JsonNull)
        assertEquals(95, second["rest_seconds"]!!.jsonPrimitive.int)
        assertEquals(2, second["set_index"]!!.jsonPrimitive.int)
    }

    @Test
    fun plannedRest_isSnapshotPerSet_programEditsLaterDoNotChangeStatuses() {
        // Done against a plan of 90 s: 60 s is SHORT, 95 s is OK.
        val sets = RestMath.loggedSets(ex("a", 90, 0L, 60_000L, 155_000L))
        assertEquals(listOf<Int?>(90, 90, 90), sets.map { it.plannedRestSeconds })
        assertEquals(listOf(RestStatus.UNKNOWN, RestStatus.SHORT, RestStatus.OK), sets.map { it.restStatus })
        val session = WorkoutSession("s", "u", "t", java.time.Instant.EPOCH, java.time.Instant.EPOCH, null, sets)
        val before = session.restSummary

        // The coach later changes the program to 30 s. A new workout gets 30; the saved one is untouched.
        val edited = RestMath.loggedSets(ex("a", 30, 0L, 60_000L))
        assertEquals(30, edited[1].plannedRestSeconds)
        assertEquals(RestStatus.LONG, edited[1].restStatus)
        assertEquals(before, session.restSummary)
        assertEquals(listOf(RestStatus.UNKNOWN, RestStatus.SHORT, RestStatus.OK), session.sets.map { it.restStatus })
    }

    @Test
    fun extraExercises_haveNoPlannedRest_andPayloadCarriesTheSnapshot() {
        val extra = ex("x", 90, 0L, 60_000L).copy(fromProgram = false)
        val sets = RestMath.loggedSets(extra)
        assertNull(sets[1].plannedRestSeconds)
        assertEquals(RestStatus.UNKNOWN, sets[1].restStatus)
        assertTrue(setPayload(sets[1])["planned_rest_seconds"] is JsonNull)

        val planned = RestMath.loggedSets(ex("a", 120, 0L, 60_000L))
        assertEquals(120, setPayload(planned[1])["planned_rest_seconds"]!!.jsonPrimitive.int)
    }
}

class StartRestButtonTest {
    private val ex = DraftExercise(
        exerciseId = "a", slug = "a", name = "a", group = "upper", repsMin = 8, repsMax = 12, restSeconds = 90,
        sets = List(3) { DraftSet(weightKg = 20.0, reps = 10) },
    )
    private val start = WorkoutDraft("c", "u", "t", 0L, exercises = listOf(ex))

    @Test
    fun done_offersTheButton_andNoRestOpens() {
        val d = WorkoutDraftEdits.logSet(start, 0, 0, 5_000L)
        assertNull(d.restEndsAtMs)
        assertEquals(90, WorkoutDraftEdits.offeredRestSeconds(d))
    }

    @Test
    fun tap_startsTheCountdownAtTheTap_fromThePlannedRest() {
        val d = WorkoutDraftEdits.startRest(WorkoutDraftEdits.logSet(start, 0, 0, 5_000L), nowMs = 20_000L)
        assertEquals(110_000L, d.restEndsAtMs) // tap time + 90 s, not Done time + 90 s
        assertEquals(90_000L, WorkoutDraftEdits.restLeftMs(d, 20_000L))
        assertNull("the button is gone while the timer runs", WorkoutDraftEdits.offeredRestSeconds(d))
    }

    @Test
    fun editingASet_orAnotherDone_hidesTheButton() {
        val done = WorkoutDraftEdits.logSet(start, 0, 0, 5_000L)
        assertNull(WorkoutDraftEdits.offeredRestSeconds(WorkoutDraftEdits.stepWeight(done, 0, 1, 2.5)))
        assertNull(WorkoutDraftEdits.offeredRestSeconds(WorkoutDraftEdits.editSet(done, 0, 1, reps = 9)))
        assertNull(WorkoutDraftEdits.offeredRestSeconds(WorkoutDraftEdits.undoSet(done, 0, 0)))
        // a second Done moves the offer to that set; the last set has none
        val second = WorkoutDraftEdits.logSet(done, 0, 1, 50_000L)
        assertEquals(1, second.restOfferSet)
        assertNull(WorkoutDraftEdits.offeredRestSeconds(WorkoutDraftEdits.logSet(second, 0, 2, 90_000L)))
    }

    @Test
    fun noPlannedRest_noButton() {
        val d = WorkoutDraftEdits.logSet(start.copy(exercises = listOf(ex.copy(restSeconds = 0))), 0, 0, 5_000L)
        assertNull(WorkoutDraftEdits.offeredRestSeconds(d))
    }

    @Test
    fun restSeconds_isStillRecorded_withoutEverUsingTheTimer() {
        var d = WorkoutDraftEdits.logSet(start, 0, 0, 0L)
        d = WorkoutDraftEdits.logSet(d, 0, 1, 70_000L)
        d = WorkoutDraftEdits.logSet(d, 0, 2, 200_000L)
        assertNull(d.restEndsAtMs)
        assertEquals(listOf<Int?>(null, 70, 130), RestMath.loggedSets(d).map { it.restSeconds })
    }

    @Test
    fun offer_survivesDraftSaveAndRestore() {
        val d = WorkoutDraftEdits.logSet(start, 0, 0, 5_000L)
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        val back = json.decodeFromString(WorkoutDraft.serializer(), json.encodeToString(WorkoutDraft.serializer(), d))
        assertEquals(90, WorkoutDraftEdits.offeredRestSeconds(back))
    }
}

