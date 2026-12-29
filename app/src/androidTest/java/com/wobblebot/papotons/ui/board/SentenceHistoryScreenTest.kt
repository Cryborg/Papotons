package com.wobblebot.papotons.ui.board

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.layoutGrid
import com.wobblebot.papotons.grammar.SentenceToken
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The sentences already said on screen: the long press on the sentence line, the list under it, its crosses, and the focus. */
@RunWith(AndroidJUnit4::class)
class SentenceHistoryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val history = persistentListOf(said(1, "je", "veux"), said(2, "eau"), said(3, "maman"))
    private val homeState = BoardUiState(
        board = DisplayedBoard(id = 1, name = "Accueil", grid = layoutGrid(1, 1, listOf(Cell(id = 1, row = 0, column = 0, label = "chat", linkedBoardId = null))), canGoBack = false),
        speechStatus = SpeechStatus.Ready,
        sentenceHistory = history,
    )
    private val chosen = mutableListOf<Long>()
    private var spokenCount = 0
    private var cellClickCount = 0

    private fun said(id: Long, vararg words: String) = SaidSentence(id, words.map { SentenceToken(it, persistentListOf()) }.toImmutableList())

    /** [state] read at each composition: a test may change it, as the ViewModel would. */
    private fun show(state: () -> BoardUiState, onRemoved: (Long) -> Unit = {}) {
        val actions = BoardActions(
            onCellClick = { cellClickCount++ },
            onBack = {},
            onHome = {},
            onSpeakMessage = { spokenCount++ },
            onDeleteLastWord = {},
            onClearMessage = {},
            onSpeechAlertClick = {},
            onMutedAlertClick = {},
            onLostBoardsAlertClick = {},
            onSettingsClick = {},
            onEmptySlotClick = { _, _ -> },
            onStopEditing = {},
            onHistorySentenceChosen = { chosen += it },
            onHistorySentenceRemoved = onRemoved,
        )
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state(), actions = actions) } }
    }

    private fun show(state: BoardUiState) = show({ state })

    private fun line() = composeRule.onNodeWithContentDescription(context.getString(R.string.message_hint))

    private fun removeButton(text: String) = composeRule.onNodeWithContentDescription(context.getString(R.string.sentence_history_remove, text))

    private fun showRemovable() {
        var state by mutableStateOf(homeState)
        show({ state }) { removedId -> state = state.copy(sentenceHistory = state.sentenceHistory.filterNot { it.id == removedId }.toImmutableList()) }
    }

    private fun entry(text: String) = composeRule.onNode(hasClickAction() and hasContentDescription(text))

    /** A clickable takes the focus only out of touch mode, which a real key press leaves but the keys and touches of a test do not. */
    private fun useKeyboardMode() = instrumentation.setInTouchMode(false)

    /** The touch mode is the device's, not the activity's: left off, it would change the tests that follow. */
    @After
    fun backToTouchMode() = instrumentation.setInTouchMode(true)

    @Test
    fun aLongPressOnAnEmptyLineOpensTheSentencesAlreadySaid() {
        show(homeState)

        line().performTouchInput { longClick() }

        entry("je veux").assertIsDisplayed()
        entry("maman").assertIsDisplayed()
    }

    @Test
    fun anEmptyLineOffersOnlyTheHistoryToTalkBack() {
        show(homeState)

        line().assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        line().performSemanticsAction(SemanticsActions.OnLongClick)

        entry("eau").assertIsDisplayed()
    }

    /** A said sentence shows its words as the line does: as tall, so its pictograms are the same size. */
    @Test
    fun aSaidSentenceIsAsTallAsTheLine() {
        show(homeState)
        line().performTouchInput { longClick() }

        val lineHeight = line().fetchSemanticsNode().boundsInRoot.height
        assertTrue(entry("eau").fetchSemanticsNode().boundsInRoot.height >= lineHeight)
    }

    @Test
    fun aSentenceChosenGoesBackToTheLineAndTheListCloses() {
        show(homeState)
        line().performTouchInput { longClick() }

        entry("eau").performClick()

        assertEquals(listOf(2L), chosen)
        entry("eau").assertDoesNotExist()
    }

    @Test
    fun touchingTheLineClosesTheListWithoutSpeaking() {
        show(homeState.copy(message = persistentListOf(SentenceToken("chat", persistentListOf()))))
        composeRule.onNodeWithContentDescription("chat").performTouchInput { longClick() }

        composeRule.onNodeWithContentDescription("chat").performClick()

        entry("eau").assertDoesNotExist()
        assertEquals(0, spokenCount)
    }

    @Test
    fun afterACrossTheFocusMovesToTheNextSentence() {
        useKeyboardMode()
        showRemovable()
        line().performTouchInput { longClick() }

        removeButton("je veux").performClick()

        entry("je veux").assertDoesNotExist()
        entry("eau").assertIsFocused()
    }

    @Test
    fun afterTheLastSentenceIsRemovedTheFocusMovesToTheOneBefore() {
        useKeyboardMode()
        showRemovable()
        line().performTouchInput { longClick() }

        removeButton("maman").performClick()

        entry("eau").assertIsFocused()
    }

    @Test
    fun afterEverySentenceIsRemovedTheFocusIsOnTheEmptyNotice() {
        showRemovable()
        line().performTouchInput { longClick() }

        listOf("je veux", "eau", "maman").forEach { removeButton(it).performClick() }

        composeRule.onNodeWithText(context.getString(R.string.sentence_history_empty)).assertIsFocused()
    }

    /** The only cell fills the grid: without the scrim, this touch would say it. */
    @Test
    fun touchingBesideTheListClosesItWithoutTouchingTheGrid() {
        show(homeState)
        line().performTouchInput { longClick() }

        composeRule.onRoot().performTouchInput { click(percentOffset(0.5f, 0.8f)) }

        entry("eau").assertDoesNotExist()
        assertEquals(0, cellClickCount)
    }

    @Test
    fun backClosesTheListWithoutLeavingTheScreen() {
        show(homeState)
        line().performTouchInput { longClick() }

        Espresso.pressBack()

        entry("eau").assertDoesNotExist()
        line().assertIsDisplayed()
    }

    @Test
    fun clearingTheLineClosesTheList() {
        show(homeState.copy(message = persistentListOf(SentenceToken("chat", persistentListOf()))))
        composeRule.onNodeWithContentDescription("chat").performTouchInput { longClick() }

        composeRule.onNodeWithContentDescription(context.getString(R.string.message_clear)).performClick()

        entry("eau").assertDoesNotExist()
    }

    /** A keyboard or a switch set as keys reaches the line: Enter says the sentence, as a touch does. */
    @Test
    fun enterOnTheFocusedLineSaysTheSentence() {
        show(homeState.copy(message = persistentListOf(SentenceToken("chat", persistentListOf()))))
        val sentenceLine = composeRule.onNodeWithContentDescription("chat")

        sentenceLine.performSemanticsAction(SemanticsActions.RequestFocus)
        sentenceLine.performKeyInput { pressKey(Key.Enter) }

        assertEquals(1, spokenCount)
    }

    @Test
    fun anEmptyHistorySaysSoAndTakesTheFocus() {
        show(homeState.copy(sentenceHistory = persistentListOf()))

        line().performTouchInput { longClick() }

        composeRule.onNodeWithText(context.getString(R.string.sentence_history_empty)).assertIsDisplayed().assertIsFocused()
    }
}
