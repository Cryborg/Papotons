package com.wobblebot.papotons.ui.edit

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.ui.board.CellEditorState
import com.wobblebot.papotons.ui.board.EditTarget
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Le texte parlé enregistré par l'éditeur : une case Mot le garde, un dossier jamais. */
@RunWith(AndroidJUnit4::class)
class EditorSpokenTextTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val saved = mutableListOf<Pair<CellContent, Boolean>>()

    private fun showNewCell() = composeRule.setContent {
        PapotonsTheme {
            CellEditorDialog(
                state = CellEditorState(EditTarget.NewCell(boardId = 1, row = 0, column = 0)),
                onSave = { content, asFolder -> saved += content to asFolder },
                onDelete = {},
                onSearchPictogram = {},
                onRemovePictogram = {},
                onFolderChosen = {},
                onTakePhoto = null,
                onChoosePhoto = {},
                onClose = {},
                apps = EditorApps(loadApps = { persistentListOf() }, canDrawOverlays = true, onAllowOverlay = {}),
                speech = EditorSpeech(SpeechStatus.Ready, isMuted = false, onListen = {}),
            )
        }
    }

    private fun typeLabelAndSpokenText() {
        composeRule.onNodeWithText(context.getString(R.string.editor_label)).performTextReplacement("jeux")
        composeRule.onNodeWithText(context.getString(R.string.editor_spoken_text)).performScrollTo().performTextReplacement("on joue")
    }

    private fun save() = composeRule.onNodeWithText(context.getString(R.string.editor_save)).performScrollTo().performClick()

    @Test
    fun aWordKeepsItsSpokenText() {
        showNewCell()
        typeLabelAndSpokenText()

        save()

        assertEquals(listOf("on joue" to false), saved.map { (content, asFolder) -> content.spokenText to asFolder })
    }

    @Test
    fun aSpokenTextTypedBeforeTurningTheCellIntoAFolderIsNotKept() {
        showNewCell()
        typeLabelAndSpokenText()
        composeRule.onNodeWithText(context.getString(R.string.editor_kind_folder)).performScrollTo().performClick()

        save()

        assertEquals(listOf(null to true), saved.map { (content, asFolder) -> content.spokenText to asFolder })
    }
}
