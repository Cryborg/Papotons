package com.wobblebot.papotons.data.caregiver

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Sel 0..15 et hachés calculés hors de l'appli : `hashlib.pbkdf2_hmac("sha256", code.encode("utf-8"), bytes(range(16)), 20000, 32)`. */
internal val REFERENCE_SALT = ByteArray(16) { it.toByte() }
internal const val REFERENCE_HASH_OF_4721 = "DeYoezr6dSaLsAb9uAV6ryEuYYoXXcLMGYmPxw3vzJk="
internal const val REFERENCE_HASH_OF_ETE_2026 = "O1zvlr1sI4u13J0pYfKs3Sj0sv8fxw4QGsCZ1jI2/Xg="

class CaregiverCodeTest {
    private val salt = REFERENCE_SALT
    private val stored = CaregiverCode.hash("4721", salt)

    @Test
    fun `only the chosen code matches`() {
        assertTrue(CaregiverCode.matches("4721", salt, stored))
        assertFalse(CaregiverCode.matches("4712", salt, stored))
        assertFalse(CaregiverCode.matches("0000", salt, stored))
    }

    @Test
    fun `the same code under another salt does not match`() {
        val otherSalt = ByteArray(16) { (it + 1).toByte() }

        assertFalse(CaregiverCode.matches("4721", otherSalt, stored))
        assertFalse(CaregiverCode.hash("4721", otherSalt).contentEquals(stored))
    }

    /** Invariant 4 : un code à 4 chiffres enregistré avant les codes à lettres se vérifie toujours. */
    @Test
    fun `a four digit code hashes as it always did`() {
        assertArrayEquals(Base64.getDecoder().decode(REFERENCE_HASH_OF_4721), CaregiverCode.hash("4721", salt))
    }

    @Test
    fun `a code with letters hashes its UTF-8 bytes`() {
        assertArrayEquals(Base64.getDecoder().decode(REFERENCE_HASH_OF_ETE_2026), CaregiverCode.hash("Été 2026!", salt))
    }

    /** Un code que la règle d'aujourd'hui refuse mais dont le haché existe : la vérification ne le rejette pas. */
    @Test
    fun `checking a code ignores the character rule`() {
        val refusedToday = "ab\u263Acd"

        assertFalse(isValidCaregiverCode(refusedToday))
        assertTrue(CaregiverCode.matches(refusedToday, salt, Base64.getDecoder().decode("Pe1Q0yw7vreGwqxn6P18oL4ZJk0AbG966v7JyROraOw=")))
    }

    @Test
    fun `a code is four to ten characters`() {
        assertFalse(isValidCaregiverCode("abc"))
        assertTrue(isValidCaregiverCode("abcd"))
        assertTrue(isValidCaregiverCode("abcdefghij"))
        assertFalse(isValidCaregiverCode("abcdefghijk"))
        assertFalse(isValidCaregiverCode(""))
    }

    @Test
    fun `letters, digits, spaces and keyboard signs are allowed`() {
        assertTrue(isValidCaregiverCode("0007"))
        assertTrue(isValidCaregiverCode("47a1"))
        assertTrue(isValidCaregiverCode("Élan ça"))
        assertTrue(isValidCaregiverCode("p@ss-#1!"))
        assertTrue(isValidCaregiverCode("5€ + 2°²"))
        assertTrue(isValidCaregiverCode("«œuf»…’"))
        assertTrue(isValidCaregiverCode("_(b)[c]{d}"))
        assertTrue(isValidCaregiverCode("^`¨ = |$"))
        assertTrue(isValidCaregiverCode("©®µ¼"))
    }

    @Test
    fun `emoji, pictures and invisible characters are refused`() {
        assertFalse(isValidCaregiverCode("ab\uD83D\uDE00cd"))
        assertFalse(isValidCaregiverCode("ab\u2764\uFE0Fcd"))
        assertFalse(isValidCaregiverCode("ab☺cd"))
        assertFalse(isValidCaregiverCode("ab\tcd"))
        assertFalse(isValidCaregiverCode("ab\u00A0cd"))
        assertFalse(isValidCaregiverCode("ab\u00ADcd"))
        assertFalse(isValidCaregiverCode("ab\u200Dcd"))
        assertFalse(isValidCaregiverCode("４７２１"))
        assertFalse(isValidCaregiverCode("ab\u2460cd"))
    }

    @Test
    fun `spaces around the code do not count`() {
        assertFalse(isValidCaregiverCode("  abc  "))
        assertArrayEquals(CaregiverCode.hash("abcd", salt), CaregiverCode.hash(" abcd ", salt))
        assertTrue(CaregiverCode.matches("abcd ", salt, CaregiverCode.hash("abcd", salt)))
        assertTrue(CaregiverCode.matches("\tabcd\u00A0", salt, CaregiverCode.hash("abcd", salt)))
    }

    @Test
    fun `a decomposed accent is the same code`() {
        val composed = "\u00E9t\u00E9 1"
        val decomposed = "e\u0301te\u0301 1"

        assertTrue(isValidCaregiverCode(decomposed))
        assertTrue(CaregiverCode.matches(decomposed, salt, CaregiverCode.hash(composed, salt)))
    }

    @Test
    fun `case matters`() {
        assertFalse(CaregiverCode.matches("abcd", salt, CaregiverCode.hash("Abcd", salt)))
    }

    @Test
    fun `a code of the wrong length never matches, without throwing`() {
        assertFalse(CaregiverCode.matches("abc", salt, Base64.getDecoder().decode("F37gxkGqpUnYEZwMW46SanTfNdbAIeK92f4nRRRcoYw=")))
        assertFalse(CaregiverCode.matches("472", salt, stored))
        assertFalse(CaregiverCode.matches("ab\uD83Dcd", salt, stored))
        assertFalse(CaregiverCode.matches("47211472114", salt, stored))
    }

    @Test
    fun `new salts differ`() {
        assertFalse(CaregiverCode.newSalt().contentEquals(CaregiverCode.newSalt()))
    }
}
