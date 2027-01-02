package com.wobblebot.papotons.backup

import android.content.ActivityNotFoundException
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wobblebot.papotons.R
import com.wobblebot.papotons.ui.settings.PageExplanation
import com.wobblebot.papotons.ui.settings.ROW_HORIZONTAL_PADDING
import com.wobblebot.papotons.ui.settings.SettingsDivider
import com.wobblebot.papotons.ui.settings.SettingsRow
import com.wobblebot.papotons.ui.settings.SettingsSection
import com.wobblebot.papotons.ui.settings.appBadgeColors

private const val TAG = "BackupSection"
/** Avec `application/zip`, le stockage local ajouterait `.zip` au nom proposé. */
private const val BACKUP_MIME_TYPE = "application/octet-stream"
private const val ANY_MIME_TYPE = "*/*"

private val PROGRESS_SIZE = 24.dp
private val PROGRESS_SPACING = 12.dp
private val DIALOG_PADDING = 24.dp

@Immutable
data class BackupActions(val onSave: () -> Unit, val onRestore: () -> Unit, val onRecover: () -> Unit)

/** The backup's document requests. [onTooLate]: a document came back after the adult left. */
@Composable
fun rememberBackupActions(viewModel: BackupViewModel, onTooLate: () -> Unit): BackupActions {
    val fileNamePattern = stringResource(R.string.backup_file_name)
    val savedTooLate = stringResource(R.string.backup_save_too_late)
    val restoredTooLate = stringResource(R.string.backup_restore_too_late)
    val context = LocalContext.current
    val saveDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE)) { document ->
        if (!viewModel.onSaveDocument(document)) {
            // A toast: the Settings close with the caregiver mode, and their message with them.
            if (document != null) Toast.makeText(context, savedTooLate, Toast.LENGTH_LONG).show()
            onTooLate()
        }
    }
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { document ->
        if (!viewModel.onRestoreDocument(document)) {
            if (document != null) Toast.makeText(context, restoredTooLate, Toast.LENGTH_LONG).show()
            onTooLate()
        }
    }
    return remember(viewModel, fileNamePattern) {
        BackupActions(
            onSave = {
                val fileName = viewModel.onSaveRequested(fileNamePattern)
                if (fileName != null) {
                    try {
                        saveDocument.launch(fileName)
                    } catch (exception: ActivityNotFoundException) {
                        Log.w(TAG, "No document creator", exception)
                        viewModel.onDocumentRequestFailed()
                    }
                }
            },
            onRestore = {
                if (viewModel.onRestoreRequested()) {
                    try {
                        // Any type: an `.obz` one varies from one provider to the next.
                        openDocument.launch(arrayOf(ANY_MIME_TYPE))
                    } catch (exception: ActivityNotFoundException) {
                        Log.w(TAG, "No document picker", exception)
                        viewModel.onDocumentRequestFailed()
                    }
                }
            },
            onRecover = viewModel::onRecoverRequested,
        )
    }
}

/**
 * Save, restore or recover the boards, on the Settings home; the result is written under the card.
 * The work in progress shows in [BackupWorkingDialog].
 */
@Composable
fun BackupSection(state: BackupUiState, actions: BackupActions) {
    val isEnabled = !state.isWorking
    SettingsSection(stringResource(R.string.backup_title)) {
        SettingsRow(
            icon = R.drawable.ic_save,
            badgeColors = appBadgeColors(),
            title = stringResource(R.string.backup_save),
            summary = stringResource(if (state.hasUnsavedChanges) R.string.settings_backup_unsaved else R.string.settings_backup_saved),
            onClick = actions.onSave,
            enabled = isEnabled,
        )
        SettingsDivider()
        SettingsRow(
            icon = R.drawable.ic_folder,
            badgeColors = appBadgeColors(),
            title = stringResource(R.string.backup_restore),
            summary = stringResource(R.string.backup_restore_description),
            onClick = actions.onRestore,
            enabled = isEnabled,
        )
        if (state.hasCorruptedCopies) {
            SettingsDivider()
            SettingsRow(
                icon = R.drawable.ic_folder_off,
                badgeColors = appBadgeColors(),
                title = stringResource(R.string.backup_recover),
                summary = null,
                onClick = actions.onRecover,
                enabled = isEnabled,
            )
        }
    }
    // Read by TalkBack, since the focus does not move. Always there, even empty: TalkBack only
    // announces the changes of a node that already exists.
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        state.message?.let { message ->
            Text(
                text = stringResource(message.text),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = ROW_HORIZONTAL_PADDING),
            )
        }
    }
    PageExplanation(stringResource(R.string.backup_explanation))
}

/**
 * Over the Settings while a work runs, with no button and no back: a write started from the Settings
 * (a screen deleted, a cell moved, by their id) would otherwise land, after a restore, on another
 * restored board that bears the same id.
 */
@Composable
fun BackupWorkingDialog() {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            val working = stringResource(R.string.backup_working)
            Row(
                horizontalArrangement = Arrangement.spacedBy(PROGRESS_SPACING),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(DIALOG_PADDING)
                    .semantics(mergeDescendants = true) { paneTitle = working },
            ) {
                CircularProgressIndicator(modifier = Modifier.size(PROGRESS_SIZE))
                Text(working)
            }
        }
    }
}

@get:StringRes
private val BackupMessage.text: Int
    get() = when (this) {
        BackupMessage.Saved -> R.string.backup_saved
        BackupMessage.SavedWithoutSomeImages -> R.string.backup_saved_without_some_images
        BackupMessage.SaveFailed -> R.string.backup_save_failed
        BackupMessage.SaveTooLarge -> R.string.backup_save_too_large
        BackupMessage.Restored -> R.string.backup_restored
        BackupMessage.RestoredWithoutSomeImages -> R.string.backup_restored_without_some_images
        BackupMessage.Recovered -> R.string.backup_recovered
        BackupMessage.NothingRecovered -> R.string.backup_nothing_recovered
        BackupMessage.RestoreFailed -> R.string.backup_restore_failed
        BackupMessage.NotPapotons -> R.string.backup_refused_not_papotons
        BackupMessage.Unreadable -> R.string.backup_refused_unreadable
        BackupMessage.TooLarge -> R.string.backup_refused_too_large
        BackupMessage.Invalid -> R.string.backup_refused_invalid
        BackupMessage.NoDocumentApp -> R.string.backup_no_document_app
    }
