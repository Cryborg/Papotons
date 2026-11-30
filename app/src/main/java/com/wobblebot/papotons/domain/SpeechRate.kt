package com.wobblebot.papotons.domain

/** The stored percentage of [SpeechRate.NORMAL], also the column's default. */
const val NORMAL_SPEECH_RATE_PERCENT = 100

/**
 * How fast a user's words are read, as a percentage of the tablet's own speech rate: [NORMAL]
 * keeps the tablet's rate. Stored as [percent] (in the base and the `.obz`), never by name.
 */
enum class SpeechRate(val percent: Int) {
    VERY_SLOW(50),
    SLOW(75),
    NORMAL(NORMAL_SPEECH_RATE_PERCENT),
    FAST(125),
    VERY_FAST(150),
    ;

    companion object {
        /** Absent, from another version or scrambled: normal, never a refusal. */
        fun fromPercent(percent: Int?): SpeechRate = entries.firstOrNull { it.percent == percent } ?: NORMAL
    }
}
