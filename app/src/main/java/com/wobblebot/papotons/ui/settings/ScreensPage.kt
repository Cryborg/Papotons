package com.wobblebot.papotons.ui.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import androidx.compose.ui.semantics.stateDescription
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
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableMap

/** Les actions sur les écrans, regroupées pour la signature des Réglages. */
@Immutable
data class ScreenActions(
    val onCreate: (name: String, size: BoardSize, withCoreVocabulary: Boolean) -> Unit,
    /** [size] `null`: the size does not change. */
    val onEdit: (screenId: Long, name: String, size: BoardSize?) -> Unit,
    val loadBlockedSizes: suspend (screenId: Long) -> Map<BoardSize, String>,
    val onDelete: (Long) -> Unit,
    val onMove: (screenId: Long, targetIndex: Int, onNotMoved: () -> Unit) -> Unit,
)

/** Pas de modale ouverte. */
private const val NO_SCREEN = -1L

/** Pour « Ajouter un écran ». */
private const val NEW_SCREEN = 0L

/** For the tests: the handle has no semantics for TalkBack. */
internal const val SCREEN_DRAG_HANDLE_TAG = "screenDragHandle"

/** The dragged row goes over the others. */
private const val DRAGGED_Z_INDEX = 1f
private const val NOT_DRAGGED = -1
private val DRAGGED_ELEVATION = 8.dp

/**
 * The open profile's screens, in tab order: reorder by drag and drop, edit, delete, add. [newScreenSize]: the
 * size preselected for a new screen (the shown screen's). The open dialogs live in `remember`, like the
 * profiles' ones.
 */
@Composable
fun ScreensPage(screens: ImmutableList<Screen>, state: ScreensUiState, newScreenSize: BoardSize, actions: ScreenActions) {
    var editedScreenId by remember { mutableLongStateOf(NO_SCREEN) }
    var deletedScreenId by remember { mutableLongStateOf(NO_SCREEN) }
    var orderBeforeMove by remember { mutableStateOf<ImmutableList<Screen>?>(null) }
    val drag = remember { ScreenDrag() }
    // Measured heights, divider included: read only on drop.
    val rowHeights = remember { mutableMapOf<Long, Int>() }
    val canMove = canMoveScreens(state.isWorking, orderBeforeMove, screens)
    SideEffect { if (canMove && drag.isDropped) drag.clear() }
    fun rowHeightsInOrder() = screens.map { rowHeights[it.id] ?: 0 }
    val draggedIndex = if (drag.isLifted(isAwaitingOrder = !canMove)) screens.indexOfFirst { it.id == drag.screenId } else NOT_DRAGGED
    // Derived: the page recomposes when the landing rank changes, not on every frame of the drag.
    val landingIndex by remember(screens, draggedIndex) {
        derivedStateOf { if (draggedIndex == NOT_DRAGGED) NOT_DRAGGED else dropIndex(rowHeightsInOrder(), draggedIndex, drag.offset) }
    }
    val move = { screenId: Long, targetIndex: Int ->
        orderBeforeMove = screens
        // A failure wrote nothing: the order will not change, the handles come back to try again.
        actions.onMove(screenId, targetIndex) { orderBeforeMove = null }
    }
    PageExplanation(stringResource(R.string.settings_screens_explanation))
    SettingsCard {
        screens.forEachIndexed { index, screen ->
            // By screen, not by rank: after a move, TalkBack's focus follows the moved screen.
            key(screen.id) {
                val isDragged = drag.screenId == screen.id
                val makeWay = if (draggedIndex == NOT_DRAGGED) 0f else makeWayOffset(index, draggedIndex, landingIndex, rowHeights[screens[draggedIndex].id] ?: 0)
                // Snapped once the drag ends: the new order already holds the row where it slid to.
                val shift = animateFloatAsState(makeWay, animationSpec = if (draggedIndex == NOT_DRAGGED) snap() else spring())
                Column(
                    modifier = Modifier
                        .onSizeChanged { rowHeights[screen.id] = it.height }
                        .zIndex(if (isDragged) DRAGGED_Z_INDEX else 0f)
                        .graphicsLayer {
                            translationY = drag.offsetOf(screen.id, isAwaitingOrder = !canMove) + shift.value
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
                        canDrag = canMove && screens.size > 1,
                        drag = drag,
                        onMove = { targetIndex -> move(screen.id, targetIndex) },
                        onDrop = { offset ->
                            val targetIndex = dropIndex(rowHeightsInOrder(), index, offset)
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
    val close = { editedScreenId = NO_SCREEN }
    if (editedScreenId == NEW_SCREEN) {
        ScreenDialog(
            target = ScreenDialogTarget.New(newScreenSize),
            onSave = { name, size, withCoreVocabulary ->
                close()
                actions.onCreate(name, checkNotNull(size) { "A new screen always has a size" }, withCoreVocabulary)
            },
            onClose = close,
        )
    } else {
        screens.firstOrNull { it.id == editedScreenId }?.let { screen ->
            // One state per screen: never another one's draft.
            key(screen.id) { EditScreenDialog(screen, actions, onClose = close) }
        }
    }
    screens.firstOrNull { it.id == deletedScreenId }?.let { screen ->
        val closeDeletion = { deletedScreenId = NO_SCREEN }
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

/** Name and size; the sizes where the screen would not fit are greyed once read. */
@Composable
private fun EditScreenDialog(screen: Screen, actions: ScreenActions, onClose: () -> Unit) {
    val blockedSizes by produceState<ImmutableMap<BoardSize, String>?>(null) {
        value = actions.loadBlockedSizes(screen.id).filterKeys { it != screen.size }.toImmutableMap()
    }
    ScreenDialog(
        target = ScreenDialogTarget.Existing(screen.name, screen.size, blockedSizes),
        onSave = { name, size, _ ->
            onClose()
            val newSize = size?.takeIf { it != screen.size }
            if (name != screen.name || newSize != null) actions.onEdit(screen.id, name, newSize)
        },
        onClose = onClose,
    )
}

/**
 * The handles wait for the order read again ([screens] other than [orderBeforeMove], the order before the
 * last move, reset to `null` by a failure), not only for the end of the write: otherwise a second drag would
 * start from the old ranks and undo the first.
 */
internal fun canMoveScreens(isWorking: Boolean, orderBeforeMove: List<Screen>?, screens: List<Screen>): Boolean =
    !isWorking && orderBeforeMove != screens

/**
 * Name and size, then edit, delete and the handle. Delete stays, greyed, for the last screen: a button that
 * disappears under TalkBack would send the focus to the top of the page. Move up and down are actions of the
 * name for TalkBack and switch access, which do not drag.
 */
@Composable
private fun ScreenRow(
    screen: Screen,
    index: Int,
    lastIndex: Int,
    isEnabled: Boolean,
    canDelete: Boolean,
    canMove: Boolean,
    canDrag: Boolean,
    drag: ScreenDrag,
    onMove: (targetIndex: Int) -> Unit,
    onDrop: (offset: Float) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val moveUpLabel = stringResource(R.string.screen_move_up_description, screen.name)
    val moveDownLabel = stringResource(R.string.screen_move_down_description, screen.name)
    val rank = stringResource(R.string.screen_rank, index + 1, lastIndex + 1)
    val lastScreenNotDeleted = stringResource(R.string.screen_last_not_deleted)
    fun moveAction(label: String, targetIndex: Int) = CustomAccessibilityAction(label) {
        onMove(targetIndex)
        true
    }
    Row(
        // Edit, delete, handle: three neighboring targets, never touching.
        horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_MIN_HEIGHT)
            .padding(start = ROW_HORIZONTAL_PADDING),
    ) {
        // A single TalkBack stop: « Maison, Grandes cases (3 × 4) ».
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = ROW_VERTICAL_PADDING)
                .semantics(mergeDescendants = true) {
                    // Said again after Monter or Descendre: the focus stays on the moved row, nothing else changes.
                    stateDescription = rank
                    // Like the ends of the list: no action while the new order is awaited, rather than a silent refusal.
                    if (canMove) {
                        customActions = listOfNotNull(
                            moveAction(moveUpLabel, index - 1).takeIf { index > 0 },
                            moveAction(moveDownLabel, index + 1).takeIf { index < lastIndex },
                        )
                    }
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
        IconButton(
            onClick = onDelete,
            enabled = isEnabled && canDelete,
            modifier = Modifier.semantics { if (!canDelete) stateDescription = lastScreenNotDeleted },
        ) {
            Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.screen_delete_description, screen.name))
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(if (canDrag) Modifier.systemGestureExclusion() else Modifier)
                .screenDragHandle(screen.id, drag, canDrag, onDrop)
                .minimumInteractiveComponentSize()
                .clearAndSetSemantics { testTag = SCREEN_DRAG_HANDLE_TAG },
        ) {
            Icon(
                painterResource(R.drawable.ic_drag_handle),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (canDrag) 1f else DISABLED_ALPHA),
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
