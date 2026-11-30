package com.wobblebot.papotons.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeChoiceTest {
    /** Les valeurs stockées sont un format (base et `.obz`) : en changer une changerait un thème enregistré. */
    @Test
    fun `each theme reads back from its stored value`() {
        assertEquals(mapOf(ThemeChoice.LIGHT to "light", ThemeChoice.DARK to "dark", ThemeChoice.SYSTEM to "system"), ThemeChoice.entries.associateWith { it.storedValue })
        for (theme in ThemeChoice.entries) assertEquals(theme, ThemeChoice.fromStored(theme.storedValue))
    }

    @Test
    fun `an unknown or missing value is light`() {
        assertEquals(ThemeChoice.LIGHT, ThemeChoice.fromStored(null))
        assertEquals(ThemeChoice.LIGHT, ThemeChoice.fromStored("DARK"))
        assertEquals(ThemeChoice.LIGHT, ThemeChoice.fromStored(""))
    }

    @Test
    fun `only the tablet's choice follows the system`() {
        assertEquals(listOf(false, false), listOf(false, true).map(ThemeChoice.LIGHT::isDark))
        assertEquals(listOf(true, true), listOf(false, true).map(ThemeChoice.DARK::isDark))
        assertEquals(listOf(false, true), listOf(false, true).map(ThemeChoice.SYSTEM::isDark))
    }
}
