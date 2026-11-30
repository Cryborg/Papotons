package com.wobblebot.papotons.ui.board

import com.wobblebot.papotons.speech.Speaker
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.speech.VoiceOption
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSpeaker : Speaker {
    override val status = MutableStateFlow(SpeechStatus.Ready)
    override val voices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val usedVoices = mutableListOf<String?>()
    val previews = mutableListOf<Pair<String, String?>>()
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

    override fun speak(text: String, interrupt: Boolean) {
        spoken += text
        interruptions += interrupt
    }

    override fun useVoice(name: String?) {
        usedVoices += name
    }

    override fun refreshVoices() {
        refreshCount++
    }

    override fun preview(text: String, voiceName: String?) {
        previews += text to voiceName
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
