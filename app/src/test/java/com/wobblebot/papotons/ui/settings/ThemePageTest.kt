package com.wobblebot.papotons.ui.settings

import android.os.Build
import com.wobblebot.papotons.domain.ThemeChoice
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePageTest {
    @Test
    fun `the tablet's choice is offered from Android 10 only, unless it is the saved one`() {
        assertEquals(listOf(ThemeChoice.LIGHT, ThemeChoice.DARK), offeredThemes(Build.VERSION_CODES.P, ThemeChoice.DARK))
        assertEquals(ThemeChoice.entries, offeredThemes(Build.VERSION_CODES.P, ThemeChoice.SYSTEM))
        assertEquals(ThemeChoice.entries, offeredThemes(Build.VERSION_CODES.Q, ThemeChoice.LIGHT))
    }
}
