package com.wobblebot.papotons.speech

import android.speech.tts.TextToSpeech
import com.wobblebot.papotons.domain.SpeechRate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val SENTENCE = "je veux de l'eau"
private const val QUESTION = "tu veux de l'eau ?"
private const val PLAYED_MS = 800L

/** The end of a sentence is reported once, only when the sentence was heard to its end. */
class RecoveringSpeakerSpokenTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val factory = FakeFactory()
    private val scheduler = FakeScheduler()
    private val player = FakeQuestionPlayer()
    private var endsHeard = 0
    private val onSpoken: () -> Unit = { endsHeard++ }

    private fun engine(index: Int) = factory.engines[index]

    private fun readySpeaker() = RecoveringSpeaker(factory, scheduler, player).also { engine(0).callbacks.onInit(true) }

    private val listener get() = checkNotNull(player.listener)

    private fun FakeEngine.playLastQuestion() {
        callbacks.onQuestionSynthesized(questions.last().id, folder.newFile())
        listener.onStarted(PLAYED_MS)
    }

    @Test
    fun `a sentence said to its end is reported once`() {
        val speaker = readySpeaker()
        speaker.speak(SENTENCE, interrupt = true, onSpoken)

        assertEquals(0, endsHeard)
        engine(0).finish(SENTENCE)
        engine(0).finish(SENTENCE)

        assertEquals(1, endsHeard)
    }

    @Test
    fun `the end of a word said after the sentence is not the sentence's end`() {
        val speaker = readySpeaker()
        speaker.speak(SENTENCE, interrupt = true, onSpoken)
        speaker.speak("gâteau", interrupt = false)

        engine(0).finish("gâteau")

        assertEquals(0, endsHeard)
    }

    @Test
    fun `a sentence cut by another is never reported, even if the engine ends it late`() {
        val speaker = readySpeaker()
        speaker.speak(SENTENCE, interrupt = true, onSpoken)

        speaker.speak("bonjour", interrupt = true)
        engine(0).finish(SENTENCE)
        engine(0).finish("bonjour")

        assertEquals(0, endsHeard)
    }

    @Test
    fun `a sentence cut by stop is never reported`() {
        val speaker = readySpeaker()
        speaker.speak(SENTENCE, interrupt = true, onSpoken)

        speaker.stop()
        engine(0).finish(SENTENCE)

        assertEquals(0, endsHeard)
    }

    @Test
    fun `a sentence cut by a voice preview is never reported`() {
        val speaker = readySpeaker()
        speaker.speak(SENTENCE, interrupt = true, onSpoken)

        speaker.preview("bonjour", "fr-b", SpeechRate.NORMAL)
        engine(0).finish(SENTENCE)

        assertEquals(0, endsHeard)
    }

    @Test
    fun `a sentence cut by a question is never reported`() {
        val speaker = readySpeaker()
        speaker.speak(SENTENCE, interrupt = true, onSpoken)

        speaker.ask(QUESTION)
        engine(0).finish(SENTENCE)

        assertEquals(0, endsHeard)
    }

    @Test
    fun `a sentence said while the engine starts is reported at its end`() {
        val speaker = RecoveringSpeaker(factory, scheduler, player)
        speaker.speak(SENTENCE, interrupt = true, onSpoken)
        engine(0).callbacks.onInit(true)

        engine(0).finish(SENTENCE)

        assertEquals(1, endsHeard)
    }

    @Test
    fun `a sentence replayed by a new engine is reported at the end of the replay`() {
        val speaker = readySpeaker()
        engine(0).acceptsSpeech = false
        speaker.speak(SENTENCE, interrupt = true, onSpoken)
        engine(1).callbacks.onInit(true)

        engine(1).finish(SENTENCE)

        assertEquals(1, endsHeard)
    }

    @Test
    fun `an end reported by a replaced engine is ignored`() {
        val speaker = readySpeaker()
        speaker.speak("bonjour", interrupt = true)
        // A failure leaves the engine down; the sentence starts a new one, where it is number 1 too.
        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SERVICE, utteranceNumber = null)
        speaker.speak(SENTENCE, interrupt = true, onSpoken)
        engine(1).callbacks.onInit(true)

        engine(0).finish("bonjour")

        assertEquals(0, endsHeard)
        engine(1).finish(SENTENCE)
        assertEquals(1, endsHeard)
    }

    @Test
    fun `a question played to its end is reported once`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION, onSpoken)
        engine(0).playLastQuestion()

        assertEquals(0, endsHeard)
        listener.onFinished()

        assertEquals(1, endsHeard)
    }

    @Test
    fun `a question still playing past its length is reported once`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION, onSpoken)
        engine(0).playLastQuestion()

        scheduler.runAll()
        listener.onFinished()

        assertEquals(1, endsHeard)
    }

    @Test
    fun `a question said flat is reported at the end of the flat sentence`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION, onSpoken)
        engine(0).callbacks.onQuestionSynthesisFailed(engine(0).questions.last().id, TextToSpeech.ERROR_SYNTHESIS, false)

        assertEquals(0, endsHeard)
        engine(0).finish(QUESTION)

        assertEquals(1, endsHeard)
    }

    @Test
    fun `a question cut by a sentence is never reported`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION, onSpoken)
        engine(0).playLastQuestion()

        speaker.speak("bonjour", interrupt = true)
        listener.onFinished()

        assertEquals(0, endsHeard)
    }

    @Test
    fun `a sentence cut by the engine replaced is never reported by the new engine's numbers`() {
        val speaker = readySpeaker()
        engine(0).refusedText = "gâteau"
        speaker.speak(SENTENCE, interrupt = true, onSpoken)
        // Refused: a new engine says it, under the number the sentence had on the old one.
        speaker.speak("gâteau", interrupt = false)
        engine(1).callbacks.onInit(true)

        engine(1).finish("gâteau")

        assertEquals(0, endsHeard)
    }

    @Test
    fun `a sentence cut by a broken chosen voice is never reported`() {
        val speaker = readySpeaker()
        speaker.useVoice("fr-b")
        speaker.speak(SENTENCE, interrupt = true, onSpoken)

        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SYNTHESIS, utteranceNumber = null)
        engine(0).finish(SENTENCE)

        assertEquals(listOf("fr-b", null), engine(0).usedVoices.takeLast(2))
        assertEquals(0, endsHeard)
    }

    @Test
    fun `a sentence said again after a broken chosen voice is reported once, at its own end`() {
        val speaker = readySpeaker()
        speaker.useVoice("fr-b")
        speaker.speak(SENTENCE, interrupt = true, onSpoken)

        engine(0).fail(SENTENCE)
        assertEquals(0, endsHeard)
        engine(0).finish(SENTENCE)

        assertEquals(1, endsHeard)
    }

    @Test
    fun `a sentence cut by the engine going down is never reported`() {
        val speaker = readySpeaker()
        speaker.speak(SENTENCE, interrupt = true, onSpoken)

        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SERVICE, utteranceNumber = null)
        engine(0).finish(SENTENCE)

        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
        assertEquals(0, endsHeard)
    }

    @Test
    fun `a question asked while the engine starts is reported at its end`() {
        val speaker = RecoveringSpeaker(factory, scheduler, player)
        speaker.ask(QUESTION, onSpoken)
        engine(0).callbacks.onInit(true)
        engine(0).playLastQuestion()

        listener.onFinished()

        assertEquals(1, endsHeard)
    }

    @Test
    fun `a question said flat for want of a local voice is reported at its end`() {
        val speaker = RecoveringSpeaker(factory, scheduler, player)
        engine(0).hasLocalVoice = false
        engine(0).callbacks.onInit(true)
        speaker.ask(QUESTION, onSpoken)

        engine(0).finish(QUESTION)

        assertEquals(1, endsHeard)
    }

    @Test
    fun `a question asked again on a new engine after a refusal is reported at its end`() {
        val speaker = readySpeaker()
        engine(0).refusedText = QUESTION
        speaker.ask(QUESTION, onSpoken)
        engine(1).callbacks.onInit(true)
        engine(1).playLastQuestion()

        listener.onFinished()

        assertEquals(1, endsHeard)
    }

    @Test
    fun `a question with no sound in time is said flat and reported at the end of the flat sentence`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION, onSpoken)

        scheduler.runAll()
        engine(0).finish(QUESTION)

        assertEquals(1, endsHeard)
    }
}
