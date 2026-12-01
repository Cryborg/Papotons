package com.wobblebot.papotons.speech

import android.speech.tts.TextToSpeech
import com.wobblebot.papotons.domain.SpeechRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

private const val MAX_ACCEPTABLE_INIT_WAIT_MS = 10_000L

class RecoveringSpeakerTest {
    private class FakeEngine(val callbacks: SpeechEngine.Callbacks) : SpeechEngine {
        var acceptsSpeech = true
        var hasLocalVoice = true
        var configurationFailure: RuntimeException? = null
        var refusedText: String? = null
        var stopCount = 0
        val spoken = mutableListOf<String>()
        val interruptions = mutableListOf<Boolean>()
        var isShutDown = false
        var voices = listOf(VoiceOption("fr-a", Locale.FRANCE, isOffline = true), VoiceOption("fr-b", Locale.FRANCE, isOffline = true))
        val usedVoices = mutableListOf<String?>()
        val previews = mutableListOf<Triple<String, String?, SpeechRate>>()

        /** Les vitesses et les mots, dans l'ordre où le moteur les a reçus. */
        val events = mutableListOf<String>()

        override fun speak(text: String, interrupt: Boolean): Boolean {
            val accepts = acceptsSpeech && text != refusedText
            if (accepts) {
                events += "say $text"
                spoken += text
                interruptions += interrupt
            }
            return accepts
        }

        override fun stop() {
            stopCount++
        }

        override fun configure(): EngineSetup {
            configurationFailure?.let { throw it }
            return EngineSetup(hasLocalVoice, if (hasLocalVoice) voices else emptyList())
        }

        override fun useVoice(name: String?) {
            usedVoices += name
        }

        override fun useSpeechRate(rate: SpeechRate) {
            events += "rate $rate"
        }

        override fun refreshVoices(): List<VoiceOption> = voices

        override fun preview(text: String, voiceName: String?, rate: SpeechRate): Boolean {
            if (acceptsSpeech) previews += Triple(text, voiceName, rate)
            return acceptsSpeech
        }

        override fun shutdown() {
            isShutDown = true
        }
    }

    private class FakeFactory : SpeechEngineFactory {
        val engines = mutableListOf<FakeEngine>()
        var failsSynchronously = false
        var acceptsSpeech = true

        override fun create(callbacks: SpeechEngine.Callbacks): SpeechEngine {
            val engine = FakeEngine(callbacks).also { it.acceptsSpeech = acceptsSpeech }
            engines += engine
            if (failsSynchronously) callbacks.onInit(false)
            return engine
        }
    }

    private class FakeScheduler : MainThreadScheduler {
        val pending = mutableListOf<() -> Unit>()
        val delays = mutableListOf<Long>()

        override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
            delays += delayMs
            pending += action
            return { pending.remove(action) }
        }

        fun runAll() {
            val actions = pending.toList()
            pending.clear()
            actions.forEach { it() }
        }
    }

    private val factory = FakeFactory()
    private val scheduler = FakeScheduler()

    private fun engine(index: Int) = factory.engines[index]

    @Test
    fun `words touched during init are all spoken in order once the engine is ready`() {
        val speaker = RecoveringSpeaker(factory, scheduler)

        speaker.speak("je", interrupt = false)
        speaker.speak("veux", interrupt = false)
        engine(0).callbacks.onInit(true)

        assertEquals(listOf("je", "veux"), engine(0).spoken)
        // Les mots en attente se suivent : aucun ne coupe celui d'avant.
        assertEquals(listOf(false, false), engine(0).interruptions)
        assertEquals(SpeechStatus.Ready, speaker.status.value)
    }

    @Test
    fun `an interruption during init drops only the words waiting before it`() {
        val speaker = RecoveringSpeaker(factory, scheduler)

        speaker.speak("je", interrupt = false)
        speaker.speak("je veux", interrupt = true)
        speaker.speak("pomme", interrupt = false)
        engine(0).callbacks.onInit(true)

        assertEquals(listOf("je veux", "pomme"), engine(0).spoken)
    }

    @Test
    fun `words follow each other while an interruption cuts what is being said`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)

        speaker.speak("je", interrupt = false)
        speaker.speak("veux", interrupt = false)
        speaker.speak("je veux", interrupt = true)

        assertEquals(listOf(false, false, true), engine(0).interruptions)
    }

    @Test
    fun `a refusal while speaking the waiting words replays them all on the new engine`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).acceptsSpeech = false
        speaker.speak("je", interrupt = false)
        speaker.speak("veux", interrupt = false)
        speaker.speak("pomme", interrupt = false)

        engine(0).callbacks.onInit(true)
        engine(1).callbacks.onInit(true)

        assertEquals(listOf("je", "veux", "pomme"), engine(1).spoken)
        assertEquals(listOf(false, false, false), engine(1).interruptions)
    }

    @Test
    fun `a refusal in the middle of the waiting words replays the refused word and the ones after it`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).refusedText = "veux"
        speaker.speak("je", interrupt = false)
        speaker.speak("veux", interrupt = false)
        speaker.speak("pomme", interrupt = false)

        engine(0).callbacks.onInit(true)
        engine(1).callbacks.onInit(true)

        assertEquals(listOf("je"), engine(0).spoken)
        assertEquals(listOf("veux", "pomme"), engine(1).spoken)
    }

    @Test
    fun `a second refusal in the middle of the waiting words gives up and forgets them`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        factory.acceptsSpeech = false
        engine(0).acceptsSpeech = false
        speaker.speak("je", interrupt = false)
        speaker.speak("veux", interrupt = false)
        engine(0).callbacks.onInit(true)

        engine(1).callbacks.onInit(true)

        assertEquals(2, factory.engines.size)
        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
        // Une relance demandée part de zéro : les mots abandonnés ne ressortent pas plus tard.
        factory.acceptsSpeech = true
        speaker.recoverIfNeeded()
        engine(2).callbacks.onInit(true)
        assertTrue(engine(2).spoken.isEmpty())
    }

    @Test
    fun `stop cuts the engine and forgets the words waiting for the init`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.speak("biscuit", interrupt = false)

        speaker.stop()
        engine(0).callbacks.onInit(true)

        assertEquals(1, engine(0).stopCount)
        assertTrue(engine(0).spoken.isEmpty())
    }

    @Test
    fun `an engine without a local voice of the language reports the missing voice`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).hasLocalVoice = false

        engine(0).callbacks.onInit(true)

        assertEquals(SpeechStatus.LanguageMissing, speaker.status.value)
    }

    @Test
    fun `a missing voice still speaks with the voice the engine has`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).hasLocalVoice = false
        engine(0).callbacks.onInit(true)

        speaker.speak("oui", interrupt = false)

        assertEquals(listOf("oui"), engine(0).spoken)
    }

    @Test
    fun `an engine failing before its creation returns is unavailable and leaves no timeout behind`() {
        factory.failsSynchronously = true

        val speaker = RecoveringSpeaker(factory, scheduler)

        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
        assertTrue(scheduler.pending.isEmpty())
    }

    @Test
    fun `an engine that never answers becomes unavailable and forgets the waiting word`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.speak("aide", interrupt = false)

        scheduler.runAll()

        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
        engine(0).callbacks.onInit(true)
        // La réponse tardive rend la voix, mais le mot attendu avant le délai n'est pas dit.
        assertEquals(SpeechStatus.Ready, speaker.status.value)
        assertTrue(engine(0).spoken.isEmpty())
    }

    @Test
    fun `callbacks from a replaced engine are ignored`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        scheduler.runAll()
        speaker.recoverIfNeeded()

        engine(0).callbacks.onInit(true)
        engine(0).callbacks.onUtteranceError(-1)

        assertEquals(SpeechStatus.Initializing, speaker.status.value)
    }

    @Test
    fun `recovering replaces the old engine and cancels its timeout`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).hasLocalVoice = false
        engine(0).callbacks.onInit(true)

        speaker.recoverIfNeeded()

        assertEquals(2, factory.engines.size)
        assertTrue(engine(0).isShutDown)
        assertEquals(1, scheduler.pending.size)
        assertEquals(SpeechStatus.Initializing, speaker.status.value)
    }

    @Test
    fun `recovering does nothing while the voice works or is starting`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.recoverIfNeeded()
        engine(0).callbacks.onInit(true)
        speaker.recoverIfNeeded()

        assertEquals(1, factory.engines.size)
    }

    @Test
    fun `a refused utterance recreates the engine once and replays the word`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false

        speaker.speak("encore", interrupt = false)

        assertTrue(engine(0).isShutDown)
        assertEquals(SpeechStatus.Initializing, speaker.status.value)
        engine(1).callbacks.onInit(true)
        assertEquals(listOf("encore"), engine(1).spoken)
    }

    @Test
    fun `a refusal during the replay does not recreate again`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false
        factory.acceptsSpeech = false

        speaker.speak("encore", interrupt = false)
        engine(1).callbacks.onInit(true)

        assertEquals(2, factory.engines.size)
        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
    }

    @Test
    fun `the recreation budget comes back after an accepted utterance`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false
        speaker.speak("un", interrupt = false)
        engine(1).callbacks.onInit(true)

        engine(1).acceptsSpeech = false
        speaker.speak("deux", interrupt = false)
        engine(2).callbacks.onInit(true)

        assertEquals(listOf("deux"), engine(2).spoken)
    }

    @Test
    fun `the recreation budget comes back when the replay was cleared during the init`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false
        speaker.speak("un", interrupt = false)
        speaker.stop()
        engine(1).callbacks.onInit(true)

        engine(1).acceptsSpeech = false
        speaker.speak("deux", interrupt = false)
        engine(2).callbacks.onInit(true)

        assertEquals(listOf("deux"), engine(2).spoken)
    }

    @Test
    fun `an utterance error raises the alert without speaking the word later`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)
        speaker.speak("pomme", interrupt = false)

        engine(0).callbacks.onUtteranceError(-4)

        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
        speaker.recoverIfNeeded()
        engine(1).callbacks.onInit(true)
        assertTrue(engine(1).spoken.isEmpty())
    }

    @Test
    fun `a word touched while unavailable restarts the voice and is spoken once it answers`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        scheduler.runAll()

        speaker.speak("eau", interrupt = false)

        assertEquals(SpeechStatus.Initializing, speaker.status.value)
        engine(1).callbacks.onInit(true)
        assertEquals(listOf("eau"), engine(1).spoken)
    }

    @Test
    fun `an engine is given a few seconds to answer, never longer`() {
        RecoveringSpeaker(factory, scheduler)

        // Au-delà, un mot touché pendant l'init partirait bien trop tard pour avoir encore un sens.
        assertTrue(scheduler.delays.single() in 1..MAX_ACCEPTABLE_INIT_WAIT_MS)
    }

    @Test
    fun `a network error without a local voice keeps the missing voice diagnosis`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).hasLocalVoice = false
        engine(0).callbacks.onInit(true)
        speaker.speak("pomme", interrupt = false)

        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_NETWORK)

        assertEquals(SpeechStatus.LanguageMissing, speaker.status.value)
    }

    @Test
    fun `an engine failure without a local voice is still reported and restarted by the next word`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).hasLocalVoice = false
        engine(0).callbacks.onInit(true)
        speaker.speak("pomme", interrupt = false)

        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SERVICE)
        speaker.speak("pain", interrupt = false)

        assertEquals(2, factory.engines.size)
        engine(1).callbacks.onInit(true)
        assertEquals(listOf("pain"), engine(1).spoken)
    }

    @Test
    fun `a word waiting during a failed init is never spoken later`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.speak("aide", interrupt = false)

        engine(0).callbacks.onInit(false)
        speaker.recoverIfNeeded()
        engine(1).callbacks.onInit(true)

        assertTrue(engine(1).spoken.isEmpty())
    }

    @Test
    fun `a refused word whose recreation fails at once is never spoken later`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false
        factory.failsSynchronously = true

        speaker.speak("encore", interrupt = false)
        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
        factory.failsSynchronously = false
        speaker.recoverIfNeeded()
        factory.engines.last().callbacks.onInit(true)

        assertTrue(factory.engines.last().spoken.isEmpty())
    }

    @Test
    fun `try again restores the recreation budget`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false
        factory.acceptsSpeech = false
        speaker.speak("un", interrupt = false)
        engine(1).callbacks.onInit(true)
        assertEquals(SpeechStatus.Unavailable, speaker.status.value)

        speaker.recoverIfNeeded()
        engine(2).callbacks.onInit(true)
        factory.acceptsSpeech = true
        speaker.speak("deux", interrupt = false)

        assertEquals(4, factory.engines.size)
        engine(3).callbacks.onInit(true)
        assertEquals(listOf("deux"), engine(3).spoken)
    }

    @Test
    fun `an engine failing during configuration is unavailable instead of crashing`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).configurationFailure = IllegalStateException("third-party engine")

        engine(0).callbacks.onInit(true)

        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
    }

    @Test
    fun `after shutdown the engine is released and late callbacks change nothing`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.speak("pain", interrupt = false)

        speaker.shutdown()
        engine(0).callbacks.onInit(true)

        assertTrue(engine(0).isShutDown)
        assertTrue(scheduler.pending.isEmpty())
        assertEquals(SpeechStatus.Initializing, speaker.status.value)
        assertTrue(engine(0).spoken.isEmpty())
    }

    @Test
    fun `after shutdown nothing creates an engine any more`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false

        speaker.shutdown()
        speaker.speak("x", interrupt = false)
        speaker.recoverIfNeeded()

        assertEquals(1, factory.engines.size)
    }

    @Test
    fun `the voice wanted before the init is set up by the engine, and by every engine recreated`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useVoice("fr-b")
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false

        speaker.speak("je", interrupt = false)
        engine(1).callbacks.onInit(true)

        assertEquals(listOf<String?>("fr-b"), engine(0).usedVoices)
        assertEquals(listOf<String?>("fr-b"), engine(1).usedVoices)
        assertEquals(listOf("je"), engine(1).spoken)
    }

    @Test
    fun `a voice changed while the engine is ready goes to it at once, never while it starts`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useVoice("fr-b")
        speaker.useVoice("fr-a")
        assertEquals(emptyList<String?>(), engine(0).usedVoices)
        engine(0).callbacks.onInit(true)

        speaker.useVoice(null)

        assertEquals(listOf("fr-a", null), engine(0).usedVoices)
    }

    @Test
    fun `without a voice of the language, no voice is set`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useVoice("fr-a")
        engine(0).hasLocalVoice = false
        engine(0).callbacks.onInit(true)

        speaker.useVoice("fr-b")

        assertEquals(emptyList<String?>(), engine(0).usedVoices)
    }

    /** Une voix choisie qui casse ne fait pas taire l'appli : la voix automatique la remplace. */
    @Test
    fun `an utterance failing with a chosen voice falls back to the automatic voice instead of going silent`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useVoice("fr-b")
        engine(0).callbacks.onInit(true)

        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SYNTHESIS)

        assertEquals(SpeechStatus.Ready, speaker.status.value)
        assertEquals(listOf("fr-b", null), engine(0).usedVoices)
        assertEquals(1, engine(0).stopCount)
        assertEquals(listOf("fr-a", "fr-b"), speaker.voices.value.map { it.name })
        speaker.speak("je", interrupt = false)
        assertEquals(listOf("je"), engine(0).spoken)
    }

    /** Le repli ne vaut qu'une fois : avec la voix automatique, l'échec est une panne du moteur. */
    @Test
    fun `a second failure after the fallback makes speech unavailable`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useVoice("fr-b")
        engine(0).callbacks.onInit(true)
        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SYNTHESIS)

        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SYNTHESIS)

        assertEquals(SpeechStatus.Unavailable, speaker.status.value)
    }

    @Test
    fun `a failed voice stays aside for this engine only, another voice is still used`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useVoice("fr-b")
        engine(0).callbacks.onInit(true)
        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SYNTHESIS)

        speaker.useVoice("fr-a")
        speaker.useVoice("fr-b")
        engine(0).acceptsSpeech = false
        speaker.speak("je", interrupt = false)
        engine(1).callbacks.onInit(true)

        assertEquals(listOf("fr-b", null, "fr-a", null), engine(0).usedVoices)
        assertEquals(listOf<String?>("fr-b"), engine(1).usedVoices)
    }

    @Test
    fun `reading the voices again gives a failed voice another try`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useVoice("fr-b")
        engine(0).callbacks.onInit(true)
        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SYNTHESIS)

        speaker.refreshVoices()

        assertEquals(listOf("fr-b", null, "fr-b"), engine(0).usedVoices)
    }

    @Test
    fun `voices installed meanwhile are listed once read again, never while the engine starts`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.refreshVoices()
        assertEquals(emptyList<VoiceOption>(), speaker.voices.value)
        engine(0).callbacks.onInit(true)
        engine(0).voices = listOf(VoiceOption("fr-c", Locale.CANADA_FRENCH, isOffline = true))

        speaker.refreshVoices()

        assertEquals(listOf("fr-c"), speaker.voices.value.map { it.name })
    }

    @Test
    fun `the voices to choose from are those of the ready engine, and none once it fails`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        assertEquals(emptyList<VoiceOption>(), speaker.voices.value)

        engine(0).callbacks.onInit(true)
        assertEquals(listOf("fr-a", "fr-b"), speaker.voices.value.map { it.name })

        engine(0).callbacks.onUtteranceError(TextToSpeech.ERROR_SERVICE)
        assertEquals(emptyList<VoiceOption>(), speaker.voices.value)
    }

    @Test
    fun `a missing voice of the language leaves nothing to choose`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).hasLocalVoice = false
        engine(0).callbacks.onInit(true)

        assertEquals(emptyList<VoiceOption>(), speaker.voices.value)
    }

    @Test
    fun `a voice is heard only once the engine is ready`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.preview("bonjour", "fr-b", SpeechRate.FAST)
        engine(0).callbacks.onInit(true)

        speaker.preview("bonjour", "fr-b", SpeechRate.FAST)

        assertEquals(listOf(Triple("bonjour", "fr-b", SpeechRate.FAST)), engine(0).previews)
        assertEquals(emptyList<String>(), engine(0).spoken)
    }

    @Test
    fun `a refused voice preview recreates the engine without saying it later`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false

        speaker.preview("bonjour", "fr-b", SpeechRate.NORMAL)
        engine(1).callbacks.onInit(true)

        assertTrue(engine(0).isShutDown)
        assertEquals(SpeechStatus.Ready, speaker.status.value)
        assertEquals(emptyList<String>(), engine(1).spoken)
        assertEquals(emptyList<Triple<String, String?, SpeechRate>>(), engine(1).previews)
    }

    @Test
    fun `the speed wanted before the init reaches the engine before the waiting words, and every engine recreated`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useSpeechRate(SpeechRate.SLOW)
        speaker.speak("je", interrupt = false)
        engine(0).callbacks.onInit(true)
        engine(0).acceptsSpeech = false

        speaker.speak("veux", interrupt = false)
        engine(1).callbacks.onInit(true)

        assertEquals(listOf("rate SLOW", "say je"), engine(0).events)
        assertEquals(listOf("rate SLOW", "say veux"), engine(1).events)
    }

    @Test
    fun `without a voice of the language, the speed still applies`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useSpeechRate(SpeechRate.FAST)
        engine(0).hasLocalVoice = false
        engine(0).callbacks.onInit(true)

        speaker.useSpeechRate(SpeechRate.VERY_SLOW)
        speaker.speak("je", interrupt = false)

        assertEquals(SpeechStatus.LanguageMissing, speaker.status.value)
        assertEquals(listOf("rate FAST", "rate VERY_SLOW", "say je"), engine(0).events)
    }

    @Test
    fun `a speed changed while the engine starts waits for its init`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        speaker.useSpeechRate(SpeechRate.FAST)
        speaker.useSpeechRate(SpeechRate.SLOW)
        assertEquals(emptyList<String>(), engine(0).events)

        engine(0).callbacks.onInit(true)

        assertEquals(listOf("rate SLOW"), engine(0).events)
    }

    @Test
    fun `a speed changed once the engine is ready reaches it at once`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(true)

        speaker.useSpeechRate(SpeechRate.SLOW)
        speaker.useSpeechRate(SpeechRate.FAST)

        assertEquals(listOf("rate NORMAL", "rate SLOW", "rate FAST"), engine(0).events)
    }

    @Test
    fun `a failed engine gets no speed`() {
        val speaker = RecoveringSpeaker(factory, scheduler)
        engine(0).callbacks.onInit(false)

        speaker.useSpeechRate(SpeechRate.SLOW)

        assertEquals(emptyList<String>(), engine(0).events)
    }
}
