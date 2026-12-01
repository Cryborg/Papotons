package com.wobblebot.papotons.keyboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

class KeyboardTest {
    @Test
    fun `both layouts share their geometry, so switching moves no key`() {
        val sizes = KeyboardLayout.entries.map { layout -> layout.letterRows.map { it.size } }

        assertEquals(1, sizes.distinct().size)
        for (layout in KeyboardLayout.entries) {
            assertTrue(layout.letterRows.all { it.size <= KEYBOARD_COLUMN_COUNT })
            // Centred: the gaps on both sides of a short row are equal.
            assertTrue(layout.letterRows.all { (KEYBOARD_COLUMN_COUNT - it.size) % 2 == 0 })
        }
        assertEquals(KEYBOARD_COLUMN_COUNT, DIGIT_KEYS.size)
    }

    @Test
    fun `each layout holds every letter once, the apostrophe and the hyphen`() {
        val expected = ('a'..'z').toList() + APOSTROPHE_KEY + HYPHEN_KEY
        for (layout in KeyboardLayout.entries) {
            assertEquals(layout.name, expected.sorted(), layout.letterRows.flatten().sorted())
        }
    }

    @Test
    fun `the alphabetical layout follows the alphabet, the AZERTY one the French keyboard`() {
        assertEquals(('a'..'z').toList(), KeyboardLayout.ALPHABETICAL.letterRows.flatten().filter { it.isLetter() })
        assertEquals(listOf("azertyuiop", "qsdfghjklm", "wxcvbn'-").map { it.toList() }, KeyboardLayout.AZERTY.letterRows)
        for (layout in KeyboardLayout.entries) {
            assertEquals(layout.name, listOf(APOSTROPHE_KEY, HYPHEN_KEY), layout.letterRows.last().takeLast(2))
        }
    }

    @Test
    fun `the switch key goes back and forth, and an unknown stored layout is the default`() {
        assertEquals(KeyboardLayout.ALPHABETICAL, KeyboardLayout.AZERTY.switched())
        assertEquals(KeyboardLayout.AZERTY, KeyboardLayout.ALPHABETICAL.switched())
        assertEquals(KeyboardLayout.ALPHABETICAL, KeyboardLayout.fromStoredName("ALPHABETICAL"))
        assertEquals(KeyboardLayout.AZERTY, KeyboardLayout.fromStoredName("DVORAK"))
        assertEquals(KeyboardLayout.AZERTY, KeyboardLayout.fromStoredName(null))
    }

    @Test
    fun `the variants cover every accented letter of French, each under its own letter first`() {
        assertEquals("àâæçéèêëîïôœùûüÿ".toList().sorted(), ACCENT_VARIANTS.values.flatMap { it.drop(1) }.sorted())
        for ((letter, variants) in ACCENT_VARIANTS) {
            assertEquals(letter, variants.first())
            assertTrue(variants.size <= KEYBOARD_COLUMN_COUNT - 1)
            // A long press on « e » must offer « é », not find it under « a ».
            for (variant in variants) assertEquals("$variant", letter, baseLetter(variant))
        }
    }

    @Test
    fun `typing appends, deleting removes one character only`() {
        val input = KeyboardInput().type('a').type('b')

        assertEquals("ab", input.text)
        assertEquals("a", input.deleteLast().text)
        assertEquals("", KeyboardInput().deleteLast().text)
    }

    @Test
    fun `the word is trimmed, and one without a letter or a digit is none`() {
        assertEquals("chat", KeyboardInput(" chat ").word)
        assertEquals("12", KeyboardInput("12").word)
        assertEquals("aujourd'hui", KeyboardInput("aujourd'hui").word)
        assertNull(KeyboardInput("  ").word)
        assertNull(KeyboardInput("'").word)
        assertNull(KeyboardInput("-").word)
        assertNull(KeyboardInput().word)
    }

    @Test
    fun `a long press types the letter and opens its variants, and a variant replaces it`() {
        val opened = KeyboardInput("caf").longPress('e')

        assertEquals("cafe", opened.text)
        assertEquals('e', opened.variantsOf)
        assertEquals(KeyboardInput("café"), opened.chooseVariant('é'))
        // Choosing the letter itself, first of its row, keeps it.
        assertEquals(KeyboardInput("cafe"), opened.chooseVariant('e'))
    }

    @Test
    fun `a long press on a key without variants types it and opens nothing`() {
        assertEquals(KeyboardInput("b"), KeyboardInput().longPress('b'))
        assertEquals(KeyboardInput("7"), KeyboardInput().longPress('7'))
    }

    @Test
    fun `a variant with no row open changes nothing`() {
        assertEquals(KeyboardInput("ab"), KeyboardInput("ab").chooseVariant('é'))
    }

    @Test
    fun `any key, delete or close brings the digits back, keeping the typed letter`() {
        val opened = KeyboardInput("ab").longPress('e')

        assertEquals(KeyboardInput("abez"), opened.type('z'))
        assertEquals(KeyboardInput("ab"), opened.deleteLast())
        assertEquals(KeyboardInput("abe"), opened.closeVariants())
    }

    private fun baseLetter(variant: Char): Char = LIGATURE_BASES[variant] ?: Normalizer.normalize("$variant", Normalizer.Form.NFD).first()

    private companion object {
        val LIGATURE_BASES = mapOf('æ' to 'a', 'œ' to 'o')
    }
}
