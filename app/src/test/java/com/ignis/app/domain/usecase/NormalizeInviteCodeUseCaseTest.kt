package com.ignis.app.domain.usecase

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NormalizeInviteCodeUseCaseTest {

    private val normalize = NormalizeInviteCodeUseCase()

    @Test
    fun trimsAndUppercases() {
        assertEquals("A7F2K9", normalize(" a7f2k9 "))
    }

    @Test
    fun alreadyValid_isUnchanged() {
        assertEquals("ABC123", normalize("ABC123"))
    }

    @Test
    fun wrongLength_isInvalid() {
        listOf("", "ABC12", "ABC1234", "  ab  ").forEach { assertNull("'$it'", normalize(it)) }
    }

    @Test
    fun symbols_areInvalid() {
        listOf("ABC-12", "ABC 12", "ABC12!", "ÄBC123").forEach { assertNull("'$it'", normalize(it)) }
    }
}