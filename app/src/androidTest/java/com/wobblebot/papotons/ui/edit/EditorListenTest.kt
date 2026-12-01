package com.wobblebot.papotons.ui.edit

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.AppLink
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.ui.board.CellEditorState
import com.wobblebot.papotons.ui.board.EditTarget
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** « Écouter » dans l'éditeur : ce que la case dira, sans rien enregistrer ; ce qui l'empêcherait d'être entendu se dit dessous. */
@RunWith(AndroidJUnit4::class)
class EditorListenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val heard = mutableListOf<String>()
    private val saved = mutableListOf<String>()

    private fun show(state: CellEditorState, status: SpeechStatus = SpeechStatus.Ready, isMuted: Boolean = false) = composeRule.setContent {
        PapotonsTheme {
            CellEditorDialog(
                state = state,
                onSave = { content, _ -> saved += content.label },
                onDelete = {},
                onSearchPictogram = {},
                onRemovePictogram = {},
                onFolderChosen = {},
                onTakePhoto = null,
                onChoosePhoto = {},
                onClose = {},
                apps = EditorApps(loadApps = { persistentListOf() }, canDrawOverlays = true, onAllowOverlay = {}),
                speech = EditorSpeech(status, isMuted, onListen = { heard += it }),
            )
        }
    }

    private fun newCell() = CellEditorState(EditTarget.NewCell(boardId = 1, row = 0, column = 0))

    private val announced = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite)

    private fun warnings() = listOf(R.string.editor_listen_unavailable, R.string.editor_listen_language_missing, R.string.editor_listen_muted)

    /** Seul [shown] est à l'écran, annoncé ; `null` : aucun. */
    private fun assertOnlyWarning(shown: Int?) {
        for (warning in warnings()) {
            val node = composeRule.onNodeWithText(context.getString(warning))
            if (warning == shown) node.assert(announced) else node.assertDoesNotExist()
        }
    }

    private fun listenButton() = composeRule.onNodeWithContentDescription(context.getString(R.string.editor_listen_description))

    @Test
    fun theButtonWaitsForTextThenSaysTheSpokenTextWithoutSaving() {
        show(newCell())
        listenButton().performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithText(context.getString(R.string.editor_label)).performTextReplacement("eau")
        listenButton().performScrollTo().assertIsEnabled().performClick()
        composeRule.onNodeWithText(context.getString(R.string.editor_spoken_text)).performTextReplacement("un verre d'eau")
        listenButton().performScrollTo().performClick()

        assertEquals(listOf("eau", "un verre d'eau"), heard)
        assertEquals(emptyList<String>(), saved)
        composeRule.onNodeWithText(context.getString(R.string.editor_new_title)).assertExists()
    }

    @Test
    fun theButtonIsAFullTarget() {
        show(newCell())

        listenButton().performScrollTo().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun aFolderHasNothingToListenTo() {
        show(CellEditorState(EditTarget.ExistingCell(boardId = 1, cell = Cell(id = 4, row = 0, column = 1, label = "Jeux", linkedBoardId = 2))))
        composeRule.onNodeWithText(context.getString(R.string.editor_edit_title)).assertExists()
        listenButton().assertDoesNotExist()
    }

    @Test
    fun aNewCellTurnedIntoAFolderHasNothingToListenTo() {
        show(newCell())
        listenButton().performScrollTo()

        composeRule.onNodeWithText(context.getString(R.string.editor_kind_folder)).performScrollTo().performClick()

        listenButton().assertDoesNotExist()
    }

    @Test
    fun anAppCellHasNothingToListenTo() {
        val app = Cell(id = 5, row = 0, column = 2, label = "Dessin", linkedBoardId = null, app = AppLink("org.example.drawing", minutes = 15))
        show(CellEditorState(EditTarget.ExistingCell(boardId = 1, cell = app)))
        composeRule.onNodeWithText(context.getString(R.string.editor_edit_title)).assertExists()
        listenButton().assertDoesNotExist()
    }

    @Test
    fun aWorkingVoiceSaysNothingUnderTheButton() {
        show(newCell())

        assertOnlyWarning(null)
    }

    @Test
    fun aStartingVoiceSaysNothingUnderTheButton() {
        show(newCell(), status = SpeechStatus.Initializing)

        assertOnlyWarning(null)
    }

    @Test
    fun aBrokenVoiceIsSaidBeforeAMutedSound() {
        show(newCell(), status = SpeechStatus.Unavailable, isMuted = true)

        assertOnlyWarning(R.string.editor_listen_unavailable)
    }

    @Test
    fun aMutedSoundIsSaidBeforeAMissingFrenchVoice() {
        show(newCell(), status = SpeechStatus.LanguageMissing, isMuted = true)

        assertOnlyWarning(R.string.editor_listen_muted)
    }

    @Test
    fun aMissingFrenchVoiceIsSaid() {
        show(newCell(), status = SpeechStatus.LanguageMissing)

        assertOnlyWarning(R.string.editor_listen_language_missing)
    }
}
