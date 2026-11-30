package com.wobblebot.papotons.speech

import com.wobblebot.papotons.domain.SpeechRate

private const val PERCENT = 100

/** The tablet's speech rate when Android has none set, in percent (Android's own default, not public). */
internal const val ANDROID_DEFAULT_SPEECH_RATE_PERCENT = 100

/** Below 1 %, `setSpeechRate` refuses the rate. */
private const val MIN_ENGINE_PERCENT = 1

/** Half a percent, so that Android's truncation (`(int) (rate * 100)`) lands on the wanted percent and not one below. */
private const val TRUNCATION_MARGIN = 0.5f

/**
 * The value for `TextToSpeech.setSpeechRate`: [rate] applied to the tablet's own rate, in percent.
 * A tablet rate of zero or below (a broken setting) counts as Android's default rather than silencing the voice.
 */
internal fun engineSpeechRate(tabletPercent: Int, rate: SpeechRate): Float {
    val tablet = tabletPercent.takeIf { it > 0 } ?: ANDROID_DEFAULT_SPEECH_RATE_PERCENT
    val percent = ((tablet.toLong() * rate.percent + PERCENT / 2) / PERCENT).toInt().coerceAtLeast(MIN_ENGINE_PERCENT)
    return (percent + TRUNCATION_MARGIN) / PERCENT
}
