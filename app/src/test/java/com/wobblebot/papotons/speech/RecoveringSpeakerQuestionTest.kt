package com.wobblebot.papotons.speech

import android.speech.tts.TextToSpeech
import com.wobblebot.papotons.domain.SpeechRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

private const val QUESTION = "tu veux de l'eau ?"
private const val PLAYED_MS = 800L

class RecoveringSpeakerQuestionTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val factory = FakeFactory()
    private val scheduler = FakeScheduler()
    private val player = FakeQuestionPlayer()

    private fun engine(index: Int) = factory.engines[index]

    private fun readySpeaker() = RecoveringSpeaker(factory, scheduler, player).also { engine(0).callbacks.onInit(true) }

    private fun FakeEngine.lastQuestionId() = questions.last().id

    private fun FakeEngine.synthesizeLast(): File = folder.newFile().also { callbacks.onQuestionSynthesized(lastQuestionId(), it) }

    private fun FakeEngine.failLast(errorCode: Int? = TextToSpeech.ERROR_SYNTHESIS, withOnlineVoice: Boolean = false) =
        callbacks.onQuestionSynthesisFailed(lastQuestionId(), errorCode, withOnlineVoice)

    private val listener get() = checkNotNull(player.listener)

    @Test
    fun `a question is written to a file and played, not spoken`() {
        val speaker = readySpeaker()

        speaker.ask(QUESTION)
        val file = engine(0).synthesizeLast()
        listener.onStarted(PLAYED_MS)
        listener.onFinished()

        assertEquals(QUESTION, engine(0).questions.single().text)
        assertEquals(listOf(file), player.played)
        assertTrue(engine(0).spoken.isEmpty())
    }

    @Test
    fun `words touched during a question are said after it, in order`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)
        engine(0).synthesizeLast()
        speaker.speak("non", interrupt = false)
        listener.onStarted(PLAYED_MS)

        assertTrue(engine(0).spoken.isEmpty())

        listener.onFinished()

        assertEquals(listOf("oui", "non"), engine(0).spoken)
        assertEquals(listOf(false, false), engine(0).interruptions)
    }

    @Test
    fun `stop during the synthesis plays nothing and forgets the waiting words`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)

        speaker.stop()
        val late = engine(0).synthesizeLast()

        assertTrue(player.played.isEmpty())
        assertFalse(late.exists())
        assertTrue(engine(0).spoken.isEmpty())
    }

    @Test
    fun `a second question replaces the first`() {
        val speaker = readySpeaker()
        speaker.ask("tu as faim ?")
        val firstId = engine(0).lastQuestionId()
        speaker.ask(QUESTION)

        val stale = folder.newFile()
        engine(0).callbacks.onQuestionSynthesized(firstId, stale)
        val wanted = engine(0).synthesizeLast()

        assertFalse(stale.exists())
        assertEquals(listOf(wanted), player.played)
    }

    @Test
    fun `an interrupting sentence during a question replaces it`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)

        speaker.speak("bonjour", interrupt = true)
        engine(0).synthesizeLast()

        assertTrue(player.played.isEmpty())
        assertEquals(listOf("bonjour"), engine(0).spoken)
    }

    @Test
    fun `a voice preview during a question replaces it`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)

        speaker.preview("bonjour", "fr-b", SpeechRate.NORMAL)
        engine(0).synthesizeLast()

        assertTrue(player.played.isEmpty())
    }

    @Test
    fun `a synthesis error says the question flat, then the waiting words`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)

        engine(0).failLast()

        assertEquals(listOf(QUESTION, "oui"), engine(0).spoken)
        assertEquals(listOf(true, false), engine(0).interruptions)
        assertEquals(SpeechStatus.Ready, speaker.status.value)
    }

    @Test
    fun `a synthesis error with a chosen voice falls back to the automatic voice`() {
        val speaker = readySpeaker()
        speaker.useVoice("fr-b")
        speaker.ask(QUESTION)

        engine(0).failLast()

        assertEquals(listOf("fr-b", null), engine(0).usedVoices.takeLast(2))
        assertEquals(listOf(QUESTION), engine(0).spoken)
    }

    @Test
    fun `an error of the online twin keeps the chosen voice`() {
        val speaker = readySpeaker()
        speaker.useVoice("fr-b")
        speaker.ask(QUESTION)

        engine(0).failLast(TextToSpeech.ERROR_NETWORK, withOnlineVoice = true)

        assertEquals("fr-b", engine(0).usedVoices.last())
        assertEquals(listOf(QUESTION), engine(0).spoken)
    }

    @Test
    fun `a question cut before its end is said flat`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)

        engine(0).failLast(errorCode = null)

        assertEquals(listOf(QUESTION), engine(0).spoken)
    }

    @Test
    fun `no sound in time says the question flat and throws the late file away`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)

        scheduler.runAll()
        val late = engine(0).synthesizeLast()

        assertEquals(QUESTION_PREPARATION_TIMEOUT_MS, scheduler.delays.last())
        assertEquals(listOf(QUESTION, "oui"), engine(0).spoken)
        assertFalse(late.exists())
        assertTrue(player.played.isEmpty())
    }

    @Test
    fun `a question still playing past its length lets the waiting words go without cutting it`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)
        engine(0).synthesizeLast()
        listener.onStarted(PLAYED_MS)
        val stopsBefore = player.stopCount

        scheduler.runAll()
        listener.onFinished()

        assertEquals(PLAYED_MS + QUESTION_PLAYBACK_MARGIN_MS, scheduler.delays.last())
        assertEquals(listOf("oui"), engine(0).spoken)
        assertEquals(listOf(false), engine(0).interruptions)
        assertEquals(stopsBefore, player.stopCount)
    }

    @Test
    fun `a sound that cannot be played says the question flat`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        engine(0).synthesizeLast()

        listener.onFailed()

        assertEquals(listOf(QUESTION), engine(0).spoken)
    }

    @Test
    fun `a refused synthesis asks the question again on a new engine`() {
        val speaker = readySpeaker()
        engine(0).refusedText = QUESTION

        speaker.ask(QUESTION)
        engine(1).callbacks.onInit(true)

        assertEquals(QUESTION, engine(1).questions.single().text)
        assertTrue(engine(1).spoken.isEmpty())
    }

    @Test
    fun `a refused flat question is said flat before the waiting words, and twice gives up`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)
        engine(0).acceptsSpeech = false

        engine(0).failLast()
        engine(1).callbacks.onInit(true)

        assertTrue(engine(1).questions.isEmpty())
        assertEquals(listOf(QUESTION, "oui"), engine(1).spoken)

        speaker.ask(QUESTION)
        engine(1).acceptsSpeech = false
        factory.acceptsSpeech = false
        engine(1).failLast()
        engine(2).callbacks.onInit(true)

        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
    }

    @Test
    fun `an accepted synthesis does not renew the refusal budget`() {
        val speaker = readySpeaker()
        engine(0).refusedText = QUESTION
        speaker.ask(QUESTION)
        engine(1).callbacks.onInit(true)
        engine(1).acceptsSpeech = false

        engine(1).failLast()

        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
        assertEquals(2, factory.engines.size)
    }

    @Test
    fun `a question heard renews the refusal budget`() {
        val speaker = readySpeaker()
        engine(0).refusedText = QUESTION
        speaker.ask(QUESTION)
        engine(1).callbacks.onInit(true)
        engine(1).synthesizeLast()
        listener.onStarted(PLAYED_MS)
        listener.onFinished()
        engine(1).acceptsSpeech = false

        speaker.speak("oui", interrupt = false)

        assertEquals(3, factory.engines.size)
        assertEquals(SpeechStatus.Initializing, speaker.status.value)
    }

    @Test
    fun `a question asked during the init replaces the waiting words and is asked once ready`() {
        val speaker = RecoveringSpeaker(factory, scheduler, player)
        speaker.speak("je", interrupt = false)

        speaker.ask(QUESTION)
        engine(0).callbacks.onInit(true)

        assertEquals(QUESTION, engine(0).questions.single().text)
        assertTrue(engine(0).spoken.isEmpty())
    }

    @Test
    fun `a question asked while unavailable restarts the engine and is asked`() {
        val speaker = RecoveringSpeaker(factory, scheduler, player)
        engine(0).callbacks.onInit(false)

        speaker.ask(QUESTION)
        engine(1).callbacks.onInit(true)

        assertEquals(QUESTION, engine(1).questions.single().text)
    }

    @Test
    fun `without a local voice a question is said flat`() {
        val speaker = RecoveringSpeaker(factory, scheduler, player)
        engine(0).hasLocalVoice = false
        engine(0).callbacks.onInit(true)

        speaker.ask(QUESTION)

        assertTrue(engine(0).questions.isEmpty())
        assertEquals(listOf(QUESTION), engine(0).spoken)
        assertEquals(listOf(true), engine(0).interruptions)
    }

    @Test
    fun `the online setting reaches every question, before and after the init`() {
        val speaker = RecoveringSpeaker(factory, scheduler, player)
        speaker.useOnlineQuestions(true)
        engine(0).callbacks.onInit(true)

        speaker.ask(QUESTION)
        speaker.useOnlineQuestions(false)
        speaker.ask(QUESTION)

        assertEquals(listOf(true, false), engine(0).questions.map { it.allowOnlineVoice })
    }

    @Test
    fun `an engine failure during a question drops it and its waiting words`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)

        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SERVICE, utteranceNumber = null)
        engine(0).synthesizeLast()

        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
        assertTrue(player.played.isEmpty())
        factory.acceptsSpeech = true
        speaker.recoverIfNeeded()
        engine(1).callbacks.onInit(true)
        assertTrue(engine(1).spoken.isEmpty())
    }

    private fun RecoveringSpeaker.playing(): RecoveringSpeaker = also {
        ask(QUESTION)
        engine(0).synthesizeLast()
        listener.onStarted(PLAYED_MS)
        player.stopCount = 0
    }

    @Test
    fun `an interrupting sentence cuts the question being played`() {
        val speaker = readySpeaker().playing()

        speaker.speak("bonjour", interrupt = true)

        assertEquals(1, player.stopCount)
    }

    @Test
    fun `stop cuts the question being played`() {
        val speaker = readySpeaker().playing()

        speaker.stop()

        assertEquals(1, player.stopCount)
    }

    @Test
    fun `a voice preview cuts the question being played`() {
        val speaker = readySpeaker().playing()

        speaker.preview("bonjour", "fr-b", SpeechRate.NORMAL)

        assertEquals(1, player.stopCount)
    }

    @Test
    fun `shutdown cuts the question being played`() {
        val speaker = readySpeaker().playing()

        speaker.shutdown()

        assertEquals(1, player.stopCount)
    }

    @Test
    fun `no sound in time while the player reads the file cuts it, and its late sound is ignored`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)
        engine(0).synthesizeLast()
        val stopsBefore = player.stopCount

        scheduler.runAll()
        listener.onStarted(PLAYED_MS)
        listener.onFinished()

        assertEquals(stopsBefore + 1, player.stopCount)
        assertEquals(listOf(QUESTION, "oui"), engine(0).spoken)
        assertTrue(scheduler.pending.isEmpty())
    }

    @Test
    fun `the listener of a replaced question is ignored`() {
        val speaker = readySpeaker()
        speaker.ask("tu as faim ?")
        engine(0).synthesizeLast()
        val stale = listener
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)

        stale.onStarted(PLAYED_MS)
        stale.onFailed()
        stale.onFinished()

        assertTrue(engine(0).spoken.isEmpty())
        assertEquals(QUESTION_PREPARATION_TIMEOUT_MS, scheduler.delays.last())
        scheduler.runAll()
        assertEquals(listOf(QUESTION, "oui"), engine(0).spoken)
    }

    @Test
    fun `a question asked during the init holds the words touched after it`() {
        val speaker = RecoveringSpeaker(factory, scheduler, player)
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)

        engine(0).callbacks.onInit(true)

        assertEquals(QUESTION, engine(0).questions.single().text)
        assertTrue(engine(0).spoken.isEmpty())
        engine(0).synthesizeLast()
        listener.onStarted(PLAYED_MS)
        listener.onFinished()
        assertEquals(listOf("oui"), engine(0).spoken)
    }

    @Test
    fun `a question waiting for an engine without a local voice is said flat, then the words`() {
        val speaker = RecoveringSpeaker(factory, scheduler, player)
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)
        engine(0).hasLocalVoice = false

        engine(0).callbacks.onInit(true)

        assertTrue(engine(0).questions.isEmpty())
        assertEquals(listOf(QUESTION, "oui"), engine(0).spoken)
    }

    @Test
    fun `the same engine ready again during a question still holds the words behind it`() {
        val speaker = readySpeaker()
        speaker.ask(QUESTION)
        speaker.speak("oui", interrupt = false)

        engine(0).callbacks.onInit(true)

        assertTrue(engine(0).spoken.isEmpty())
        engine(0).synthesizeLast()
        listener.onStarted(PLAYED_MS)
        listener.onFinished()
        assertEquals(listOf("oui"), engine(0).spoken)
    }

    @Test
    fun `a new question forgets the words waiting behind the previous one`() {
        val speaker = readySpeaker()
        speaker.ask("tu as faim ?")
        speaker.speak("oui", interrupt = false)

        speaker.ask(QUESTION)
        engine(0).synthesizeLast()
        listener.onStarted(PLAYED_MS)
        listener.onFinished()

        assertTrue(engine(0).spoken.isEmpty())
    }

    @Test
    fun `a question cut before its end keeps the chosen voice`() {
        val speaker = readySpeaker()
        speaker.useVoice("fr-b")
        speaker.ask(QUESTION)

        engine(0).failLast(errorCode = null)

        assertEquals("fr-b", engine(0).usedVoices.last())
        assertEquals(listOf(QUESTION), engine(0).spoken)
    }

    @Test
    fun `a file or request error keeps the chosen voice`() {
        val speaker = readySpeaker()
        speaker.useVoice("fr-b")

        speaker.ask(QUESTION)
        engine(0).failLast(TextToSpeech.ERROR_OUTPUT)
        speaker.ask(QUESTION)
        engine(0).failLast(TextToSpeech.ERROR_INVALID_REQUEST)

        assertEquals("fr-b", engine(0).usedVoices.last())
        assertEquals(listOf(QUESTION, QUESTION), engine(0).spoken)
    }

    @Test
    fun `the online setting reaches the recreated engine`() {
        val speaker = readySpeaker()
        speaker.useOnlineQuestions(true)
        engine(0).refusedText = QUESTION

        speaker.ask(QUESTION)
        engine(1).callbacks.onInit(true)

        assertTrue(engine(1).questions.single().allowOnlineVoice)
    }

    @Test
    fun `shutdown releases the player`() {
        val speaker = readySpeaker()

        speaker.shutdown()

        assertTrue(player.isReleased)
    }
}
