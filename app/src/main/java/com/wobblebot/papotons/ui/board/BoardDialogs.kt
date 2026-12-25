package com.wobblebot.papotons.ui.board

import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.wobblebot.papotons.backup.BackupUiState
import com.wobblebot.papotons.backup.BackupWorkingDialog
import com.wobblebot.papotons.backup.PendingRestore
import com.wobblebot.papotons.backup.RecoveryChoiceDialog
import com.wobblebot.papotons.backup.RestoreConfirmDialog
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.ui.edit.CellEditorDialog
import com.wobblebot.papotons.ui.edit.EditorSpeech
import com.wobblebot.papotons.ui.edit.PictogramSearchDialog
import com.wobblebot.papotons.ui.settings.EditScreenDialog
import com.wobblebot.papotons.ui.settings.ScreenDialog
import com.wobblebot.papotons.ui.settings.ScreenDialogTarget
import kotlinx.collections.immutable.toImmutableList

private const val TAG = "BoardDialogs"

/** Éditeur de case et recherche de picto, avec l'appareil photo et la galerie qu'ils ouvrent. */
@Composable
internal fun CellEditorDialogs(state: BoardUiState, viewModel: BoardViewModel) {
    val context = LocalContext.current
    val editorSpeech = remember(viewModel, state.speechStatus, state.isMuted) {
        EditorSpeech(status = state.speechStatus, isMuted = state.isMuted, onListen = viewModel::onEditorListen)
    }
    val canTakePhoto = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), viewModel::onCameraResult)
    val choosePhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), viewModel::onPhotoResult)
    state.editor?.let { editor ->
        CellEditorDialog(
            state = editor,
            onSave = viewModel::onEditorSave,
            onDelete = viewModel::onEditorDelete,
            onSearchPictogram = viewModel::onSearchOpen,
            onRemovePictogram = viewModel::onChosenPictogramRemoved,
            onFolderChosen = viewModel::onFolderChosen,
            onTakePhoto = if (canTakePhoto) {
                {
                    try {
                        takePhoto.launch(viewModel.onCameraRequested())
                    } catch (exception: ActivityNotFoundException) {
                        Log.w(TAG, "No camera app", exception)
                        viewModel.onPhotoRequestFailed()
                    }
                }
            } else {
                null
            },
            onChoosePhoto = {
                try {
                    viewModel.onGalleryRequested()
                    choosePhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                } catch (exception: ActivityNotFoundException) {
                    Log.w(TAG, "No photo picker", exception)
                    viewModel.onPhotoRequestFailed()
                }
            },
            onClose = viewModel::onEditorClose,
            speech = editorSpeech,
        )
    }
    state.pictogramSearch?.let { search ->
        PictogramSearchDialog(
            state = search,
            onSearch = viewModel::onSearch,
            onPick = viewModel::onSearchPick,
            onClose = viewModel::onSearchClose,
        )
    }
}

/** The bar's « + »: a new screen, then shown. Never left open over the child's grid once the caregiver mode ends. */
@Composable
internal fun NewScreenFromBarDialog(state: BoardUiState, onCreate: (String, BoardSize) -> Unit, onClose: () -> Unit) {
    LaunchedEffect(state.isCaregiverMode) { if (!state.isCaregiverMode) onClose() }
    if (!state.isCaregiverMode) return
    ScreenDialog(
        target = ScreenDialogTarget.New(state.newScreenSize),
        onSave = { name, size ->
            onClose()
            onCreate(name, checkNotNull(size) { "A new screen always has a size" })
        },
        onClose = onClose,
    )
}

/** The edit banner's pencil: the open screen's name and size. Closed with editing, never left over the child's grid. */
@Composable
internal fun EditScreenFromBannerDialog(
    state: BoardUiState,
    onEdit: (screenId: Long, name: String, size: BoardSize?) -> Unit,
    loadBlockedSizes: suspend (screenId: Long) -> Map<BoardSize, String>,
    onClose: () -> Unit,
) {
    val board = state.board
    val screen = board?.screens?.firstOrNull { it.id == board.rootId }?.takeIf { state.isEditing }
    LaunchedEffect(screen == null) { if (screen == null) onClose() }
    if (screen == null) return
    // One state per screen: never another one's draft.
    key(screen.id) { EditScreenDialog(screen, onEdit, loadBlockedSizes, onClose) }
}

/** The confirmations of a restore or a recovery, over the Settings, where the backup lives. */
@Composable
internal fun BackupDialogs(
    isSettingsOpen: Boolean,
    state: BackupUiState,
    onChooseRecovery: (PendingRestore) -> Unit,
    onCancelRecoveryChoice: () -> Unit,
    onConfirmRestore: () -> Unit,
    onCancelRestore: () -> Unit,
) {
    if (!isSettingsOpen) return
    val pending = state.pendingRestore
    if (state.isWorking) {
        BackupWorkingDialog()
    } else if (pending != null) {
        RestoreConfirmDialog(
            fileName = pending.fileName,
            recovery = pending.recovery,
            currentProfileNames = state.currentProfileNames,
            restoredProfileNames = remember(pending) { pending.profileNames.toImmutableList() },
            boardCount = pending.boardCount,
            cellCount = pending.cellCount,
            onConfirm = onConfirmRestore,
            onCancel = onCancelRestore,
        )
    } else if (state.recoveryChoices.isNotEmpty()) {
        RecoveryChoiceDialog(choices = state.recoveryChoices, onChoose = onChooseRecovery, onCancel = onCancelRecoveryChoice)
    }
}
