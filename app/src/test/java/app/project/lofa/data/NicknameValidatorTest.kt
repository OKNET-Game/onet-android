package app.project.lofa.data

import app.project.lofa.data.NicknameValidationResult
import app.project.lofa.data.NicknameValidator
import org.junit.Assert.assertEquals
import org.junit.Test

class NicknameValidatorTest {

    @Test
    fun validate_acceptsValidNicknamesAndTrimsSpaces() {
        assertEquals(NicknameValidationResult.Valid("Guest"), NicknameValidator.validate("Guest"))
        assertEquals(NicknameValidationResult.Valid("Budi Santoso"), NicknameValidator.validate("  Budi Santoso  "))
        assertEquals(NicknameValidationResult.Valid("abc"), NicknameValidator.validate("abc"))
        assertEquals(NicknameValidationResult.Valid("Player1234567890"), NicknameValidator.validate("Player1234567890"))
    }

    @Test
    fun validate_rejectsEmptyAndTooShort() {
        assertEquals(NicknameValidationResult.Empty, NicknameValidator.validate(""))
        assertEquals(NicknameValidationResult.Empty, NicknameValidator.validate("     "))
        assertEquals(NicknameValidationResult.TooShort, NicknameValidator.validate("ab"))
        assertEquals(NicknameValidationResult.TooShort, NicknameValidator.validate("  a  "))
    }

    @Test
    fun validate_rejectsTooLong() {
        assertEquals(NicknameValidationResult.TooLong, NicknameValidator.validate("Player12345678901"))
    }

    @Test
    fun validate_rejectsSpecialSymbols() {
        assertEquals(NicknameValidationResult.InvalidCharacters, NicknameValidator.validate("Budi@123"))
        assertEquals(NicknameValidationResult.InvalidCharacters, NicknameValidator.validate("Player_1"))
        assertEquals(NicknameValidationResult.InvalidCharacters, NicknameValidator.validate("Ani!"))
        assertEquals(NicknameValidationResult.InvalidCharacters, NicknameValidator.validate("A-B"))
    }
}
