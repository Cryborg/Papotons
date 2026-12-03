package com.wobblebot.papotons.domain

import androidx.compose.runtime.Immutable

/** Un utilisateur : la personne qui communique, avec ses propres grilles. */
@Immutable
data class Profile(
    val id: Long,
    val name: String,
    /** Quitter vers le bureau passe par le contrôle des adultes, et l'appli demande à s'épingler à l'écran. */
    val isExitLocked: Boolean,
    /** La voix du moteur qui lit ses mots, `null` pour la voix automatique. */
    val voiceName: String?,
    val speechRate: SpeechRate,
    val theme: ThemeChoice,
    /** The sentence said by touching its line leaves it at the end of its reading. */
    val clearsSentenceAfterSpeaking: Boolean,
    /** A word touched in a folder brings the screen back to its root, as the Home button does. */
    val returnsHomeAfterFolderWord: Boolean,
    /** The first verb of a clause takes the person of its subject (« il » « veux » → « il veut »). */
    val agreesVerbsWithSubject: Boolean,
)

/**
 * Un nom de voix, au plus. Une ligne d'utilisateur trop grosse ne se relirait plus (limite de fenêtre
 * de curseur), et l'appli planterait à chaque lancement.
 */
const val MAX_VOICE_NAME_LENGTH = 200

/** La forme gardée d'un nom de voix (enregistré, sauvegardé, proposé) : sinon `null`, la voix automatique. */
fun storableVoiceName(raw: String?): String? = raw?.takeIf { it.isNotBlank() && it.length <= MAX_VOICE_NAME_LENGTH }
