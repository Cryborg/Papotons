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

    override fun speak(text: String, interrupt: Boolean) {
        spoken += text
        interruptions += interrupt
    }

    override fun ask(text: String) {
        asked += text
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
    }

    override fun recoverIfNeeded() {
        recoverCount++
    }

    override fun shutdown() {
        isShutDown = true
    }
}
