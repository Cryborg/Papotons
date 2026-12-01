package com.wobblebot.papotons.speech

import com.wobblebot.papotons.domain.SpeechRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MIN_TABLET_PERCENT = 10
private const val MAX_TABLET_PERCENT = 600

/** Past `Int.MAX_VALUE / 150`: multiplying it by a speed in `Int` would overflow. */
private const val ABSURD_TABLET_PERCENT = 20_000_000

class EngineSpeechRateTest {
    /** What `TextToSpeech.setSpeechRate` keeps: `(int) (rate * 100)`, computed in float like Android. */
    private fun keptByAndroid(rate: Float): Int = (rate * 100).toInt()

    @Test
    fun `normal keeps the tablet's own rate, to the percent`() {
        for (tablet in MIN_TABLET_PERCENT..MAX_TABLET_PERCENT) {
            assertEquals("tablet at $tablet %", tablet, keptByAndroid(engineSpeechRate(tablet, SpeechRate.NORMAL)))
        }
    }

    @Test
    fun `every speed is its share of the tablet's rate, rounded to the percent`() {
        for (tablet in MIN_TABLET_PERCENT..MAX_TABLET_PERCENT) {
            for (rate in SpeechRate.entries) {
                val wanted = Math.round(tablet * rate.percent / 100.0).toInt()
                assertEquals("tablet at $tablet %, $rate", wanted, keptByAndroid(engineSpeechRate(tablet, rate)))
            }
        }
    }

    @Test
    fun `the slowest speed of the slowest tablet still reaches the engine, which refuses zero`() {
        assertEquals(1, keptByAndroid(engineSpeechRate(1, SpeechRate.VERY_SLOW)))
    }

    @Test
    fun `a broken tablet rate of zero or below counts as Android's default`() {
        for (tablet in listOf(0, -50)) {
            assertEquals("tablet at $tablet %", SpeechRate.SLOW.percent, keptByAndroid(engineSpeechRate(tablet, SpeechRate.SLOW)))
        }
    }

    @Test
    fun `an absurdly high tablet rate never overflows into the slowest speed`() {
        assertTrue(engineSpeechRate(ABSURD_TABLET_PERCENT, SpeechRate.VERY_FAST) > ABSURD_TABLET_PERCENT / 100f)
    }
}
