package com.wobblebot.papotons.speech

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** End pitch over start pitch of the last syllable: what Google's online French voice does on a question. */
private const val QUESTION_RISE_RATIO = 1.5

/** Above 1, the rise speeds up towards the end of the syllable, as a spoken question does. */
private const val RISE_CURVE_EXPONENT = 1.3
private const val HOP_SECONDS = 0.005
private const val WINDOW_SECONDS = 0.03
private const val MIN_PITCH_HZ = 70
private const val MAX_PITCH_HZ = 400

/** Autocorrelation at the period over energy: below, the frame is noise (a consonant), not a voice. */
private const val PERIODICITY_THRESHOLD = 0.4

/** Below this share of the loudest frame's energy, a frame is silence. */
private const val SILENCE_ENERGY_SHARE = 0.05

/** Unvoiced frames tolerated inside the last syllable (a short dip of the pitch tracker). */
private const val MAX_GAP_FRAMES = 2

/** Fewer pitch periods than this: not a syllable worth raising. */
private const val MIN_PERIODS = 4

/** An end pitch this much above the start: the voice already asks (Google's online voice does). */
private const val ALREADY_RISING_RATIO = 1.2

/** The last periods averaged to read the end pitch, steadier than one period. */
private const val END_PERIODS = 3

/** A period peak below this share of the previous one: the voice has stopped. */
private const val MIN_PEAK_SHARE = 0.3

/** The return to the original sound after the raised syllable, so no click is heard. */
private const val CROSSFADE_SECONDS = 0.005
private const val MIN_WEIGHT = 1e-3

/** The next period peak is looked for within the period divided by this, on each side of where it is expected. */
private const val PEAK_SEARCH_PERIOD_DIVISOR = 4

/** Only the end of the voice is analysed: the autocorrelation is costly, and the last syllable is all we raise. */
private const val ANALYSED_SECONDS = 0.5

/**
 * [samples] with the pitch of their last voiced syllable rising from its start to [QUESTION_RISE_RATIO]
 * times it, length and timing kept (pitch-synchronous overlap-add: each pitch period is laid again at
 * the new period). The syllable is the last run of voiced frames within the last [ANALYSED_SECONDS] of voice.
 * `null` when no voiced syllable ends the sound, when it is shorter than [MIN_PERIODS] periods, or when
 * it already rises: the sound is then played as it is.
 */
fun riseFinalSyllable(samples: ShortArray, sampleRate: Int): ShortArray? {
    val analysis = PitchAnalysis(samples, sampleRate)
    val syllable = analysis.lastVoicedRun() ?: return null
    val marks = analysis.pitchMarks(syllable)
    if (marks.size < MIN_PERIODS) return null
    val periods = IntArray(marks.size) { if (it + 1 < marks.size) marks[it + 1] - marks[it] else marks[it] - marks[it - 1] }
    val end = (marks.last() + periods.last()).coerceAtMost(samples.size)
    val startPitch = sampleRate.toDouble() / periods.first()
    val endPitch = sampleRate.toDouble() / periods.takeLast(END_PERIODS).average()
    if (endPitch >= ALREADY_RISING_RATIO * startPitch) return null
    val raised = overlapAdd(samples, sampleRate, marks, periods, end, startPitch)
    return crossfade(samples, raised, marks.first(), end, sampleRate)
}

/** The raised syllable before normalization: the windowed samples summed, and the sum of their windows. */
private class Overlap(val sum: DoubleArray, val weight: DoubleArray)

private fun overlapAdd(samples: ShortArray, sampleRate: Int, marks: IntArray, periods: IntArray, end: Int, startPitch: Double): Overlap {
    val start = marks.first()
    val overlap = Overlap(DoubleArray(end - start), DoubleArray(end - start))
    var center = start.toDouble()
    var nearest = 0
    while (center < end) {
        val position = center.roundToInt()
        while (nearest + 1 < marks.size && abs(marks[nearest + 1] - position) <= abs(marks[nearest] - position)) nearest++
        val half = periods[nearest]
        for (offset in -half until half) {
            val target = position + offset
            val source = marks[nearest] + offset
            if (target !in start until end || source !in samples.indices) continue
            val window = hann(offset, half)
            overlap.sum[target - start] += samples[source] * window
            overlap.weight[target - start] += window
        }
        val progress = (center - start) / (end - start)
        center += sampleRate / (startPitch * (1 + (QUESTION_RISE_RATIO - 1) * progress.pow(RISE_CURVE_EXPONENT)))
    }
    return overlap
}

/** [samples] with [start] until [end] replaced by the raised syllable, fading back to the original at its end. */
private fun crossfade(samples: ShortArray, raised: Overlap, start: Int, end: Int, sampleRate: Int): ShortArray {
    val result = samples.copyOf()
    val fadeLength = (CROSSFADE_SECONDS * sampleRate).roundToInt().coerceAtMost(end - start)
    for (index in start until end) {
        val local = index - start
        if (raised.weight[local] < MIN_WEIGHT) continue
        val toEnd = end - index
        val share = if (toEnd < fadeLength) toEnd.toDouble() / fadeLength else 1.0
        val value = raised.sum[local] / raised.weight[local] * share + samples[index] * (1 - share)
        result[index] = value.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
    return result
}

private fun hann(offset: Int, half: Int): Double = 0.5 * (1 + cos(PI * offset / half))

/**
 * The pitch of [samples] frame by frame (autocorrelation over [WINDOW_SECONDS], every [HOP_SECONDS]), read
 * from the end and no further back than [ANALYSED_SECONDS] before the last loud frame, whatever the silence after
 * it; only the last voiced run within it is kept. A frame is voiced when loud enough and periodic enough; its
 * period is then the best lag.
 */
private class PitchAnalysis(private val samples: ShortArray, sampleRate: Int) {
    private val hop = (HOP_SECONDS * sampleRate).roundToInt()
    private val window = (WINDOW_SECONDS * sampleRate).roundToInt()
    private val shortestPeriod = sampleRate / MAX_PITCH_HZ
    private val longestPeriod = sampleRate / MIN_PITCH_HZ
    private val silence = SILENCE_ENERGY_SHARE * loudestFrameEnergy()
    private val lastFrame = (samples.size - window) / hop
    private val firstAnalysedFrame = (lastLoudFrame() - (ANALYSED_SECONDS * sampleRate / hop).roundToInt()).coerceAtLeast(0)

    /** The samples covered by the last run of voiced frames, gaps of up to [MAX_GAP_FRAMES] frames included. */
    fun lastVoicedRun(): IntRange? {
        var frame = lastFrame
        while (frame >= firstAnalysedFrame && period(frame) == null) frame--
        if (frame < firstAnalysedFrame) return null
        val lastVoiced = frame
        var firstVoiced = frame
        var gap = 0
        while (--frame >= firstAnalysedFrame && gap <= MAX_GAP_FRAMES) {
            if (period(frame) == null) gap++ else { firstVoiced = frame; gap = 0 }
        }
        return firstVoiced * hop until lastVoiced * hop + window
    }

    /** One mark per pitch period of [run], each on the period's highest sample, until the voice fades out. */
    fun pitchMarks(run: IntRange): IntArray {
        val first = highestIn(run.first, run.first + window)
        val firstPeriod = periodAt(first) ?: return IntArray(0)
        if (samples[first] <= 0) return IntArray(0)
        val marks = mutableListOf(first)
        while (true) {
            val previous = marks.last()
            val period = periodAt(previous) ?: if (marks.size > 1) previous - marks[marks.size - 2] else firstPeriod
            val expected = previous + period
            if (expected >= run.last) break
            val searchRadius = period / PEAK_SEARCH_PERIOD_DIVISOR
            val next = highestIn(expected - searchRadius, expected + searchRadius)
            if (samples[next] < MIN_PEAK_SHARE * samples[previous]) break
            marks += next
        }
        return marks.toIntArray()
    }

    private fun periodAt(sample: Int): Int? = period((sample / hop).coerceAtMost((samples.size - window) / hop))

    private fun highestIn(from: Int, until: Int): Int {
        var best = from.coerceIn(samples.indices)
        for (index in from.coerceAtLeast(0) until until.coerceAtMost(samples.size)) if (samples[index] > samples[best]) best = index
        return best
    }

    /** The period of [frame] in samples, `null` for silence or noise. */
    private fun period(frame: Int): Int? {
        val start = frame * hop
        if (start < 0 || start + window > samples.size) return null
        if (energy(start) < silence) return null
        val mean = (start until start + window).sumOf { samples[it].toDouble() } / window
        var zeroLag = 0.0
        for (index in start until start + window) zeroLag += (samples[index] - mean).pow(2)
        var bestLag = 0
        var bestCorrelation = Double.NEGATIVE_INFINITY
        for (lag in shortestPeriod..longestPeriod) {
            var correlation = 0.0
            for (index in start until start + window - lag) correlation += (samples[index] - mean) * (samples[index + lag] - mean)
            if (correlation > bestCorrelation) {
                bestCorrelation = correlation
                bestLag = lag
            }
        }
        return bestLag.takeIf { zeroLag > 0 && bestCorrelation / zeroLag > PERIODICITY_THRESHOLD }
    }

    private fun energy(start: Int): Double {
        var sum = 0.0
        for (index in start until start + window) sum += samples[index].toDouble().pow(2)
        return sqrt(sum / window)
    }

    private fun lastLoudFrame(): Int {
        var frame = lastFrame
        while (frame > 0 && energy(frame * hop) < silence) frame--
        return frame
    }

    private fun loudestFrameEnergy(): Double {
        var loudest = 0.0
        var start = 0
        while (start + window <= samples.size) {
            loudest = maxOf(loudest, energy(start))
            start += hop
        }
        return loudest
    }
}
