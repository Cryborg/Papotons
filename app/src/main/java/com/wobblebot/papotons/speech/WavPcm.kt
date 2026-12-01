package com.wobblebot.papotons.speech

/** Mono 16-bit samples and their rate. */
class PcmAudio(val samples: ShortArray, val sampleRate: Int)

private const val RIFF_ID = "RIFF"
private const val WAVE_ID = "WAVE"
private const val FORMAT_CHUNK_ID = "fmt "
private const val DATA_CHUNK_ID = "data"
private const val RIFF_HEADER_SIZE = 12
private const val WAVE_ID_OFFSET = 8
private const val CHUNK_HEADER_SIZE = 8
private const val CHUNK_ID_SIZE = 4
private const val FORMAT_CHUNK_MIN_SIZE = 16
private const val CHANNELS_OFFSET = 2
private const val SAMPLE_RATE_OFFSET = 4
private const val BITS_PER_SAMPLE_OFFSET = 14
private const val PCM_FORMAT = 1
private const val MONO = 1
private const val BITS_PER_SAMPLE = 16
private const val BYTES_PER_SAMPLE = 2
private const val BYTE_MASK = 0xFF
private const val SHORT_MASK = 0xFFFF
private const val BITS_PER_BYTE = 8

/** The samples of a PCM 16-bit mono WAV file, as text-to-speech engines write them; `null` for any other content. */
fun readPcm16Mono(bytes: ByteArray): PcmAudio? {
    if (bytes.size < RIFF_HEADER_SIZE || bytes.ascii(0) != RIFF_ID || bytes.ascii(WAVE_ID_OFFSET) != WAVE_ID) return null
    var sampleRate: Int? = null
    var offset = RIFF_HEADER_SIZE
    while (offset + CHUNK_HEADER_SIZE <= bytes.size) {
        val size = bytes.int32(offset + CHUNK_ID_SIZE)
        val body = offset + CHUNK_HEADER_SIZE
        if (size < 0 || body.toLong() + size > bytes.size) return null
        when (bytes.ascii(offset)) {
            FORMAT_CHUNK_ID -> {
                if (size < FORMAT_CHUNK_MIN_SIZE) return null
                val isPcm16Mono = bytes.int16(body) == PCM_FORMAT &&
                    bytes.int16(body + CHANNELS_OFFSET) == MONO &&
                    bytes.int16(body + BITS_PER_SAMPLE_OFFSET) == BITS_PER_SAMPLE
                if (!isPcm16Mono) return null
                sampleRate = bytes.int32(body + SAMPLE_RATE_OFFSET)
            }
            DATA_CHUNK_ID -> {
                val rate = sampleRate?.takeIf { it > 0 } ?: return null
                val samples = ShortArray(size / BYTES_PER_SAMPLE) { bytes.int16(body + it * BYTES_PER_SAMPLE).toShort() }
                return PcmAudio(samples, rate)
            }
        }
        // RIFF chunks are padded to an even size.
        offset = body + size + (size and 1)
    }
    return null
}

private fun ByteArray.ascii(offset: Int): String = String(this, offset, CHUNK_ID_SIZE, Charsets.US_ASCII)

private fun ByteArray.int16(offset: Int): Int = (this[offset].toInt() and BYTE_MASK) or (this[offset + 1].toInt() shl BITS_PER_BYTE)

private fun ByteArray.int32(offset: Int): Int = (int16(offset) and SHORT_MASK) or (int16(offset + BYTES_PER_SAMPLE) shl (BYTES_PER_SAMPLE * BITS_PER_BYTE))
