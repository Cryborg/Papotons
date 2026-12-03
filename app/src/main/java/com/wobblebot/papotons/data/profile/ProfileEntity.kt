package com.wobblebot.papotons.data.profile

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.wobblebot.papotons.domain.LIGHT_THEME_STORED_VALUE
import com.wobblebot.papotons.domain.NORMAL_SPEECH_RATE_PERCENT

/** `profile_id` d'une grille construite sans utilisateur : la clé étrangère la refuse à l'écriture. */
const val NO_PROFILE = 0L

/** L'utilisateur que crée la migration 3 → 4 et la graine d'une base vide. */
const val FIRST_PROFILE_ID = 1L

/**
 * Utilisateurs au plus : l'appli n'en crée pas davantage, et la sauvegarde refuse au-delà (ce que
 * l'export écrit, la restauration doit l'accepter).
 */
const val MAX_PROFILES = 100

/** Un nom d'utilisateur, au plus (saisie et restauration). */
const val MAX_PROFILE_NAME_LENGTH = 40

/** Espaces de début et de fin retirés, suites d'espaces réduites à une : la forme gardée d'un nom. */
fun normalizedProfileName(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

/** Ce que la sauvegarde accepte : un nom écrit ailleurs ne doit jamais rendre l'export impossible. */
fun isValidProfileName(name: String): Boolean = name.isNotBlank() && name.length <= MAX_PROFILE_NAME_LENGTH

/**
 * Un utilisateur : la personne qui communique, avec ses propres grilles (`boards.profile_id`).
 * [startBoardId] : l'écran de départ choisi avant les écrans ; plus lu ni écrit depuis (le
 * premier écran s'ouvre), seulement lu une fois par la migration 4 → 5 et par une sauvegarde au
 * format 2. La colonne reste : la retirer recréerait la table. [isExitLocked] :
 * l'entrée Bureau du menu Plus (quitter vers le bureau de la tablette) demande le contrôle des adultes ; vrai par
 * défaut, un enfant ne quitte pas l'appli par erreur. [voiceName] : la voix du moteur qui lit ses mots,
 * `null` pour la voix automatique ; une voix qui n'est plus installée retombe sur l'automatique.
 * [speechRatePercent] : sa vitesse de parole, en pourcentage du débit de la tablette (relue par
 * `SpeechRate.fromPercent`, qui ramène une valeur inconnue à la normale). [theme] : son thème, en
 * valeur stockée de `ThemeChoice` (relue par `ThemeChoice.fromStored` : inconnue, claire).
 * [clearsSentenceAfterSpeaking], [returnsHomeAfterFolderWord] and [agreesVerbsWithSubject]: the options of `Profile`, off by default.
 */
@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "start_board_id") val startBoardId: Long?,
    @ColumnInfo(name = "is_exit_locked", defaultValue = "1") val isExitLocked: Boolean = true,
    @ColumnInfo(name = "voice_name") val voiceName: String? = null,
    @ColumnInfo(name = "speech_rate_percent", defaultValue = "$NORMAL_SPEECH_RATE_PERCENT") val speechRatePercent: Int = NORMAL_SPEECH_RATE_PERCENT,
    @ColumnInfo(name = "theme", defaultValue = LIGHT_THEME_STORED_VALUE) val theme: String = LIGHT_THEME_STORED_VALUE,
    @ColumnInfo(name = "clears_sentence_after_speaking", defaultValue = "0") val clearsSentenceAfterSpeaking: Boolean = false,
    @ColumnInfo(name = "returns_home_after_folder_word", defaultValue = "0") val returnsHomeAfterFolderWord: Boolean = false,
    @ColumnInfo(name = "agrees_verbs_with_subject", defaultValue = "0") val agreesVerbsWithSubject: Boolean = false,
)
