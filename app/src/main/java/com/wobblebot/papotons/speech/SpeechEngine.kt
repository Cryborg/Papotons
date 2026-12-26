package com.wobblebot.papotons.speech

import com.wobblebot.papotons.domain.SpeechRate
import java.io.File

/**
 * Un moteur de synthèse vocale lié à l'appli. Couture de test : la logique de rétablissement
 * ([RecoveringSpeaker]) se teste sur la JVM avec un moteur factice.
 */
interface SpeechEngine {
    /**
     * Queues [text] after what is being said, or cuts everything first if [interrupt]. Returns the
     * utterance's number, which [Callbacks.onUtteranceDone] gives back at its end; `null` when the engine
     * refuses it (service no longer bound).
     */
    fun speak(text: String, interrupt: Boolean): Long?

    /** Coupe ce qui se dit et vide la file. */
    fun stop()

    /** Règle sortie audio, langue et voix automatique après un `onInit` réussi. */
    fun configure(): EngineSetup

    /** Met la voix [name] pour les énoncés suivants, ou la voix automatique si elle n'est pas là (ou `null`). */
    fun useVoice(name: String?)

    /** La vitesse des énoncés suivants (une proportion du débit de la tablette), voix locale ou non. */
    fun useSpeechRate(rate: SpeechRate)

    /** Relit les voix au choix (une voix installée ou retirée depuis) et remet la voix de l'utilisateur. */
    fun refreshVoices(): List<VoiceOption>

    /**
     * Dit [text] avec la voix [voiceName] (automatique si `null` ou absente) à la vitesse [rate], en
     * coupant tout, puis remet la voix de l'utilisateur. Rien si la voix n'a pas pu être mise ; faux
     * quand le moteur refuse l'énoncé. Une erreur pendant l'essai ne compte pas comme une panne.
     */
    fun preview(text: String, voiceName: String?, rate: SpeechRate): Boolean

    /**
     * Cuts everything, then writes [text] to a sound file, in the online twin of the user's voice when
     * [allowOnlineVoice] and it has one, else in the user's voice, at the rate of the words. The end
     * comes through [Callbacks.onQuestionSynthesized] or [Callbacks.onQuestionSynthesisFailed] with
     * [questionId]. False when the engine refuses the request.
     */
    fun synthesizeQuestion(text: String, questionId: Long, allowOnlineVoice: Boolean): Boolean

    fun shutdown()

    /** Rappels du moteur, toujours livrés sur le thread principal. */
    interface Callbacks {
        fun onInit(isSuccess: Boolean)

        /**
         * Un énoncé accepté et non coupé n'a pas pu être prononcé (voix absente, réseau exigé, moteur tombé).
         * [utteranceNumber] is `null` when the engine does not say which one.
         */
        fun onUtteranceError(errorCode: Int, utteranceNumber: Long?)

        /** The utterance numbered [utteranceNumber] by [speak] was said to its end. */
        fun onUtteranceDone(utteranceNumber: Long)

        /** The question is in [file], which the receiver deletes once read. */
        fun onQuestionSynthesized(questionId: Long, file: File)

        /**
         * The question could not be written; [errorCode] `null` when the voice is not at fault (cut before
         * its end, no file to write to). [withOnlineVoice] when the online twin was used. Its file is gone.
         */
        fun onQuestionSynthesisFailed(questionId: Long, errorCode: Int?, withOnlineVoice: Boolean)
    }
}

/** Ce que [SpeechEngine.configure] a mis en place. [voices] : les voix au choix, vide sans voix locale. */
data class EngineSetup(val hasLocalVoice: Boolean, val voices: List<VoiceOption>)

fun interface SpeechEngineFactory {
    /** Peut appeler `onInit(false)`, jamais `onInit(true)`, avant de rendre la main (aucun moteur installé). */
    fun create(callbacks: SpeechEngine.Callbacks): SpeechEngine
}

/** Planifie une action sur le thread principal ; la fonction rendue l'annule. */
fun interface MainThreadScheduler {
    fun schedule(delayMs: Long, action: () -> Unit): () -> Unit
}
