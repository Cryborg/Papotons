package com.wobblebot.papotons.ui.board

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wobblebot.papotons.apps.AppsSettingsActions
import com.wobblebot.papotons.apps.AppsUiState
import com.wobblebot.papotons.apps.AppsViewModel
import com.wobblebot.papotons.backup.BackupActions
import com.wobblebot.papotons.backup.BackupUiState
import com.wobblebot.papotons.caregiver.CaregiverActions
import com.wobblebot.papotons.caregiver.CaregiversUiState
import com.wobblebot.papotons.caregiver.CaregiversViewModel
import com.wobblebot.papotons.ui.settings.OnlineQuestionsSetting
import com.wobblebot.papotons.ui.settings.PreferencesResetViewModel
import com.wobblebot.papotons.ui.settings.ProfileActions
import com.wobblebot.papotons.ui.settings.ProfilesUiState
import com.wobblebot.papotons.ui.settings.ProfilesViewModel
import com.wobblebot.papotons.ui.settings.ScreenActions
import com.wobblebot.papotons.ui.settings.ScreensUiState
import com.wobblebot.papotons.ui.settings.ScreensViewModel
import com.wobblebot.papotons.ui.settings.SettingsContent
import com.wobblebot.papotons.ui.settings.SettingsDialog
import com.wobblebot.papotons.ui.settings.SettingsPage
import com.wobblebot.papotons.ui.settings.VoiceActions
import com.wobblebot.papotons.update.UpdateStatus
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

private const val TAG = "BoardSettingsDialog"
private const val PACKAGE_SCHEME = "package"

/** Les Réglages, ouverts en mode accompagnant, avec les actions de leurs pages. */
@Composable
fun BoardSettingsDialog(
    state: BoardUiState,
    viewModel: BoardViewModel,
    onPrint: (DisplayedBoard) -> Unit,
    onShare: (DisplayedBoard) -> Unit,
    backupState: BackupUiState,
    backupActions: BackupActions,
    profilesViewModel: ProfilesViewModel,
    profilesState: ProfilesUiState,
    caregiversViewModel: CaregiversViewModel,
    caregiversState: CaregiversUiState,
    screensViewModel: ScreensViewModel,
    screensState: ScreensUiState,
    preferencesResetViewModel: PreferencesResetViewModel,
    appsViewModel: AppsViewModel,
    appsState: AppsUiState,
    updateStatus: UpdateStatus,
    onStartUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    val engineVoices by viewModel.voices.collectAsStateWithLifecycle()
    val voices = remember(engineVoices) { engineVoices.toImmutableList() }
    val isOnlineQuestionsEnabled by viewModel.isOnlineQuestionsEnabled.collectAsStateWithLifecycle()
    val isOnlineQuestionsNotSaved by viewModel.isOnlineQuestionsNotSaved.collectAsStateWithLifecycle()
    val preferencesReset by preferencesResetViewModel.reset.collectAsStateWithLifecycle()
    val caregiverActions = remember(caregiversViewModel) {
        CaregiverActions(onSave = caregiversViewModel::onSave, onDelete = caregiversViewModel::onDelete)
    }
    val profileActions = remember(profilesViewModel) {
        ProfileActions(
            onChosen = profilesViewModel::onSwitch,
            onCreate = profilesViewModel::onCreate,
            onRename = profilesViewModel::onRename,
            onDelete = profilesViewModel::onDelete,
            onExitLockChanged = profilesViewModel::onExitLockChanged,
            onClearsSentenceChanged = profilesViewModel::onClearsSentenceChanged,
            onReturnsHomeChanged = profilesViewModel::onReturnsHomeChanged,
            onVerbAgreementChanged = profilesViewModel::onVerbAgreementChanged,
            onThemeChosen = profilesViewModel::onThemeChosen,
        )
    }
    val voiceActions = remember(profilesViewModel, viewModel) {
        VoiceActions(
            onChosen = profilesViewModel::onVoiceChosen,
            onSpeechRateChosen = profilesViewModel::onSpeechRateChosen,
            onPreview = viewModel::onVoicePreview,
            onOnlineQuestionsChanged = viewModel::onOnlineQuestionsChanged,
        )
    }
    val screenActions = remember(screensViewModel) {
        ScreenActions(
            onCreate = screensViewModel::onCreate,
            onEdit = screensViewModel::onEdit,
            loadBlockedSizes = screensViewModel::blockedSizes,
            onDelete = screensViewModel::onDelete,
            onMove = screensViewModel::onMove,
        )
    }
    val context = LocalContext.current
    val appsActions = remember(appsViewModel, viewModel, context) {
        AppsSettingsActions(
            loadApps = appsViewModel::launchableApps,
            onAdd = appsViewModel::onAdd,
            onMinutesChosen = appsViewModel::onMinutesChosen,
            onRemove = appsViewModel::onRemove,
            onAllowOverlay = {
                viewModel.onOverlayPermissionRequested()
                // Before Android 11, the package address opens Papotons' own page directly.
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts(PACKAGE_SCHEME, context.packageName, null))
                try {
                    context.startActivity(intent)
                } catch (exception: ActivityNotFoundException) {
                    Log.w(TAG, "No overlay permission page", exception)
                    viewModel.onOverlayPermissionRequestFailed()
                } catch (exception: SecurityException) {
                    Log.w(TAG, "Overlay permission page refused", exception)
                    viewModel.onOverlayPermissionRequestFailed()
                }
            },
        )
    }
    // Un échec d'une ouverture précédente ne s'affiche plus.
    LaunchedEffect(state.isSettingsOpen) {
        if (state.isSettingsOpen) {
            profilesViewModel.onShown()
            caregiversViewModel.onShown()
            screensViewModel.onShown()
            appsViewModel.onShown()
        } else {
            // A failure the Screens page showed is not toasted on the grid at the next rotation.
            screensViewModel.onShown()
        }
    }
    if (state.isSettingsOpen) {
        SettingsDialog(
            page = state.settingsPage ?: SettingsPage.Home,
            content = SettingsContent(
                boardName = state.board?.name,
                caregiverSession = state.caregiverSession,
                screens = state.board?.screens ?: persistentListOf(),
                screensState = screensState,
                newScreenSize = state.newScreenSize,
                profiles = profilesState,
                voices = voices,
                onlineQuestions = OnlineQuestionsSetting(isOnlineQuestionsEnabled, isOnlineQuestionsNotSaved),
                caregivers = caregiversState,
                backup = backupState,
                // Relu seulement Réglages ouverts.
                isAppPinned = rememberIsPinned(),
                updateStatus = updateStatus,
                preferencesReset = preferencesReset,
                apps = appsState,
                // Snapshot state refreshed by AppsViewModel.onResume: back from Android's page, the Settings recompose.
                canDrawOverlays = appsViewModel.canDrawOverlays,
            ),
            profileActions = profileActions,
            caregiverActions = caregiverActions,
            screenActions = screenActions,
            voiceActions = voiceActions,
            appsActions = appsActions,
            onPageChosen = viewModel::onSettingsPageChosen,
            onEditBoards = viewModel::onStartEditing,
            backupActions = backupActions,
            // La grille affichée derrière les Réglages, relue à l'appui.
            onPrint = { state.board?.let(onPrint) },
            onShare = { state.board?.let(onShare) },
            onSignOut = viewModel::onCaregiverSignedOut,
            onStartUpdate = onStartUpdate,
            onInstallUpdate = onInstallUpdate,
            onAcknowledgePreferencesReset = preferencesResetViewModel::onAcknowledge,
            onClose = viewModel::onCloseSettings,
        )
    }
}
