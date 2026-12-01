package com.wobblebot.papotons.speech

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.random.Random

private const val RATE = 24_000
private const val PULSE_HALF_WIDTH = 12
private const val PULSE_AMPLITUDE = 10_000
private const val SYLLABLE_START_SECONDS = 0.2
private const val SYLLABLE_END_SECONDS = 0.6
private const val TOTAL_SECONDS = 0.7

class QuestionIntonationTest {
    /** A voice whose pitch falls from 200 to 140 Hz, as a local voice ends a sentence. */
    private val fallingSyllable = pulses(startPitch = 200.0, endPitch = 140.0)

    @Test
    fun `the last syllable rises instead of falling`() {
        val raised = checkNotNull(riseFinalSyllable(fallingSyllable, RATE))

        val before = pitchNear(fallingSyllable, SYLLABLE_END_SECONDS)
        val after = pitchNear(raised, SYLLABLE_END_SECONDS)
        assertTrue("original end pitch $before", before < 160)
        assertTrue("raised end pitch $after", after > 1.3 * 200)
    }

    @Test
    fun `a syllable that already rises is left as it is`() {
        assertNull(riseFinalSyllable(pulses(startPitch = 200.0, endPitch = 300.0), RATE))
    }

    @Test
    fun `a long silence after the syllable does not stop its rise`() {
        val raised = checkNotNull(riseFinalSyllable(fallingSyllable + ShortArray(RATE), RATE))

        assertTrue(pitchNear(raised, SYLLABLE_END_SECONDS) > 1.3 * 200)
    }

    @Test
    fun `only the last half second of a long syllable is analysed and raised`() {
        val longSyllable = pulses(startPitch = 200.0, endPitch = 140.0, seconds = 1.0, totalSeconds = 1.3)

        val raised = checkNotNull(riseFinalSyllable(longSyllable, RATE))

        val untouched = (0.69 * RATE).toInt()
        assertArrayEquals(longSyllable.copyOf(untouched), raised.copyOf(untouched))
        assertTrue(pitchNear(raised, 1.2) > 1.5 * pitchNear(longSyllable, 1.2))
    }

    @Test
    fun `length and what comes before the syllable are kept`() {
        val raised = checkNotNull(riseFinalSyllable(fallingSyllable, RATE))

        assertEquals(fallingSyllable.size, raised.size)
        val untouched = (SYLLABLE_START_SECONDS * RATE).toInt()
        assertArrayEquals(fallingSyllable.copyOf(untouched), raised.copyOf(untouched))
    }

    @Test
    fun `noise or a too short sound is left as it is`() {
        val random = Random(seed = 42)
        val noise = ShortArray((TOTAL_SECONDS * RATE).toInt()) { random.nextInt(-5_000, 5_000).toShort() }
        assertNull(riseFinalSyllable(noise, RATE))
        assertNull(riseFinalSyllable(ShortArray(RATE), RATE))
        assertNull(riseFinalSyllable(pulses(startPitch = 200.0, endPitch = 200.0, seconds = 0.01), RATE))
    }

    /** Silence, then one narrow pulse per period from [startPitch] to [endPitch], then silence. */
    private fun pulses(
        startPitch: Double,
        endPitch: Double,
        seconds: Double = SYLLABLE_END_SECONDS - SYLLABLE_START_SECONDS,
        totalSeconds: Double = TOTAL_SECONDS,
    ): ShortArray {
        val samples = ShortArray((totalSeconds * RATE).toInt())
        var time = SYLLABLE_START_SECONDS
        while (time < SYLLABLE_START_SECONDS + seconds) {
            val center = (time * RATE).roundToInt()
            for (offset in -PULSE_HALF_WIDTH..PULSE_HALF_WIDTH) {
                samples[center + offset] = (PULSE_AMPLITUDE * 0.5 * (1 + cos(PI * offset / PULSE_HALF_WIDTH))).roundToInt().toShort()
            }
            val progress = (time - SYLLABLE_START_SECONDS) / seconds
            time += 1 / (startPitch + (endPitch - startPitch) * progress)
        }
        return samples
    }

    /** The pitch from the spacing of the last pulses ending 10 ms before [seconds], away from the crossfade. */
    private fun pitchNear(samples: ShortArray, seconds: Double): Double {
        val end = ((seconds - 0.01) * RATE).toInt()
        val start = end - (0.03 * RATE).toInt()
        val threshold = PULSE_AMPLITUDE / 2
        val peaks = (start until end).filter { index ->
            samples[index] > threshold && samples[index] >= samples[index - 1] && samples[index] > samples[index + 1]
        }
        return RATE * (peaks.size - 1).toDouble() / (peaks.last() - peaks.first())
    }
}
