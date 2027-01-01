package com.wobblebot.papotons.ui.board

import com.wobblebot.papotons.apps.AppsViewModel
import com.wobblebot.papotons.backup.rememberBackupActions
import com.wobblebot.papotons.backup.BackupViewModel
import com.wobblebot.papotons.caregiver.AdultGateDialog
import com.wobblebot.papotons.caregiver.CaregiversViewModel
import com.wobblebot.papotons.keyboard.KeyboardViewModel
import com.wobblebot.papotons.speech.SpeechUnavailableDialog
import com.wobblebot.papotons.speech.VolumeLockedDialog
import com.wobblebot.papotons.update.UpdateStatus
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.MultiWindowModeChangedInfo
import androidx.core.app.OnMultiWindowModeChangedProvider
import androidx.core.util.Consumer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.wobblebot.papotons.R
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.ui.settings.PreferencesResetViewModel
import com.wobblebot.papotons.ui.settings.ProfileFailure
import com.wobblebot.papotons.ui.settings.ProfilesViewModel
import com.wobblebot.papotons.ui.settings.CREATION_FAILURES
import com.wobblebot.papotons.ui.settings.EDIT_FAILURES
import com.wobblebot.papotons.ui.settings.ScreensViewModel
import com.wobblebot.papotons.ui.settings.message
import com.wobblebot.papotons.ui.settings.SettingsPage
import com.wobblebot.papotons.ui.settings.openProfile
import com.wobblebot.papotons.ui.settings.openProfileName

private const val TAG = "BoardRoute"

/** Réglages de synthèse vocale d'Android : action non publique, d'où les replis. */
private const val TTS_SETTINGS_ACTION = "com.android.settings.TTS_SETTINGS"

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
        // L'appli photo, le sélecteur de document, le réglage de superposition, le dialogue d'impression,
        // le sélecteur de partage et les réglages de la voix ou du son font passer par ON_STOP sans que
        // l'adulte soit parti.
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
                if (openSoundSettings(context)) {
                    viewModel.onOtherAppOpened()
                    viewModel.onVolumeLockedDialogClose()
                }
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
                if (!areSettingsUnreachable) {
                    viewModel.onOtherAppOpened()
                    isSpeechDialogOpen = false
                }
            },
            areSettingsUnreachable = areSettingsUnreachable,
            onClose = { isSpeechDialogOpen = false },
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
