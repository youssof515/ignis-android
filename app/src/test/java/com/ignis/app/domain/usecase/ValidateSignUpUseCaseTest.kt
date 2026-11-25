package com.ignis.app.domain.usecase

import com.ignis.app.domain.model.SignUpError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidateSignUpUseCaseTest {

    private val validate = ValidateSignUpUseCase()

    private fun valid(
        name: String = "Alex Coach",
        email: String = "alex@ignis.app",
        password: String = "Strong123",
        confirm: String = password,
    ) = validate(name, email, password, confirm)

    @Test
    fun validInput_passes() {
        val result = valid()
        assertTrue(result.isValid)
        assertNull(result.nameError)
        assertNull(result.emailError)
        assertNull(result.passwordError)
        assertNull(result.confirmError)
    }

    @Test
    fun blankName_isRejected() {
        assertEquals(SignUpError.NameRequired, valid(name = "   ").nameError)
    }

    @Test
    fun badEmail_isRejected() {
        listOf("", "alex", "alex@", "alex@ignis", "a lex@ignis.app").forEach {
            assertEquals("email '$it'", SignUpError.EmailInvalid, valid(email = it).emailError)
        }
    }

    @Test
    fun shortPassword_isRejected() {
        assertEquals(SignUpError.PasswordTooShort, valid(password = "Ab1").passwordError)
    }

    @Test
    fun passwordWithoutDigit_isRejected() {
        assertEquals(SignUpError.PasswordNeedsLetterAndDigit, valid(password = "onlyletters").passwordError)
    }

    @Test
    fun passwordWithoutLetter_isRejected() {
        assertEquals(SignUpError.PasswordNeedsLetterAndDigit, valid(password = "12345678").passwordError)
    }

    @Test
    fun confirmMismatch_isRejected() {
        assertEquals(SignUpError.PasswordsDoNotMatch, valid(password = "Strong123", confirm = "Strong124").confirmError)
    }
}