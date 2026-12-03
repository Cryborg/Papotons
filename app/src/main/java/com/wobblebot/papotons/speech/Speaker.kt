package com.wobblebot.papotons.speech

import com.wobblebot.papotons.domain.SpeechRate
import kotlinx.coroutines.flow.StateFlow

/** La voix de l'appli. Appels sur le thread principal uniquement. */
interface Speaker {
    val status: StateFlow<SpeechStatus>

    /** Les voix au choix (locales, de la langue), dans l'ordre de leur numéro ; vide hors [SpeechStatus.Ready]. */
    val voices: StateFlow<List<VoiceOption>>

    /**
     * Says [text] after what is being said (words touched fast are all heard), or cutting everything if
     * [interrupt] (the whole sentence replaces the waiting words). [onSpoken]: called once, at the end of
     * [text] said whole; never if it is cut or cannot be said.
     */
    fun speak(text: String, interrupt: Boolean, onSpoken: (() -> Unit)? = null)

    /**
     * Says [text] as a question, cutting everything (as [speak] with `interrupt`): its end rises even
     * with a voice that ignores « ? ». Words touched meanwhile are said after it, in order. When the rise
     * fails, the sentence is said flat. [onSpoken]: as for [speak], or once the question has played past its
     * length (its sound may still be ending).
     */
    fun ask(text: String, onSpoken: (() -> Unit)? = null)

    /** Whether questions may use the online twin of the chosen voice, which sends them to its publisher. */
    fun useOnlineQuestions(isEnabled: Boolean)

    /** La voix des mots suivants, gardée pour tout moteur recréé ; `null` ou absente : la voix automatique. */
    fun useVoice(name: String?)

    /** La vitesse des mots suivants, gardée pour tout moteur recréé, voix locale ou non. */
    fun useSpeechRate(rate: SpeechRate)

    /** Relit les voix installées (une voix ajoutée ou retirée pendant que l'appli dormait). */
    fun refreshVoices()

    /** Fait entendre [text] avec la voix [voiceName] à la vitesse [rate], en coupant tout ; rien tant que la voix n'est pas prête. */
    fun preview(text: String, voiceName: String?, rate: SpeechRate)

    /** Coupe ce qui se dit et oublie les mots en attente. */
    fun stop()

    /** Relance le moteur s'il n'est pas utilisable (voix installée ou moteur réactivé entre-temps). */
    fun recoverIfNeeded()

    fun shutdown()
}
