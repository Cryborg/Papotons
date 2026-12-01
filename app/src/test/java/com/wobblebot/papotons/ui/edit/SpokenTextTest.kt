package com.wobblebot.papotons.ui.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Ce que « Écouter » fait entendre et ce que l'enregistrement garde : une seule règle. */
class SpokenTextTest {
    @Test
    fun `the spoken text wins over the label, spaces collapsed`() {
        assertEquals("un verre d'eau", spokenTextOf(label = "eau", spokenText = "  un   verre\td'eau "))
    }

    @Test
    fun `a blank spoken text falls back to the label, spaces collapsed`() {
        assertEquals("eau fraîche", spokenTextOf(label = " eau   fraîche ", spokenText = "   "))
    }

    @Test
    fun `nothing typed gives nothing to say`() {
        assertEquals("", spokenTextOf(label = "  ", spokenText = ""))
    }

    @Test
    fun `a spoken text different from the label is saved, spaces collapsed`() {
        assertEquals("un verre d'eau", savedSpokenText(label = "eau", spokenText = " un  verre d'eau"))
    }

    @Test
    fun `a spoken text equal to the label once spaces are collapsed is not saved`() {
        assertNull(savedSpokenText(label = "eau  fraîche", spokenText = " eau fraîche "))
    }

    @Test
    fun `a blank spoken text is not saved`() {
        assertNull(savedSpokenText(label = "eau", spokenText = "  "))
    }
}
