package com.ignis.app.data.remote

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class TimestampParseTest {
    @Test
    fun parsesPostgresOffsetAndZ() {
        val expected = Instant.parse("2026-12-03T17:09:54.489Z")
        assertEquals(expected, parseTimestamp("2026-12-03T17:09:54.489+00:00"))
        assertEquals(expected, parseTimestamp("2026-12-03T17:09:54.489Z"))
        assertEquals(expected, parseTimestamp("2026-12-03T19:09:54.489+02:00"))
        assertEquals(Instant.parse("2026-12-03T17:09:54Z"), parseTimestamp("2026-12-03T17:09:54+00:00"))
    }
}
