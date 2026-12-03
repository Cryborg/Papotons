package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.layoutGrid
import com.wobblebot.papotons.grammar.GrammaticalPerson
import com.wobblebot.papotons.grammar.SentenceToken
import com.wobblebot.papotons.grammar.Tense
import com.wobblebot.papotons.grammar.VerbForms
import com.wobblebot.papotons.grammar.VerbFormsGrid
import com.wobblebot.papotons.grammar.VerbFormsPage
import com.wobblebot.papotons.keyboard.KeyboardInput
import com.wobblebot.papotons.keyboard.KeyboardLayout
import com.wobblebot.papotons.keyboard.KeyboardPage
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PAGE_TAG = "page"
private const val LIGHT_LUMINANCE = 0.5f
private const val DARK_INK_LUMINANCE = 0.2f

// Leaves out the outline, dark in both schemes: only the label is left to be dark.
private const val INNER_MARGIN = 0.15f
private val PAGE_SAMPLE_HEIGHT = 40.dp
private val MESSAGE_BAR_HEIGHT = 80.dp

/**
 * In dark, what carries a pictogram stays light on the dark page. Removing the `LightCellColors`
 * wrapper of one of these sites turns its background dark, or its label light on a fixed pastel
 * background, and the test fails.
 */
@RunWith(AndroidJUnit4::class)
class DarkThemeCellsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun SemanticsNodeInteraction.meanLuminance(): Float {
        val pixels = captureToImage().toPixelMap()
        var sum = 0f
        for (x in 0 until pixels.width) for (y in 0 until pixels.height) sum += pixels[x, y].luminance()
        return sum / (pixels.width * pixels.height)
    }

    private fun SemanticsNodeInteraction.darkestInnerLuminance(): Float {
        val pixels = captureToImage().toPixelMap()
        val xs = (pixels.width * INNER_MARGIN).toInt() until (pixels.width * (1 - INNER_MARGIN)).toInt()
        val ys = (pixels.height * INNER_MARGIN).toInt() until (pixels.height * (1 - INNER_MARGIN)).toInt()
        return xs.minOf { x -> ys.minOf { y -> pixels[x, y].luminance() } }
    }

    private fun assertLight(name: String, node: SemanticsNodeInteraction) {
        val luminance = node.meanLuminance()
        assertTrue("$name: $luminance", luminance > LIGHT_LUMINANCE)
    }

    /** A light background whose background colour is fixed still needs the dark label of the light scheme. */
    private fun assertLightWithDarkLabel(name: String, node: SemanticsNodeInteraction) {
        assertLight(name, node)
        val darkest = node.darkestInnerLuminance()
        assertTrue("$name label: $darkest", darkest < DARK_INK_LUMINANCE)
    }

    @Test
    fun theCellsTheFreeSlotsTheSentenceAndTheKeysStayLightOnTheDarkPage() {
        composeRule.setContent {
            PapotonsTheme(isDark = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Spacer(modifier = Modifier.fillMaxWidth().height(PAGE_SAMPLE_HEIGHT).testTag(PAGE_TAG))
                        MessageBar(
                            persistentListOf(),
                            onSpeak = {},
                            isHistoryOpen = false,
                            onToggleHistory = {},
                            onAskQuestion = {},
                            hasQuestionButton = true,
                            onDeleteLastWord = {},
                            onClear = {},
                            modifier = Modifier.height(MESSAGE_BAR_HEIGHT),
                        )
                        // A word without category: its background comes from the scheme.
                        CommunicationGrid(
                            grid = layoutGrid(1, 2, listOf(Cell(id = 1, row = 0, column = 0, label = "je", linkedBoardId = null))),
                            onCellClick = {},
                            isEditing = true,
                            modifier = Modifier.weight(1f),
                        )
                        KeyboardPage(KeyboardInput(), KeyboardLayout.AZERTY, onInput = {}, onSwitchLayout = {}, onWord = {}, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        val page = composeRule.onNodeWithTag(PAGE_TAG).meanLuminance()
        assertTrue("page: $page", page < LIGHT_LUMINANCE)
        assertLightWithDarkLabel("cell", composeRule.onNodeWithText("je"))
        assertLight("free slot", composeRule.onNodeWithContentDescription(context.getString(R.string.edit_add_cell_description, 1, 2)))
        assertLight("sentence", composeRule.onNodeWithContentDescription(context.getString(R.string.message_hint)))
        assertLight("key", composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_switch_to_alphabetical_description)))
    }

    @Test
    fun theFormsOfAVerbStayLightOnTheDarkPage() {
        val forms = VerbForms("aimer", List(Tense.entries.size * GrammaticalPerson.entries.size) { "aime" }.toPersistentList())
        composeRule.setContent {
            PapotonsTheme(isDark = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    VerbFormsGrid(VerbFormsPage(Cell(id = 1, row = 0, column = 0, label = "aimer", linkedBoardId = null), forms), onFormClick = {})
                }
            }
        }

        assertLightWithDarkLabel("form", composeRule.onNodeWithContentDescription(context.getString(R.string.conjugation_infinitive_description, "aimer")))
    }

    @Test
    fun theSentencesAlreadySaidStayLightOnTheDarkPage() {
        val sentence = SaidSentence(1, persistentListOf(SentenceToken("je", persistentListOf()), SentenceToken("veux", persistentListOf())))
        composeRule.setContent {
            PapotonsTheme(isDark = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    SentenceHistoryMenu(persistentListOf(sentence), onChosen = {}, onRemoved = {})
                }
            }
        }

        assertLightWithDarkLabel("sentence already said", composeRule.onNode(hasClickAction() and hasContentDescription("je veux")))
    }
}
