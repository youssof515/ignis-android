package com.ignis.app.domain.usecase

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class CalculateAgeUseCaseTest {
    private val age = CalculateAgeUseCase()
    private val today = LocalDate.of(2026, 11, 17)

    @Test
    fun birthdayToday_hasTurnedOlder() {
        assertEquals(30, age(LocalDate.of(1996, 11, 17), today))
    }

    @Test
    fun birthdayTomorrow_isStillYounger() {
        assertEquals(29, age(LocalDate.of(1996, 11, 18), today))
    }

    @Test
    fun birthdayYesterday_hasTurnedOlder() {
        assertEquals(30, age(LocalDate.of(1996, 11, 16), today))
    }

    @Test
    fun leapDayBirthday_isHandled() {
        assertEquals(26, age(LocalDate.of(2000, 2, 29), LocalDate.of(2026, 3, 1)))
        assertEquals(25, age(LocalDate.of(2000, 2, 29), LocalDate.of(2026, 2, 28)))
    }
}