package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.WeightEntry
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SevenDayAverageUseCaseTest {
    private val average = SevenDayAverageUseCase()
    private val today = LocalDate.of(2026, 11, 17)

    private fun entry(daysAgo: Int, kg: Double) = WeightEntry(today.minusDays(daysAgo.toLong()), kg)

    @Test
    fun empty_returnsNull() {
        assertNull(average(emptyList(), today))
    }

    @Test
    fun onlyOldEntries_returnsNull() {
        assertNull(average(listOf(entry(7, 80.0), entry(30, 81.0)), today))
    }

    @Test
    fun entriesOlderThanSevenDays_areIgnored() {
        // today and 6 days ago count (7 days including today); 7 days ago does not.
        val result = average(listOf(entry(0, 80.0), entry(6, 82.0), entry(7, 100.0)), today)
        assertEquals(81.0, result!!, 0.0001)
    }

    @Test
    fun roundsToOneDecimal() {
        // (82.0 + 82.1 + 82.3) / 3 = 82.1333... -> 82.1
        assertEquals(82.1, average(listOf(entry(0, 82.0), entry(1, 82.1), entry(2, 82.3)), today)!!, 0.0001)
        // (80.0 + 80.1) / 2 = 80.05 -> 80.1 (half up)
        assertEquals(80.1, average(listOf(entry(0, 80.0), entry(1, 80.1)), today)!!, 0.0001)
    }

    @Test
    fun futureEntries_areIgnored() {
        assertEquals(80.0, average(listOf(entry(0, 80.0), entry(-1, 200.0)), today)!!, 0.0001)
    }
}