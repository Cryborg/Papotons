package com.wobblebot.papotons.ui.board

import androidx.compose.runtime.Immutable
import com.wobblebot.papotons.caregiver.Caregiver
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.Screen
import com.wobblebot.papotons.grammar.SentenceToken
import com.wobblebot.papotons.grammar.VerbFormsPage
import com.wobblebot.papotons.keyboard.KeyboardInput
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.ui.settings.SettingsPage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** La grille affichée, ses cases déjà rangées par position (`null` = emplacement libre). */
@Immutable
data class DisplayedBoard(
    val id: Long,
    val name: String,
    val grid: ImmutableList<ImmutableList<Cell?>>,
    val canGoBack: Boolean,
    /** L'id d'origine (`CoreVocabulary`) du bas de la pile, dont on lit la taille ; `null` pour une grille de l'adulte. */
    val rootCoreBoardId: Long? = null,
    /** Le bas de la pile : l'écran dont l'onglet est marqué. */
    val rootId: Long = id,
    /** Les écrans de l'utilisateur, dans l'ordre des onglets ; arrivés avec la grille. */
    val screens: ImmutableList<Screen> = persistentListOf(),
    /** Names of the boards below this one in the stack, from the screen to the parent folder; they come with the board. */
    val ancestors: ImmutableList<String> = persistentListOf(),
) {
    /** The breadcrumb, from the screen to this board. */
    val path: ImmutableList<String> = (ancestors + name).toImmutableList()
}

/**
 * Une séance du mode accompagnant. [caregiverId] : l'accompagnant qui a donné son code, `null` si le
 * calcul l'a ouverte (aucun accompagnant). Il peut avoir été supprimé depuis : la séance continue.
 */
@Immutable
data class CaregiverSession(val caregiverId: Long?) {
    /** `null` for the calculation, or for a caregiver deleted since or not read yet. */
    fun caregiverName(caregivers: List<Caregiver>?): String? = caregiverId?.let { id -> caregivers?.firstOrNull { it.id == id }?.name }
}

@Immutable
data class BoardUiState(
    /** `null` tant que l'accueil n'est pas lu (au premier lancement, le temps d'insérer le vocabulaire de base). */
    val board: DisplayedBoard? = null,
    /** La phrase telle qu'elle s'affiche et se dit (« j'ai », pas « je ai »). */
    val message: ImmutableList<SentenceToken> = persistentListOf(),
    val speechStatus: SpeechStatus = SpeechStatus.Initializing,
    /** Les grilles ont été trouvées perdues : alerte pour l'adulte, jusqu'à acquittement. */
    val hasLostBoards: Boolean = false,
    /** La voix ne peut pas s'entendre (volume média à zéro ou coupé). */
    val isMuted: Boolean = false,
    /** Un appui sur « Son coupé » n'a pas pu monter le son : modale pour l'adulte. */
    val isVolumeLockedDialogOpen: Boolean = false,
    /** Le mode accompagnant, ouvert par le contrôle des adultes ; `null` : le mode utilisateur. */
    val caregiverSession: CaregiverSession? = null,
    /** Mode édition, dans le mode accompagnant seulement. */
    val isEditing: Boolean = false,
    /** La page des Réglages ouverte (dans le mode accompagnant seulement), `null` s'ils sont fermés. */
    val settingsPage: SettingsPage? = null,
    /** Le dernier déplacement de case a échoué (en édition) : rien n'a bougé. */
    val hasMoveFailed: Boolean = false,
    /** L'éditeur de case ouvert, en édition seulement. */
    val editor: CellEditorState? = null,
    /** La recherche de pictos ouverte depuis l'éditeur. */
    val pictogramSearch: PictogramSearchState? = null,
    /** La page des formes d'un verbe, à la place de la grille. */
    val verbForms: VerbFormsPage? = null,
    /** The child's keyboard and the word being typed; `null`: closed. */
    val keyboard: KeyboardInput? = null,
) {
    val isSettingsOpen: Boolean get() = settingsPage != null

    val isCaregiverMode: Boolean get() = caregiverSession != null

    val isKeyboardOpen: Boolean get() = keyboard != null

    /** "Back" exists: a board opened from a folder, or a page in place of the grid (even over the home board). */
    val canGoBack: Boolean get() = board?.canGoBack == true || verbForms != null || isKeyboardOpen

    /** La taille des cases de l'écran ouvert, lue sur son accueil d'origine ; `null` pour un écran hors des tailles. */
    val boardSize: BoardSize? get() = BoardSize.withHome(board?.rootCoreBoardId)

    /** A new screen takes the open board's size, the standard one before it is read. */
    val newScreenSize: BoardSize get() = boardSize ?: BoardSize.STANDARD
}
