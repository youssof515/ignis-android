package com.ignis.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UserRoleTest {
    @Test
    fun parsesCaseInsensitively() {
        assertEquals(UserRole.COACH, UserRole.fromServer("coach"))
        assertEquals(UserRole.COACH, UserRole.fromServer("COACH"))
        assertEquals(UserRole.COACH, UserRole.fromServer(" Coach "))
        assertEquals(UserRole.ATHLETE, UserRole.fromServer("athlete"))
        assertEquals(UserRole.ATHLETE, UserRole.fromServer("ATHLETE"))
    }

    @Test
    fun unknownIsNeverAthlete() {
        assertNull(UserRole.fromServer(null))
        assertNull(UserRole.fromServer(""))
        assertNull(UserRole.fromServer("admin"))
    }
}