package com.wobblebot.papotons.speech

import android.speech.tts.TextToSpeech
import com.wobblebot.papotons.domain.SpeechRate
import java.io.File
import java.util.Locale

internal data class AskedQuestion(val text: String, val id: Long, val allowOnlineVoice: Boolean)

internal class FakeEngine(val callbacks: SpeechEngine.Callbacks) : SpeechEngine {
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
    val questions = mutableListOf<AskedQuestion>()

    /** Les vitesses et les mots, dans l'ordre où le moteur les a reçus. */
    val events = mutableListOf<String>()

    /** The numbers given to the utterances accepted, in order, as [speak] returned them. */
    val utteranceNumbers = mutableListOf<Long>()

    override fun speak(text: String, interrupt: Boolean): Long? {
        val accepts = acceptsSpeech && text != refusedText
        if (!accepts) return null
        events += "say $text"
        spoken += text
        interruptions += interrupt
        return (utteranceNumbers.size + 1L).also { utteranceNumbers += it }
    }

    /** The engine reports the end of the utterance that said [text] (its last one with that text). */
    fun finish(text: String) {
        callbacks.onUtteranceDone(utteranceNumbers[spoken.lastIndexOf(text)])
    }

    /** The engine reports that the utterance that said [text] (its last one with that text) failed. */
    fun fail(text: String) {
        callbacks.onUtteranceError(TextToSpeech.ERROR_SYNTHESIS, utteranceNumbers[spoken.lastIndexOf(text)])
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

    override fun synthesizeQuestion(text: String, questionId: Long, allowOnlineVoice: Boolean): Boolean {
        val accepts = acceptsSpeech && text != refusedText
        if (accepts) questions += AskedQuestion(text, questionId, allowOnlineVoice)
        return accepts
    }

    override fun shutdown() {
        isShutDown = true
    }
}

internal class FakeFactory : SpeechEngineFactory {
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

internal class FakeScheduler : MainThreadScheduler {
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

internal class FakeQuestionPlayer : QuestionPlayer {
    val played = mutableListOf<File>()
    var listener: QuestionPlayer.Listener? = null
    var stopCount = 0
    var isReleased = false

    override fun play(file: File, listener: QuestionPlayer.Listener) {
        played += file
        this.listener = listener
    }

    override fun stop() {
        stopCount++
    }

    override fun release() {
        isReleased = true
    }
}
