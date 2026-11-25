package com.ignis.app.domain.progression

import com.ignis.app.domain.model.Equipment
import com.ignis.app.domain.volume.PerformedSet
import com.ignis.app.domain.volume.SetType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressionEngineTest {

    private val engine = ProgressionEngine()
    private val date = LocalDate.of(2026, 11, 17)

    private fun barbell(load: Double = 80.0) = Prescription(8, 10, 1, 2, load, Equipment.BARBELL)

    private fun set(
        load: Double = 80.0,
        reps: Int,
        rir: Int? = 1,
        failed: Boolean = false,
        type: SetType = SetType.WORKING,
    ) = PerformedSet("bench", date, type, reps, load, rir, failed = failed)

    @Test
    fun failedSet_decreasesToSeventyFive() {
        val s = engine.suggestNext(barbell(), listOf(set(reps = 8, rir = 1), set(reps = 7, rir = 0, failed = true)))
        assertEquals(LoadAction.DECREASE, s.action)
        assertEquals(75.0, s.nextLoadKg!!, 1e-9)
        assertEquals(SuggestionReason.FAILED_SET, s.reason)
        assertEquals(98.7, s.basedOnE1rm!!, 0.05)
        assertEquals(1, s.failedSets)
    }

    @Test
    fun allSetsAtTopOfRange_increaseOneStep() {
        val s = engine.suggestNext(barbell(), List(3) { set(reps = 10, rir = 2) })
        assertEquals(LoadAction.INCREASE, s.action)
        assertEquals(82.5, s.nextLoadKg!!, 1e-9)
        assertEquals(SuggestionReason.TOP_OF_RANGE_REACHED, s.reason)
        assertEquals(0, s.failedSets)
    }

    @Test
    fun withinRange_keepsTheLoad() {
        val s = engine.suggestNext(barbell(), listOf(set(reps = 9, rir = 1), set(reps = 8, rir = 1)))
        assertEquals(LoadAction.KEEP, s.action)
        assertEquals(80.0, s.nextLoadKg!!, 1e-9)
        assertEquals(SuggestionReason.WITHIN_RANGE, s.reason)
    }

    @Test
    fun severeFailure_isClampedToTenPercent() {
        val s = engine.suggestNext(barbell(), listOf(set(reps = 2, rir = 0, failed = true)))
        assertEquals(LoadAction.DECREASE, s.action)
        assertEquals(72.5, s.nextLoadKg!!, 1e-9) // 80 * 0.9 = 72 -> rounded UP to the 2.5 step
    }

    @Test
    fun dumbbell_usesTwoKgSteps() {
        val db = Prescription(8, 12, 1, 2, 20.0, Equipment.DUMBBELL)
        val up = engine.suggestNext(db, List(3) { set(load = 20.0, reps = 12, rir = 2) })
        assertEquals(22.0, up.nextLoadKg!!, 1e-9)

        // 20 kg x 6 failed: e1rm = 20*(1+6/30)=24; target = 24 / (1+(8+1.5)/30) = 18.23 -> 18.0 (steps of 2)
        val down = engine.suggestNext(db, listOf(set(load = 20.0, reps = 6, rir = 0, failed = true)))
        assertEquals(18.0, down.nextLoadKg!!, 1e-9)
        assertEquals(LoadAction.DECREASE, down.action)
    }

    @Test
    fun machineAndCable_useTheirOwnSteps() {
        val machine = Prescription(10, 12, 1, 2, 60.0, Equipment.MACHINE)
        assertEquals(65.0, engine.suggestNext(machine, List(3) { set(load = 60.0, reps = 12, rir = 2) }).nextLoadKg!!, 1e-9)
        val kb = Prescription(8, 10, 1, 2, 16.0, Equipment.KETTLEBELL)
        assertEquals(20.0, engine.suggestNext(kb, List(3) { set(load = 16.0, reps = 10, rir = 2) }).nextLoadKg!!, 1e-9)
    }

    @Test
    fun bodyweight_addsReps() {
        val p = Prescription(8, 12, 1, 2, 0.0, Equipment.BODYWEIGHT)
        val s = engine.suggestNext(p, listOf(set(load = 0.0, reps = 12, rir = 2)))
        assertEquals(LoadAction.ADD_REPS, s.action)
        assertEquals(SuggestionReason.BODYWEIGHT, s.reason)
        assertEquals(Equipment.BAND, Equipment.fromServer("band"))
        assertEquals(LoadAction.ADD_REPS, engine.suggestNext(p.copy(equipment = Equipment.BAND), listOf(set(load = 0.0, reps = 5))).action)
    }

    @Test
    fun warmUpsAndDropSets_areIgnored() {
        val s = engine.suggestNext(
            barbell(),
            listOf(
                set(load = 40.0, reps = 3, type = SetType.WARM_UP),
                set(load = 60.0, reps = 2, type = SetType.DROP, failed = true),
                set(reps = 9, rir = 1),
            ),
        )
        assertEquals(LoadAction.KEEP, s.action)
        assertEquals(0, s.failedSets)
    }

    @Test
    fun noWorkingSets_isNoData() {
        val none = engine.suggestNext(barbell(), emptyList())
        assertEquals(LoadAction.KEEP, none.action)
        assertEquals(SuggestionReason.NO_DATA, none.reason)
        assertEquals(80.0, none.nextLoadKg!!, 1e-9)
        assertNull(none.basedOnE1rm)

        val onlyWarmUps = engine.suggestNext(barbell(), listOf(set(reps = 5, type = SetType.WARM_UP)))
        assertEquals(SuggestionReason.NO_DATA, onlyWarmUps.reason)
    }

    @Test
    fun belowRepRange_withoutFailure_decreasesWithThatReason() {
        val s = engine.suggestNext(barbell(), listOf(set(reps = 6, rir = 1), set(reps = 6, rir = 1)))
        assertEquals(LoadAction.DECREASE, s.action)
        assertEquals(SuggestionReason.BELOW_RANGE, s.reason)
        assertEquals(0, s.failedSets)
        assertNotNull(s.basedOnE1rm)
    }

    @Test
    fun topOfRangeButTooEasy_requiresEnoughRir() {
        // reps are 10 but RIR 0 on one set: below the RIR minimum 1 -> not an increase
        val s = engine.suggestNext(barbell(), listOf(set(reps = 10, rir = 2), set(reps = 10, rir = 0)))
        assertEquals(LoadAction.KEEP, s.action)
    }

    @Test
    fun missingRir_doesNotBlockAnIncrease() {
        val s = engine.suggestNext(barbell(), List(3) { set(reps = 10, rir = null) })
        assertEquals(LoadAction.INCREASE, s.action)
    }

    @Test
    fun decreaseNeverRaisesTheLoad() {
        // a set just below the range at a light load would compute a HIGHER load; cap it at the current load
        val s = engine.suggestNext(barbell(100.0), listOf(set(load = 100.0, reps = 7, rir = 3)))
        assertEquals(LoadAction.KEEP, s.action)
        assertEquals(100.0, s.nextLoadKg!!, 1e-9)
    }

    @Test
    fun customConfig_changesIncrementsAndLimits() {
        val config = ProgressionConfig(
            incrementKg = mapOf(Equipment.BARBELL to 1.25),
            maxDecreasePercent = 5.0,
            maxIncreaseSteps = 2,
        )
        val custom = ProgressionEngine(config)
        assertEquals(82.5, custom.suggestNext(barbell(), List(3) { set(reps = 10, rir = 2) }).nextLoadKg!!, 1e-9)
        // 5% floor: 80 * 0.95 = 76 -> rounded UP to 1.25 steps = 76.25
        assertEquals(76.25, custom.suggestNext(barbell(), listOf(set(reps = 2, rir = 0, failed = true))).nextLoadKg!!, 1e-9)
    }

    @Test
    fun e1rm_andLoadForReps_areInverses() {
        listOf(60.0 to 5, 80.0 to 8, 100.0 to 3, 20.0 to 12).forEach { (load, reps) ->
            val e1rm = estimateE1rm(load, reps, 2)
            assertEquals(load, loadForReps(e1rm, reps, 2), 1e-9)
        }
        assertEquals(80.0 * (1 + 8 / 30.0), estimateE1rm(80.0, 7, 1), 1e-9)
        assertEquals(98.667, estimateE1rm(80.0, 7, 0), 0.001)
    }
}