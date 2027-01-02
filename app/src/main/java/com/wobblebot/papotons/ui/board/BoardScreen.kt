package com.wobblebot.papotons.ui.board

import com.wobblebot.papotons.apps.AppLink
import com.wobblebot.papotons.apps.AppsMenu
import com.wobblebot.papotons.apps.AppsUiState
import com.wobblebot.papotons.keyboard.KEYBOARD_TEST_TAG
import com.wobblebot.papotons.keyboard.KeyboardInput
import com.wobblebot.papotons.keyboard.KeyboardLayout
import com.wobblebot.papotons.keyboard.KeyboardPage
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.wobblebot.papotons.R
import com.wobblebot.papotons.apps.isAppsButtonShown
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.layoutGrid
import com.wobblebot.papotons.grammar.SentenceToken
import com.wobblebot.papotons.grammar.VERB_FORMS_TEST_TAG
import com.wobblebot.papotons.grammar.VerbFormsGrid
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.data.board.MAX_SCREENS
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf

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

/** The bottom bar's menus: one open at a time. */
private enum class BarMenuKind { Adult, Apps }

@OptIn(ExperimentalLayoutApi::class)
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
        // Hidden in a low window, the status bar comes back over the board too. Elsewhere its room is kept while it slides
        // back in: otherwise the cells glide down after a rotation to portrait.
        val isStatusBarHidden = childBarMetrics().isCompact && !isInMultiWindow
        val statusInsets = if (isStatusBarHidden) WindowInsets(0) else WindowInsets.statusBarsIgnoringVisibility
        val insets = statusInsets.union(WindowInsets.captionBar).union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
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
                        modifier = Modifier.align(Alignment.BottomStart),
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
