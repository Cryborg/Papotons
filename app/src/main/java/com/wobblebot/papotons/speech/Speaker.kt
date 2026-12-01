package com.wobblebot.papotons.speech

import com.wobblebot.papotons.domain.SpeechRate
import kotlinx.coroutines.flow.StateFlow

/** La voix de l'appli. Appels sur le thread principal uniquement. */
interface Speaker {
    val status: StateFlow<SpeechStatus>

    /** Les voix au choix (locales, de la langue), dans l'ordre de leur numéro ; vide hors [SpeechStatus.Ready]. */
    val voices: StateFlow<List<VoiceOption>>

    /**
     * Prononce [text] après ce qui se dit déjà (des mots touchés vite s'entendent tous), ou en
     * coupant tout si [interrupt] (la phrase entière remplace les mots en attente).
     */
    fun speak(text: String, interrupt: Boolean)

    /**
     * Says [text] as a question, cutting everything (as [speak] with `interrupt`): its end rises even
     * with a voice that ignores « ? ». Words touched meanwhile are said after it, in order. When the rise
     * fails, the sentence is said flat.
     */
    fun ask(text: String)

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
