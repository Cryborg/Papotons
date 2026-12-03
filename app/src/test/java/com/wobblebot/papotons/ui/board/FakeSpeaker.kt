package com.wobblebot.papotons.ui.board

import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.speech.Speaker
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.speech.VoiceOption
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSpeaker : Speaker {
    override val status = MutableStateFlow(SpeechStatus.Ready)
    override val voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val usedVoices = mutableListOf<String?>()
    val usedSpeechRates = mutableListOf<SpeechRate>()
    val previews = mutableListOf<Triple<String, String?, SpeechRate>>()
    val spoken = mutableListOf<String>()
    val interruptions = mutableListOf<Boolean>()
    var recoverCount = 0
        private set
    var refreshCount = 0
        private set
    var isShutDown = false
        private set
    var stopCount = 0
        private set
    val asked = mutableListOf<String>()
    val onlineQuestions = mutableListOf<Boolean>()

    /** The ends waited for, of the sentences said or asked, in order; forgotten at each cut, as by the real voice. */
    val spokenCallbacks = mutableListOf<() -> Unit>()

    override fun speak(text: String, interrupt: Boolean, onSpoken: (() -> Unit)?) {
        spoken += text
        interruptions += interrupt
        if (interrupt) spokenCallbacks.clear()
        onSpoken?.let(spokenCallbacks::add)
    }

    override fun ask(text: String, onSpoken: (() -> Unit)?) {
        asked += text
        spokenCallbacks.clear()
        onSpoken?.let(spokenCallbacks::add)
    }

    /** The voice reaches the end of everything waited for. */
    fun finishSpeaking() {
        val callbacks = spokenCallbacks.toList()
        spokenCallbacks.clear()
        callbacks.forEach { it() }
    }

    override fun useOnlineQuestions(isEnabled: Boolean) {
        onlineQuestions += isEnabled
    }

    override fun useVoice(name: String?) {
        usedVoices += name
    }

    override fun useSpeechRate(rate: SpeechRate) {
        usedSpeechRates += rate
    }

    override fun refreshVoices() {
        refreshCount++
    }

    override fun preview(text: String, voiceName: String?, rate: SpeechRate) {
        previews += Triple(text, voiceName, rate)
    }

    override fun stop() {
        stopCount++
        spokenCallbacks.clear()
    }

    override fun recoverIfNeeded() {
        recoverCount++
    }

    override fun shutdown() {
        isShutDown = true
    }
}
