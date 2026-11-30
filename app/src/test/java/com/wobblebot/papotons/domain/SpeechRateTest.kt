package com.wobblebot.papotons.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechRateTest {
    /** The stored percentages are a format (base and `.obz`): changing one would change a saved speed. */
    @Test
    fun `each speed reads back from its stored percentage`() {
        assertEquals(listOf(50, 75, 100, 125, 150), SpeechRate.entries.map { it.percent })
        for (rate in SpeechRate.entries) assertEquals(rate, SpeechRate.fromPercent(rate.percent))
    }

    @Test
    fun `an unknown or missing percentage is the normal speed, not the first one`() {
        assertEquals(SpeechRate.NORMAL, SpeechRate.fromPercent(null))
        assertEquals(SpeechRate.NORMAL, SpeechRate.fromPercent(60))
        assertEquals(SpeechRate.NORMAL, SpeechRate.fromPercent(-75))
    }
}
