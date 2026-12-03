package com.wobblebot.papotons.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.board.MAX_SCREENS
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Screen
import com.wobblebot.papotons.ui.board.TARGET_SPACING
import com.wobblebot.papotons.ui.theme.DISABLED_ALPHA
import kotlinx.collections.immutable.ImmutableList

/** Les actions sur les écrans, regroupées pour la signature des Réglages. */
@Immutable
data class ScreenActions(
    val onCreate: (name: String, size: BoardSize, withCoreVocabulary: Boolean) -> Unit,
    /** [size] `null` : la taille ne change pas. */
    val onEdit: (screenId: Long, name: String, size: BoardSize?) -> Unit,
    val loadBlockedSizes: suspend (screenId: Long) -> Map<BoardSize, String>,
    val onDelete: (Long) -> Unit,
    val onMove: (screenId: Long, targetIndex: Int) -> Unit,
)

/** Pas de modale ouverte. */
private const val NO_SCREEN_EDITED = -1L

/** Pour « Ajouter un écran ». */
private const val NEW_SCREEN = 0L

/** Pour les tests : la poignée n'a aucune sémantique pour TalkBack. */
internal const val SCREEN_DRAG_HANDLE_TAG = "screenDragHandle"

/** La ligne tirée passe au-dessus des autres. */
private const val DRAGGED_Z_INDEX = 1f
private val DRAGGED_ELEVATION = 8.dp

/**
 * Les écrans de l'utilisateur ouvert, dans l'ordre des onglets : ranger par glisser-déposer, modifier,
 * supprimer, ajouter. [newScreenSize] : la taille présélectionnée d'un nouvel écran (celle de l'écran
 * affiché). Les modales en cours vivent en `remember`, comme celles des utilisateurs.
 */
@Composable
fun ScreensPage(screens: ImmutableList<Screen>, state: ScreensUiState, newScreenSize: BoardSize, actions: ScreenActions) {
    var editedScreenId by remember { mutableLongStateOf(NO_SCREEN_EDITED) }
    var deletedScreenId by remember { mutableLongStateOf(NO_SCREEN_EDITED) }
    var orderBeforeMove by remember { mutableStateOf<ImmutableList<Screen>?>(null) }
    val drag = remember { ScreenDrag() }
    // Hauteurs mesurées, séparateur compris : lues seulement au lâcher.
    val rowHeights = remember { mutableMapOf<Long, Int>() }
    val canMove = canMoveScreens(state.isWorking, state.failure, orderBeforeMove, screens)
    val isAwaitingOrder by rememberUpdatedState(!canMove)
    SideEffect { if (canMove && drag.isDropped) drag.clear() }
    val move = { screenId: Long, targetIndex: Int ->
        orderBeforeMove = screens
        actions.onMove(screenId, targetIndex)
    }
    PageExplanation(stringResource(R.string.settings_screens_explanation))
    SettingsCard {
        screens.forEachIndexed { index, screen ->
            // Par écran, pas par rang : après un déplacement, le focus de TalkBack suit l'écran déplacé.
            key(screen.id) {
                val isDragged = drag.screenId == screen.id
                Column(
                    modifier = Modifier
                        .onSizeChanged { rowHeights[screen.id] = it.height }
                        .zIndex(if (isDragged) DRAGGED_Z_INDEX else 0f)
                        .graphicsLayer {
                            translationY = drag.offsetOf(screen.id, isAwaitingOrder)
                            shadowElevation = if (isDragged) DRAGGED_ELEVATION.toPx() else 0f
                        }
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    if (index > 0) SettingsDivider()
                    ScreenRow(
                        screen = screen,
                        index = index,
                        lastIndex = screens.lastIndex,
                        isEnabled = !state.isWorking,
                        canDelete = screens.size > 1,
                        canMove = canMove,
                        drag = drag,
                        onMove = { targetIndex -> move(screen.id, targetIndex) },
                        onDrop = { offset ->
                            val targetIndex = dropIndex(screens.map { rowHeights[it.id] ?: 0 }, index, offset)
                            if (targetIndex == index) {
                                drag.clear()
                            } else {
                                drag.isDropped = true
                                move(screen.id, targetIndex)
                            }
                        },
                        onEdit = { editedScreenId = screen.id },
                        onDelete = { deletedScreenId = screen.id },
                    )
                }
            }
        }
    }
    val isFull = screens.size >= MAX_SCREENS
    AddButton(stringResource(R.string.screen_add), enabled = !state.isWorking && !isFull) { editedScreenId = NEW_SCREEN }
    if (isFull) PageExplanation(stringResource(R.string.screen_limit_reached, MAX_SCREENS))
    state.failure?.let { failure -> FailureText(stringResource(failure.message)) }
    val close = { editedScreenId = NO_SCREEN_EDITED }
    if (editedScreenId == NEW_SCREEN) {
        ScreenDialog(
            target = ScreenDialogTarget.New(newScreenSize),
            onSave = { name, size, withCoreVocabulary ->
                close()
                actions.onCreate(name, size ?: newScreenSize, withCoreVocabulary)
            },
            onClose = close,
        )
    } else {
        screens.firstOrNull { it.id == editedScreenId }?.let { screen ->
            // Un état par écran : jamais le brouillon d'un autre.
            key(screen.id) {
                val blockedSizes by produceState(emptyMap<BoardSize, String>()) { value = actions.loadBlockedSizes(screen.id).filterKeys { it != screen.size } }
                ScreenDialog(
                    target = ScreenDialogTarget.Existing(screen.name, screen.size, blockedSizes),
                    onSave = { name, size, _ ->
                        close()
                        val newSize = size?.takeIf { it != screen.size }
                        if (name != screen.name || newSize != null) actions.onEdit(screen.id, name, newSize)
                    },
                    onClose = close,
                )
            }
        }
    }
    screens.firstOrNull { it.id == deletedScreenId }?.let { screen ->
        val closeDeletion = { deletedScreenId = NO_SCREEN_EDITED }
        DeleteScreenDialog(
            name = screen.name,
            onConfirm = {
                closeDeletion()
                actions.onDelete(screen.id)
            },
            onCancel = closeDeletion,
        )
    }
}

/**
 * Les poignées attendent l'ordre relu ([screens] différent de [orderBeforeMove], l'ordre d'avant le dernier
 * déplacement), pas seulement la fin de l'écriture : sinon un second glisser partirait des rangs d'avant et
 * défairait le premier. Un échec n'a rien écrit : les poignées reviennent pour réessayer, même après deux
 * échecs de suite.
 */
internal fun canMoveScreens(isWorking: Boolean, failure: ScreenFailure?, orderBeforeMove: List<Screen>?, screens: List<Screen>): Boolean =
    !isWorking && (failure != null || orderBeforeMove != screens)

/**
 * Le nom et la taille, puis modifier, supprimer et la poignée. Supprimer reste, grisé, pour le dernier écran :
 * un bouton qui disparaît sous TalkBack renverrait le focus en haut de la page. Monter et Descendre sont des
 * actions du nom pour TalkBack et le contacteur, qui ne glissent pas.
 */
@Composable
private fun ScreenRow(
    screen: Screen,
    index: Int,
    lastIndex: Int,
    isEnabled: Boolean,
    canDelete: Boolean,
    canMove: Boolean,
    drag: ScreenDrag,
    onMove: (targetIndex: Int) -> Unit,
    onDrop: (offset: Float) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val moveUpLabel = stringResource(R.string.screen_move_up_description, screen.name)
    val moveDownLabel = stringResource(R.string.screen_move_down_description, screen.name)
    fun moveAction(label: String, targetIndex: Int) = CustomAccessibilityAction(label) {
        if (canMove) onMove(targetIndex)
        canMove
    }
    Row(
        // Modifier, supprimer, poignée : trois cibles voisines, jamais collées.
        horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_MIN_HEIGHT)
            .padding(start = ROW_HORIZONTAL_PADDING),
    ) {
        // Un seul arrêt TalkBack : « Maison, Grandes cases (3 × 4) ».
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = ROW_VERTICAL_PADDING)
                .semantics(mergeDescendants = true) {
                    customActions = listOfNotNull(
                        moveAction(moveUpLabel, index - 1).takeIf { index > 0 },
                        moveAction(moveDownLabel, index + 1).takeIf { index < lastIndex },
                    )
                },
        ) {
            Text(text = screen.name, style = MaterialTheme.typography.bodyLarge, maxLines = NAME_MAX_LINES, overflow = TextOverflow.Ellipsis)
            Text(
                text = screen.size?.title() ?: stringResource(R.string.settings_board_size_unknown),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (index == 0) {
                Text(text = stringResource(R.string.screen_first), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        IconButton(onClick = onEdit, enabled = isEnabled) {
            Icon(painterResource(R.drawable.ic_edit), contentDescription = stringResource(R.string.screen_edit_description, screen.name))
        }
        IconButton(onClick = onDelete, enabled = isEnabled && canDelete) {
            Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.screen_delete_description, screen.name))
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .screenDragHandle(screen.id, drag, canMove, onDrop)
                .clearAndSetSemantics { testTag = SCREEN_DRAG_HANDLE_TAG },
        ) {
            Icon(
                painterResource(R.drawable.ic_drag_handle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (canMove) 1f else DISABLED_ALPHA),
            )
        }
    }
}

@Composable
private fun DeleteScreenDialog(name: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    ConfirmDeleteDialog(
        title = stringResource(R.string.screen_delete_confirm_title, name),
        text = stringResource(R.string.screen_delete_confirm_text),
        deleteLabel = stringResource(R.string.screen_delete),
        cancelLabel = stringResource(R.string.screen_cancel),
        onConfirm = onConfirm,
        onCancel = onCancel,
    )
}

internal val ScreenFailure.message: Int
    get() = when (this) {
        ScreenFailure.NotCreated -> R.string.screen_not_created
        ScreenFailure.NotChanged -> R.string.screen_not_changed
        ScreenFailure.DoesNotFit -> R.string.screen_does_not_fit
        ScreenFailure.NotDeleted -> R.string.screen_not_deleted
        ScreenFailure.NotMoved -> R.string.screen_not_moved
        ScreenFailure.StillLinked -> R.string.screen_still_linked
        ScreenFailure.TooMany -> R.string.screen_too_many
    }
