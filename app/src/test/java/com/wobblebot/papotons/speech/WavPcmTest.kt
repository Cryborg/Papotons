package com.wobblebot.papotons.speech

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class WavPcmTest {
    private val samples = shortArrayOf(0, 1, -2, 300, -32768, 32767)

    @Test
    fun `a PCM 16-bit mono file gives its samples and rate`() {
        val audio = checkNotNull(readPcm16Mono(wav()))

        assertEquals(24_000, audio.sampleRate)
        assertArrayEquals(samples, audio.samples)
    }

    @Test
    fun `chunks before the samples are skipped, odd sizes padded`() {
        val audio = checkNotNull(readPcm16Mono(wav(extraChunk = byteArrayOf(1, 2, 3))))

        assertArrayEquals(samples, audio.samples)
    }

    @Test
    fun `anything but PCM 16-bit mono is refused`() {
        assertNull(readPcm16Mono(wav(channels = 2)))
        assertNull(readPcm16Mono(wav(bitsPerSample = 8)))
        assertNull(readPcm16Mono(wav(format = 3)))
        assertNull(readPcm16Mono(wav().copyOf(wav().size - 1)))
        assertNull(readPcm16Mono(wav().also { it[0] = 'X'.code.toByte() }))
        assertNull(readPcm16Mono(ByteArray(0)))
    }

    private fun wav(channels: Int = 1, bitsPerSample: Int = 16, format: Int = 1, extraChunk: ByteArray? = null): ByteArray {
        val body = ByteArrayOutputStream()
        body.ascii("WAVE")
        body.ascii("fmt ")
        body.int32(16)
        body.int16(format)
        body.int16(channels)
        body.int32(24_000)
        body.int32(24_000 * 2)
        body.int16(2)
        body.int16(bitsPerSample)
        if (extraChunk != null) {
            body.ascii("LIST")
            body.int32(extraChunk.size)
            body.write(extraChunk)
            if (extraChunk.size % 2 == 1) body.write(0)
        }
        body.ascii("data")
        body.int32(samples.size * 2)
        samples.forEach { body.int16(it.toInt()) }
        val file = ByteArrayOutputStream()
        file.ascii("RIFF")
        file.int32(body.size())
        file.write(body.toByteArray())
        return file.toByteArray()
    }

    private fun ByteArrayOutputStream.ascii(text: String) = write(text.toByteArray(Charsets.US_ASCII))

    private fun ByteArrayOutputStream.int16(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }

    private fun ByteArrayOutputStream.int32(value: Int) {
        int16(value and 0xFFFF)
        int16((value shr 16) and 0xFFFF)
    }
}
