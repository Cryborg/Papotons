package com.wobblebot.papotons.ui.edit

import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.caregiver.isValidCaregiverCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodeErrorTest {
    @Test
    fun `a new code is four to ten allowed characters typed twice the same`() {
        assertNull(codeError("4721", "4721"))
        assertNull(codeError("Élan ça!", "Élan ça!"))
        assertEquals(R.string.caregiver_code_length, codeError("472", "472"))
        assertEquals(R.string.caregiver_code_length, codeError("abcdefghijk", "abcdefghijk"))
        assertEquals(R.string.caregiver_code_length, codeError("", ""))
        assertEquals(R.string.caregiver_code_characters, codeError("ab\uD83D\uDE00cd", "ab\uD83D\uDE00cd"))
        assertEquals(R.string.caregiver_code_mismatch, codeError("4721", "4712"))
        assertEquals(R.string.caregiver_code_mismatch, codeError("Abcd", "abcd"))
        assertEquals(R.string.caregiver_code_mismatch, codeError("4721", ""))
    }

    /** `hash` lève sur un code que `isValidCaregiverCode` refuse : `codeError` doit refuser les mêmes. */
    @Test
    fun `a code without error is a valid code`() {
        listOf("4721", "abc", "abcdefghijk", " abcd ", "ab\uD83D\uDE00cd", "ab\tcd", "e\u0301te\u0301 1", "  ").forEach { code ->
            assertEquals(code, isValidCaregiverCode(code), codeError(code, code) == null)
        }
    }

    @Test
    fun `the code is checked before its confirmation`() {
        assertEquals(R.string.caregiver_code_length, codeError("472", "4712"))
        // Un emoji compte deux `Char` : il se dit avant la longueur, qu'il fausse.
        assertEquals(R.string.caregiver_code_characters, codeError("a\uD83D\uDE00", "a\uD83D\uDE00"))
        assertEquals(R.string.caregiver_code_characters, codeError("ab\uD83D\uDE00cd", "abcde"))
    }

    @Test
    fun `spaces around and decomposed accents do not make two codes differ`() {
        assertNull(codeError(" abcd", "abcd "))
        assertNull(codeError("\u00E9t\u00E9 1", "e\u0301te\u0301 1"))
    }
}
