package com.wobblebot.papotons.ui.board

import com.wobblebot.papotons.apps.AppLink
import com.wobblebot.papotons.apps.APPS_MENU_TEST_TAG
import com.wobblebot.papotons.apps.AppsMenu
import com.wobblebot.papotons.apps.AppsSettingsActions
import com.wobblebot.papotons.apps.AppsUiState
import com.wobblebot.papotons.apps.AppsViewModel
import com.wobblebot.papotons.backup.BackupActions
import com.wobblebot.papotons.backup.rememberBackupActions
import com.wobblebot.papotons.backup.BackupWorkingDialog
import com.wobblebot.papotons.backup.BackupUiState
import com.wobblebot.papotons.backup.BackupViewModel
import com.wobblebot.papotons.backup.PendingRestore
import com.wobblebot.papotons.backup.RecoveryChoiceDialog
import com.wobblebot.papotons.backup.RestoreConfirmDialog
import com.wobblebot.papotons.caregiver.AdultGateDialog
import com.wobblebot.papotons.caregiver.CaregiverActions
import com.wobblebot.papotons.caregiver.CaregiversUiState
import com.wobblebot.papotons.caregiver.CaregiversViewModel
import com.wobblebot.papotons.keyboard.KEYBOARD_TEST_TAG
import com.wobblebot.papotons.keyboard.KeyboardInput
import com.wobblebot.papotons.keyboard.KeyboardLayout
import com.wobblebot.papotons.keyboard.KeyboardPage
import com.wobblebot.papotons.keyboard.KeyboardViewModel
import com.wobblebot.papotons.speech.SpeechUnavailableDialog
import com.wobblebot.papotons.speech.VolumeLockedDialog
import com.wobblebot.papotons.update.UpdateStatus
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.MultiWindowModeChangedInfo
import androidx.core.app.OnMultiWindowModeChangedProvider
import androidx.core.util.Consumer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.wobblebot.papotons.R
import com.wobblebot.papotons.apps.isAppsButtonShown
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.layoutGrid
import com.wobblebot.papotons.grammar.SentenceToken
import com.wobblebot.papotons.grammar.VERB_FORMS_TEST_TAG
import com.wobblebot.papotons.grammar.VerbFormsGrid
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.ui.edit.CellEditorDialog
import com.wobblebot.papotons.ui.edit.EditorSpeech
import com.wobblebot.papotons.ui.edit.PictogramSearchDialog
import com.wobblebot.papotons.ui.settings.OnlineQuestionsSetting
import com.wobblebot.papotons.ui.settings.PreferencesResetViewModel
import com.wobblebot.papotons.ui.settings.ProfileFailure
import com.wobblebot.papotons.ui.settings.ProfileActions
import com.wobblebot.papotons.ui.settings.ProfilesUiState
import com.wobblebot.papotons.ui.settings.ProfilesViewModel
import com.wobblebot.papotons.ui.settings.ScreenActions
import com.wobblebot.papotons.ui.settings.ScreenDialog
import com.wobblebot.papotons.ui.settings.ScreenDialogTarget
import com.wobblebot.papotons.ui.settings.CREATION_FAILURES
import com.wobblebot.papotons.ui.settings.EDIT_FAILURES
import com.wobblebot.papotons.ui.settings.EditScreenDialog
import com.wobblebot.papotons.ui.settings.ScreensUiState
import com.wobblebot.papotons.ui.settings.ScreensViewModel
import com.wobblebot.papotons.ui.settings.message
import com.wobblebot.papotons.data.board.MAX_SCREENS
import com.wobblebot.papotons.ui.settings.SettingsContent
import com.wobblebot.papotons.ui.settings.SettingsDialog
import com.wobblebot.papotons.ui.settings.VoiceActions
import com.wobblebot.papotons.ui.settings.SettingsPage
import com.wobblebot.papotons.ui.settings.openProfile
import com.wobblebot.papotons.ui.settings.openProfileName
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

private const val TAG = "BoardScreen"
private const val PACKAGE_SCHEME = "package"

/** Réglages de synthèse vocale d'Android : action non publique, d'où les replis. */
private const val TTS_SETTINGS_ACTION = "com.android.settings.TTS_SETTINGS"

/** Avec `application/zip`, le stockage local ajouterait `.zip` au nom proposé. */

@Immutable
data class BoardActions(
    val onCellClick: (Cell) -> Unit,
    val onBack: () -> Unit,
    val onHome: () -> Unit,
    val onSpeakMessage: () -> Unit,
    val onDeleteLastWord: () -> Unit,
    val onClearMessage: () -> Unit,
    val onSpeechAlertClick: () -> Unit,
    val onMutedAlertClick: () -> Unit,
    val onLostBoardsAlertClick: () -> Unit,
    val onSettingsClick: () -> Unit,
    val onEmptySlotClick: (row: Int, column: Int) -> Unit,
    val onStopEditing: () -> Unit,
    val onCellLongClick: (Cell) -> Unit = {},
    val onVerbFormClick: (String) -> Unit = {},
    val onLeaveClick: () -> Unit = {},
    val onScreenChosen: (Long) -> Unit = {},
    val onCellMoved: (cell: Cell, toRow: Int, toColumn: Int) -> Unit = { _, _, _ -> },
    val onEditFolder: () -> Unit = {},
    val onProfileClick: () -> Unit = {},
    val onKeyboardClick: () -> Unit = {},
    val onKeyboardInput: (change: (KeyboardInput) -> KeyboardInput) -> Unit = {},
    val onTypedWord: (closesKeyboard: Boolean) -> Unit = {},
    /** With the layout the switch key showed. */
    val onSwitchKeyboardLayout: (shown: KeyboardLayout) -> Unit = {},
    val onAskQuestion: () -> Unit = {},
    val onAppsMenuOpened: () -> Unit = {},
    val onAppClick: (AppLink) -> Unit = {},
    val onStartEditing: () -> Unit = {},
    val onAddScreen: () -> Unit = {},
    val onEditScreen: () -> Unit = {},
    val onHistorySentenceChosen: (Long) -> Unit = {},
    val onHistorySentenceRemoved: (Long) -> Unit = {},
)

/** Branche [BoardScreen] sur son ViewModel : retour arrière, premier plan, modale de la voix. */
@Composable
fun BoardRoute(
    viewModel: BoardViewModel,
    state: BoardUiState,
    updateStatus: UpdateStatus,
    onStartUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    /** Opens Android's print dialog; `false` when it could not open. */
    onPrintBoard: (DisplayedBoard) -> Boolean,
    /** Writes the board as a PDF for Android's share sheet; throws when it cannot. */
    onWriteSharedBoard: suspend (DisplayedBoard) -> Uri,
    backupViewModel: BackupViewModel = hiltViewModel(),
    profilesViewModel: ProfilesViewModel = hiltViewModel(),
    caregiversViewModel: CaregiversViewModel = hiltViewModel(),
    screensViewModel: ScreensViewModel = hiltViewModel(),
    preferencesResetViewModel: PreferencesResetViewModel = hiltViewModel(),
    keyboardViewModel: KeyboardViewModel = hiltViewModel(),
    appsViewModel: AppsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    // Collected with the screen, not when the keyboard opens: the stored layout is read before the child opens it.
    val keyboardLayout by keyboardViewModel.layout.collectAsStateWithLifecycle()
    val backupState by backupViewModel.uiState.collectAsStateWithLifecycle()
    val profilesState by profilesViewModel.uiState.collectAsStateWithLifecycle()
    // Collecté dès l'écran affiché : le contrôle ne doit pas attendre la lecture au moment de l'appui.
    val caregiversState by caregiversViewModel.uiState.collectAsStateWithLifecycle()
    val appsState by appsViewModel.uiState.collectAsStateWithLifecycle()
    var isSpeechDialogOpen by rememberSaveable { mutableStateOf(false) }
    var areSettingsUnreachable by rememberSaveable { mutableStateOf(false) }
    var isLostBoardsDialogOpen by rememberSaveable { mutableStateOf(false) }
    // Devant le contrôle, pas derrière : le restaurer ne fait que redemander la réponse.
    var gatedAction by rememberSaveable(stateSaver = GatedActionSaver) { mutableStateOf<GatedAction?>(null) }
    // Jamais sauvée : rouverte après la mort du processus, elle s'offrirait à qui reprend la tablette.
    var isPeopleDialogOpen by remember { mutableStateOf(false) }
    // Like the Settings' screen dialog: a rotation closes it.
    var isNewScreenDialogOpen by remember { mutableStateOf(false) }
    var isEditScreenDialogOpen by remember { mutableStateOf(false) }
    val screensState by screensViewModel.uiState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val isExitLocked = profilesState.openProfile()?.isExitLocked
    // Suivi par l'écouteur d'Android : une fenêtre libre n'entraîne pas toujours la recréation de l'activité.
    var isInMultiWindow by remember { mutableStateOf(activity?.isInMultiWindowMode == true) }
    DisposableEffect(activity) {
        val provider = activity as? OnMultiWindowModeChangedProvider
        val listener = Consumer<MultiWindowModeChangedInfo> { isInMultiWindow = it.isInMultiWindowMode }
        provider?.addOnMultiWindowModeChangedListener(listener)
        onDispose { provider?.removeOnMultiWindowModeChangedListener(listener) }
    }
    // Lu à l'appui, pas capturé : les actions ne se recréent pas quand l'option change.
    val isLeaveGated by rememberUpdatedState(needsGateToLeave(isExitLocked, state.isCaregiverMode))
    // The one place that says what each gated action does, once the gate is passed or the mode open.
    fun perform(action: GatedAction) {
        when (action) {
            GatedAction.OpenSettings -> viewModel.onSettingsRequested()
            GatedAction.AcknowledgeLostBoards -> viewModel.onAcknowledgeLostBoards()
            GatedAction.LeaveApp -> activity?.let(::leaveToHomeScreen)
            is GatedAction.SwitchProfile -> profilesViewModel.onSwitch(action.profileId)
            is GatedAction.SignIn -> Unit
        }
    }
    fun performOrGate(action: GatedAction) {
        if (viewModel.isCaregiverModeNow) perform(action) else gatedAction = action
    }
    val actions = remember(viewModel) {
        BoardActions(
            onCellClick = viewModel::onCellClick,
            onBack = viewModel::onBack,
            onHome = viewModel::onHome,
            onSpeakMessage = viewModel::onSpeakMessage,
            onAskQuestion = viewModel::onAskQuestion,
            onHistorySentenceChosen = viewModel::onHistorySentenceChosen,
            onHistorySentenceRemoved = viewModel::onHistorySentenceRemoved,
            onDeleteLastWord = viewModel::onDeleteLastWord,
            onClearMessage = viewModel::onClearMessage,
            onSpeechAlertClick = {
                areSettingsUnreachable = false
                isSpeechDialogOpen = true
            },
            onMutedAlertClick = viewModel::onMutedAlertClick,
            onLostBoardsAlertClick = { isLostBoardsDialogOpen = true },
            onSettingsClick = { performOrGate(GatedAction.OpenSettings) },
            onEmptySlotClick = viewModel::onEmptySlotClick,
            onStopEditing = viewModel::onStopEditing,
            onEditFolder = viewModel::onEditFolder,
            onCellLongClick = viewModel::onCellLongClick,
            onVerbFormClick = viewModel::onVerbFormClick,
            onLeaveClick = { if (isLeaveGated) gatedAction = GatedAction.LeaveApp else perform(GatedAction.LeaveApp) },
            onScreenChosen = viewModel::onScreenChosen,
            onCellMoved = viewModel::onCellMoved,
            onProfileClick = { isPeopleDialogOpen = true },
            onKeyboardClick = viewModel::onKeyboardClick,
            onKeyboardInput = viewModel::onKeyboardInput,
            onAppsMenuOpened = appsViewModel::onMenuOpened,
            onAppClick = { app ->
                val planned = appsViewModel.plannedLaunch(app)
                // Back from the app, the child finds the grid; a failed launch leaves the apps menu open.
                if (activity != null && planned != null && launchApp(activity, planned, appsViewModel.session)) {
                    viewModel.onAppLaunching()
                }
            },
            onTypedWord = viewModel::onTypedWord,
            onSwitchKeyboardLayout = keyboardViewModel::onSwitchLayout,
            onStartEditing = viewModel::onStartEditing,
            onAddScreen = { isNewScreenDialogOpen = true },
            onEditScreen = { isEditScreenDialogOpen = true },
        )
    }
    // User not read yet: no pinning (it would be asked at every launch of an unprotected user), but the
    // Bureau entry stays behind the check.
    ExitLockEffect(isExitLocked = isExitLocked == true)
    LifecycleResumeEffect(appsViewModel) {
        appsViewModel.onResume()
        onPauseOrDispose {}
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.recoverSpeech()
        viewModel.onReturnToForeground()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }
    // The Screens page of the Settings shows its own failures; a creation from the bar's « + » or an edit from
    // the edit banner is said here.
    LaunchedEffect(screensState.failure) {
        val failure = screensState.failure ?: return@LaunchedEffect
        if ((failure in CREATION_FAILURES || failure in EDIT_FAILURES) && state.settingsPage != SettingsPage.Screens) {
            Toast.makeText(context, failure.message, Toast.LENGTH_LONG).show()
            screensViewModel.onShown()
        }
    }
    if (isNewScreenDialogOpen) {
        NewScreenFromBarDialog(
            state = state,
            onCreate = { name, size ->
                screensViewModel.onCreate(name, size) { screenId ->
                    // The caregiver mode may have ended during the write: the child stays where they are.
                    if (viewModel.isCaregiverModeNow) viewModel.onScreenChosen(screenId)
                }
            },
            onClose = { isNewScreenDialogOpen = false },
        )
    }
    if (isEditScreenDialogOpen) {
        EditScreenFromBannerDialog(
            state = state,
            onEdit = screensViewModel::onEdit,
            loadBlockedSizes = screensViewModel::blockedSizes,
            onClose = { isEditScreenDialogOpen = false },
        )
    }
    // Only the Users page of the Settings shows this failure: switched from the people list, it is elsewhere.
    val notSwitched = stringResource(R.string.profile_not_switched)
    LaunchedEffect(profilesState.failure) {
        if (profilesState.failure == ProfileFailure.NotSwitched && state.settingsPage != SettingsPage.Profiles) {
            Toast.makeText(context, notSwitched, Toast.LENGTH_LONG).show()
            // Shown once: a rotation recreates the effect with the same failure.
            profilesViewModel.onShown()
        }
    }
    // Un vrai départ (écran éteint, autre appli) termine le mode accompagnant : la tablette rendue à
    // l'enfant n'y est jamais. Une rotation, qui passe aussi par ON_STOP, le garde.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        // L'appli photo, le sélecteur de document, le réglage de superposition, le dialogue d'impression
        // et le sélecteur de partage font passer par ON_STOP sans que l'adulte soit parti.
        val isAwaitingOverlayPermission = viewModel.onStopped()
        val isAwaitingOtherApp = viewModel.isAwaitingPhoto || isAwaitingOverlayPermission ||
            backupViewModel.isAwaitingDocument || viewModel.isOtherAppOpen
        val isLeaving = activity?.isChangingConfigurations != true
        if (isLeaving && !isAwaitingOtherApp) {
            viewModel.onAdultLeft()
            // Now, not through the Settings closing: back after a while, the board state is read again
            // late, and a restore confirmation would show again over the child's grid meanwhile.
            backupViewModel.onSettingsClosed()
        }
        // Même en attente d'une autre appli, le contrôle et la liste des personnes se ferment : passé la
        // multiplication de « Code oublié ? », le contrôle ouvrirait l'accès à qui reprend la tablette.
        if (isLeaving) {
            gatedAction = null
            isPeopleDialogOpen = false
        }
    }
    // À l'accueil, le retour arrière garde son sens habituel (quitter l'appli) ; en édition, il la termine.
    BackHandler(enabled = state.canGoBack, onBack = viewModel::onBack)
    BackHandler(enabled = state.isEditing && state.board?.canGoBack != true, onBack = viewModel::onStopEditing)
    // The backup lives only while the Settings are open.
    LaunchedEffect(state.isSettingsOpen) {
        if (state.isSettingsOpen) backupViewModel.onSettingsOpened() else backupViewModel.onSettingsClosed()
    }
    BoardScreen(
        state = state,
        actions = actions,
        profileName = profilesState.openProfileName(),
        caregiverName = state.caregiverSession?.caregiverName(caregiversState.caregivers),
        isLeaveGated = isLeaveGated,
        isInMultiWindow = isInMultiWindow,
        keyboardLayout = keyboardLayout,
        appsState = appsState,
    )
    // A document back too late (the adult has left) ends the caregiver mode, as a photo does.
    val backupActions = rememberBackupActions(backupViewModel, onTooLate = viewModel::onAdultLeft)
    val shareBoard = rememberBoardShare(
        writeSharedPdf = onWriteSharedBoard,
        isCaregiverMode = { viewModel.isCaregiverModeNow },
        isOtherAppOpen = { viewModel.isOtherAppOpen },
        onOtherAppOpened = viewModel::onOtherAppOpened,
    )
    BoardSettingsDialog(
        state = state,
        viewModel = viewModel,
        onPrint = { board -> if (onPrintBoard(board)) viewModel.onOtherAppOpened() },
        onShare = shareBoard,
        backupState = backupState,
        backupActions = backupActions,
        profilesViewModel = profilesViewModel,
        profilesState = profilesState,
        caregiversViewModel = caregiversViewModel,
        caregiversState = caregiversState,
        screensViewModel = screensViewModel,
        screensState = screensState,
        preferencesResetViewModel = preferencesResetViewModel,
        appsViewModel = appsViewModel,
        appsState = appsState,
        updateStatus = updateStatus,
        onStartUpdate = onStartUpdate,
        onInstallUpdate = onInstallUpdate,
    )
    gatedAction?.let { action ->
        AdultGateDialog(
            state = caregiversState,
            onVerify = caregiversViewModel::verify,
            onRecover = caregiversViewModel::recover,
            onPassed = passed@{ caregiverId ->
                // Relu à l'appel : une vérification finie juste après un départ (ON_STOP a fermé le
                // contrôle, la recomposition n'est pas encore passée) n'ouvre rien.
                if (gatedAction != action) return@passed
                gatedAction = null
                // Une sortie ratée (lanceur absent) ne doit pas laisser le mode ouvert.
                if (action != GatedAction.LeaveApp) viewModel.onCaregiverSignedIn(caregiverId)
                perform(action)
            },
            onClose = { gatedAction = null },
            preselectedCaregiverId = (action as? GatedAction.SignIn)?.caregiverId,
        )
    }
    if (isPeopleDialogOpen) {
        PeopleDialog(
            profiles = profilesState.profiles,
            openProfileId = profilesState.openProfileId,
            caregivers = caregiversState.caregivers,
            session = state.caregiverSession,
            onProfileChosen = { profileId ->
                isPeopleDialogOpen = false
                performOrGate(GatedAction.SwitchProfile(profileId))
            },
            onCaregiverChosen = { caregiverId ->
                isPeopleDialogOpen = false
                gatedAction = GatedAction.SignIn(caregiverId)
            },
            onSignInByCalculation = {
                isPeopleDialogOpen = false
                gatedAction = GatedAction.SignIn(caregiverId = null)
            },
            onSignOut = {
                isPeopleDialogOpen = false
                viewModel.onCaregiverSignedOut()
            },
            onClose = { isPeopleDialogOpen = false },
        )
    }
    CellEditorDialogs(state, viewModel)
    if (state.isVolumeLockedDialogOpen) {
        VolumeLockedDialog(
            onOpenSettings = {
                // Aucun écran ouvert : la modale reste, la marche à suivre y est écrite.
                if (openSoundSettings(context)) viewModel.onVolumeLockedDialogClose()
            },
            onClose = viewModel::onVolumeLockedDialogClose,
        )
    }
    if (isLostBoardsDialogOpen && state.hasLostBoards) {
        LostBoardsDialog(
            // Hors du mode accompagnant, derrière le contrôle : c'est souvent la personne elle-même qui ouvre la modale.
            onAcknowledge = {
                isLostBoardsDialogOpen = false
                performOrGate(GatedAction.AcknowledgeLostBoards)
            },
            onRestore = {
                isLostBoardsDialogOpen = false
                performOrGate(GatedAction.OpenSettings)
            },
            onClose = { isLostBoardsDialogOpen = false },
        )
    }
    BackupDialogs(
        isSettingsOpen = state.isSettingsOpen,
        state = backupState,
        onChooseRecovery = backupViewModel::onRecoveryChosen,
        onCancelRecoveryChoice = backupViewModel::onCancelRecoveryChoice,
        onConfirmRestore = backupViewModel::onConfirmRestore,
        onCancelRestore = backupViewModel::onCancelRestore,
    )
    // La voix revenue referme la modale pour de bon : une panne suivante ne doit pas la rouvrir
    // seule. Une relance en cours (Initializing, par exemple à la rotation) la masque sans la fermer.
    val isSpeechReady = state.speechStatus == SpeechStatus.Ready
    LaunchedEffect(isSpeechReady) {
        if (isSpeechReady) isSpeechDialogOpen = false
    }
    if (isSpeechDialogOpen && state.speechStatus.needsAttention) {
        SpeechUnavailableDialog(
            status = state.speechStatus,
            onRetry = {
                isSpeechDialogOpen = false
                viewModel.recoverSpeech()
            },
            onOpenSettings = {
                // Aucun écran ouvert : la modale reste, avec la marche à suivre à la main.
                areSettingsUnreachable = !openSpeechSettings(context)
                if (!areSettingsUnreachable) isSpeechDialogOpen = false
            },
            areSettingsUnreachable = areSettingsUnreachable,
            onClose = { isSpeechDialogOpen = false },
        )
    }
}

/** Les Réglages, ouverts en mode accompagnant, avec les actions de leurs pages. */
@Composable
private fun BoardSettingsDialog(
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

/** Éditeur de case et recherche de picto, avec l'appareil photo et la galerie qu'ils ouvrent. */
@Composable
private fun CellEditorDialogs(state: BoardUiState, viewModel: BoardViewModel) {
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
private fun NewScreenFromBarDialog(state: BoardUiState, onCreate: (String, BoardSize) -> Unit, onClose: () -> Unit) {
    LaunchedEffect(state.isCaregiverMode) { if (!state.isCaregiverMode) onClose() }
    if (!state.isCaregiverMode) return
    ScreenDialog(
        target = ScreenDialogTarget.New(state.newScreenSize),
        onSave = { name, size ->
            onClose()
            onCreate(name, size ?: state.newScreenSize)
        },
        onClose = onClose,
    )
}

/** The edit banner's pencil: the open screen's name and size. Closed with editing, never left over the child's grid. */
@Composable
private fun EditScreenFromBannerDialog(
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
private fun BackupDialogs(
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

/** The bottom bar's menus: one open at a time. */
private enum class BarMenuKind { Adult, Apps }

@Composable
fun BoardScreen(
    state: BoardUiState,
    actions: BoardActions,
    modifier: Modifier = Modifier,
    /** Le prénom de l'utilisateur ouvert, `null` tant qu'il n'est pas lu. */
    profileName: String? = null,
    /** Who opened the caregiver mode, `null` by the calculation (see [BoardAdultBar]). */
    caregiverName: String? = null,
    isLeaveGated: Boolean = true,
    /** Écran partagé ou fenêtre : Android n'y masque pas la barre de navigation. */
    isInMultiWindow: Boolean = false,
    keyboardLayout: KeyboardLayout = KeyboardLayout.DEFAULT,
    /** The open user's apps and their time for the day. */
    appsState: AppsUiState = AppsUiState(),
) {
    val hasApps = appsState.apps.isNotEmpty()
    val hasAppsButton = isAppsButtonShown(state.isEditing, isBoardLoaded = state.board != null, hasApps = hasApps)
    // One menu at a time: opening one closes the other.
    var openMenu by rememberSaveable { mutableStateOf<BarMenuKind?>(null) }
    // The sentences already said, opened from the sentence line: never with a bar menu.
    var isHistoryOpen by rememberSaveable { mutableStateOf(false) }
    val isMenuOpen = openMenu != null
    val closeMenus = {
        openMenu = null
        isHistoryOpen = false
    }
    // Composed after the route's handlers, so it goes first: back closes the menu before leaving a folder.
    BackHandler(enabled = isMenuOpen || isHistoryOpen, onBack = closeMenus)
    // Editing replaces the sentence line: no list left open over the edit banner.
    LaunchedEffect(state.isEditing) { if (state.isEditing) isHistoryOpen = false }
    // Remembered: wrappers made anew at each composition would recompose the top bar at each word touched.
    val closing = remember(actions) {
        fun closingHistory(action: () -> Unit): () -> Unit = {
            isHistoryOpen = false
            action()
        }
        actions.copy(
            onBack = closingHistory(actions.onBack),
            onHome = closingHistory(actions.onHome),
            onSpeechAlertClick = closingHistory(actions.onSpeechAlertClick),
            onMutedAlertClick = closingHistory(actions.onMutedAlertClick),
            onLostBoardsAlertClick = closingHistory(actions.onLostBoardsAlertClick),
            onStartEditing = closingHistory(actions.onStartEditing),
            onAskQuestion = closingHistory(actions.onAskQuestion),
            onDeleteLastWord = closingHistory(actions.onDeleteLastWord),
            onClearMessage = closingHistory(actions.onClearMessage),
        )
    }
    // The list emptied in the Settings, or editing started: no empty menu left open.
    LaunchedEffect(hasAppsButton) { if (!hasAppsButton && openMenu == BarMenuKind.Apps) openMenu = null }
    val activity = LocalActivity.current
    // An app launched closes its menu this way too; a failed launch leaves it open.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) closeMenus()
    }
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Barre d'état, barre de titre d'une fenêtre libre et encoche seulement. Ni le clavier (édition, MVP-3) ni la barre de navigation,
        // masquée mais qui revient par-dessus (glissement, modale), ne doivent rétrécir la grille.
        // En écran partagé ou en fenêtre, Android ne la masque pas : elle couvrirait la barre des
        // adultes, sa place est réservée.
        val navigationInsets = if (isInMultiWindow) WindowInsets.navigationBars else WindowInsets(0)
        val insets = WindowInsets.statusBars.union(WindowInsets.captionBar).union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        Column(modifier = Modifier.windowInsetsPadding(insets.union(navigationInsets))) {
            Box(modifier = Modifier.weight(1f)) {
                Column(modifier = Modifier.fillMaxSize().then(if (isMenuOpen) CoveredByBarMenu else Modifier)) {
                    BoardTopBar(
                        canGoBack = state.canGoBack,
                        speechStatus = state.speechStatus,
                        hasLostBoards = state.hasLostBoards,
                        isMuted = state.isMuted,
                        onBack = closing.onBack,
                        onHome = closing.onHome,
                        onSpeechAlertClick = closing.onSpeechAlertClick,
                        onMutedAlertClick = closing.onMutedAlertClick,
                        onLostBoardsAlertClick = closing.onLostBoardsAlertClick,
                        onStartEditing = closing.onStartEditing.takeIf { state.isCaregiverMode && !state.isEditing && state.board != null },
                    ) { hasQuestionButton ->
                        if (state.isEditing) {
                            EditBanner(
                                onDone = actions.onStopEditing,
                                onEditFolder = actions.onEditFolder,
                                folderName = state.board?.takeIf { it.canGoBack }?.name,
                                onEditScreen = actions.onEditScreen,
                                screenName = state.board?.takeIf { !it.canGoBack }?.name,
                                hasMoveFailed = state.hasMoveFailed,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            MessageBar(
                                words = state.message,
                                onSpeak = actions.onSpeakMessage,
                                isHistoryOpen = isHistoryOpen,
                                onToggleHistory = {
                                    openMenu = null
                                    isHistoryOpen = !isHistoryOpen
                                },
                                onAskQuestion = closing.onAskQuestion,
                                hasQuestionButton = hasQuestionButton,
                                onDeleteLastWord = closing.onDeleteLastWord,
                                onClear = closing.onClearMessage,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        BoardContent(state, actions, keyboardLayout, Modifier.fillMaxSize().then(if (isHistoryOpen) CoveredByBarMenu else Modifier))
                        if (isHistoryOpen) {
                            // Under the top bar only: the sentence line stays there to close it, and so does any touch beside the list.
                            BarMenuScrim(Modifier.matchParentSize(), onTouched = { isHistoryOpen = false })
                            SentenceHistoryMenu(
                                sentences = state.sentenceHistory,
                                onChosen = { sentenceId ->
                                    isHistoryOpen = false
                                    actions.onHistorySentenceChosen(sentenceId)
                                },
                                onRemoved = actions.onHistorySentenceRemoved,
                                modifier = Modifier.align(Alignment.TopStart),
                            )
                        }
                    }
                }
                if (isMenuOpen) BarMenuScrim(Modifier.matchParentSize())
                if (openMenu == BarMenuKind.Apps && hasAppsButton) {
                    AppsMenu(
                        state = appsState,
                        onAppClick = actions.onAppClick,
                        modifier = Modifier.align(Alignment.BottomStart).testTag(APPS_MENU_TEST_TAG),
                    )
                }
                if (openMenu == BarMenuKind.Adult) {
                    AdultMenu(
                        isLeaveGated = isLeaveGated,
                        onSettingsClick = {
                            closeMenus()
                            actions.onSettingsClick()
                        },
                        onLeaveClick = {
                            closeMenus()
                            actions.onLeaveClick()
                        },
                        modifier = Modifier.align(Alignment.BottomEnd),
                    )
                }
            }
            // Toujours là, même pendant le chargement : les Réglages restent atteignables. Les écrans y
            // arrivent avec la grille, dans une barre d'épaisseur fixe : la grille ne bouge pas.
            val board = state.board
            BoardAdultBar(
                profileName = profileName,
                isCaregiverMode = state.isCaregiverMode,
                caregiverName = caregiverName,
                onProfileClick = {
                    closeMenus()
                    actions.onProfileClick()
                },
                boardPath = board?.path ?: persistentListOf(),
                isAdultMenuOpen = openMenu == BarMenuKind.Adult,
                onMoreClick = {
                    isHistoryOpen = false
                    openMenu = if (openMenu == BarMenuKind.Adult) null else BarMenuKind.Adult
                },
                screens = board?.screens ?: persistentListOf(),
                selectedScreenId = board?.rootId,
                onScreenChosen = { screenId ->
                    closeMenus()
                    actions.onScreenChosen(screenId)
                },
                onAddScreen = if (state.isCaregiverMode && board != null && board.screens.size < MAX_SCREENS) {
                    {
                        closeMenus()
                        actions.onAddScreen()
                    }
                } else {
                    null
                },
                // Not while loading either: the first board would close it at once.
                onKeyboardClick = if (state.isEditing || board == null) {
                    null
                } else {
                    {
                        closeMenus()
                        actions.onKeyboardClick()
                    }
                },
                isKeyboardOpen = state.isKeyboardOpen,
                hasApps = hasApps,
                onAppsClick = if (hasAppsButton) {
                    {
                        if (openMenu == BarMenuKind.Apps) {
                            closeMenus()
                        } else {
                            actions.onAppsMenuOpened()
                            isHistoryOpen = false
                            openMenu = BarMenuKind.Apps
                        }
                    }
                } else {
                    null
                },
                isAppsMenuOpen = openMenu == BarMenuKind.Apps,
            )
        }
    }
}

/** What fills the room under the top bar: loading, keyboard, a verb's forms page, or the grid. */
@Composable
private fun BoardContent(state: BoardUiState, actions: BoardActions, keyboardLayout: KeyboardLayout, modifier: Modifier) {
    val board = state.board
    val verbForms = state.verbForms
    val keyboard = state.keyboard
    if (board == null) {
        val loadingDescription = stringResource(R.string.board_loading)
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = loadingDescription })
        }
    } else if (keyboard != null) {
        val pageTitle = stringResource(R.string.keyboard_page_title)
        KeyboardPage(
            input = keyboard,
            layout = keyboardLayout,
            onInput = actions.onKeyboardInput,
            onSwitchLayout = { actions.onSwitchKeyboardLayout(keyboardLayout) },
            onWord = actions.onTypedWord,
            modifier = modifier
                .testTag(KEYBOARD_TEST_TAG)
                .semantics { paneTitle = pageTitle },
        )
    } else if (verbForms != null) {
        val pageTitle = stringResource(R.string.conjugation_page_title, verbForms.forms.infinitive)
        VerbFormsGrid(
            page = verbForms,
            onFormClick = actions.onVerbFormClick,
            modifier = modifier
                .testTag(VERB_FORMS_TEST_TAG)
                .semantics { paneTitle = pageTitle },
        )
    } else {
        CommunicationGrid(
            grid = board.grid,
            onCellClick = actions.onCellClick,
            isEditing = state.isEditing,
            onEmptySlotClick = actions.onEmptySlotClick,
            onCellLongClick = actions.onCellLongClick,
            onCellMoved = actions.onCellMoved,
            // Nom de la grille, non affiché : porté en titre de volet pour TalkBack.
            modifier = modifier.semantics { paneTitle = board.name },
        )
    }
}

/** Réglages du son, sinon réglages généraux. Faux quand aucun écran n'a pu s'ouvrir. */
private fun openSoundSettings(context: Context): Boolean = openFirstSettings(context, listOf(Settings.ACTION_SOUND_SETTINGS, Settings.ACTION_SETTINGS))

/**
 * Réglages de synthèse vocale, sinon installation de voix (action publique), sinon réglages
 * généraux. Pas de `resolveActivity` : il exigerait de déclarer chaque action dans `<queries>`.
 * Faux quand aucun écran n'a pu s'ouvrir.
 */
private fun openSpeechSettings(context: Context): Boolean =
    openFirstSettings(context, listOf(TTS_SETTINGS_ACTION, TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA, Settings.ACTION_SETTINGS))

/** Ouvre le premier écran de [actions] qui existe. Faux quand aucun n'a pu s'ouvrir. */
private fun openFirstSettings(context: Context, actions: List<String>): Boolean {
    for (action in actions) {
        try {
            context.startActivity(Intent(action))
            return true
        } catch (exception: ActivityNotFoundException) {
            Log.w(TAG, "No activity for $action", exception)
        } catch (exception: SecurityException) {
            // Activité de réglages non exportée chez certains constructeurs : on passe à la suivante.
            Log.w(TAG, "Activity for $action is not reachable", exception)
        }
    }
    Log.e(TAG, "No settings screen could be opened")
    return false
}

@Preview(showSystemUi = true)
@Composable
private fun BoardScreenPreview() {
    val cells = listOf(
        Cell(id = 1, row = 0, column = 0, label = "je", linkedBoardId = null),
        Cell(id = 2, row = 0, column = 1, label = "veux", linkedBoardId = null),
        Cell(id = 3, row = 1, column = 2, label = "Manger", linkedBoardId = 2),
    )
    PapotonsTheme {
        BoardScreen(
            state = BoardUiState(
                board = DisplayedBoard(id = 1, name = "Accueil", grid = layoutGrid(2, 3, cells), canGoBack = false),
                message = persistentListOf(SentenceToken("je", persistentListOf()), SentenceToken("veux", persistentListOf())),
                speechStatus = SpeechStatus.LanguageMissing,
            ),
            actions = BoardActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {}),
        )
    }
}
