package com.wobblebot.papotons.caregiver

import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Le câblage du contrôle, sans fichier ni Hilt : des accompagnants donnés, des réponses factices. */
@RunWith(AndroidJUnit4::class)
class AdultGateDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun string(id: Int, vararg args: Any) = context.getString(id, *args)

    // Ids asymétriques : un « premier de la liste » ou une inversion se voit.
    private val marie = Caregiver(7, "Marie", codeResetAtMs = null)
    private val paul = Caregiver(3, "Paul", codeResetAtMs = null)

    private val verified = mutableListOf<Pair<Long, String>>()
    private val recovered = mutableListOf<Pair<Long, String>>()
    private var passedCount = 0
    private val passedCaregivers = mutableListOf<Long?>()
    private var closedCount = 0

    private fun show(caregivers: List<Caregiver>?, isRightCode: Boolean = true, canWriteRecovered: Boolean = true, preselectedId: Long? = null) {
        composeRule.setContent {
            PapotonsTheme {
                AdultGateDialog(
                    state = CaregiversUiState(caregivers?.let { persistentListOf(*it.toTypedArray()) }),
                    onVerify = { id, code -> verified += id to code; isRightCode },
                    onRecover = { id, code -> recovered += id to code; canWriteRecovered },
                    onPassed = {
                        passedCount++
                        passedCaregivers += it
                    },
                    onClose = { closedCount++ },
                    preselectedCaregiverId = preselectedId,
                )
            }
        }
    }

    private fun typeCode(code: String) =
        composeRule.onNodeWithText(string(R.string.caregiver_code)).performTextInput(code)

    private fun confirm() = composeRule.onNodeWithText(string(R.string.caregiver_gate_confirm)).performClick()

    /** La question de secours affichée, et sa bonne réponse. */
    private fun recoveryAnswer(): Int {
        val node = composeRule.onNodeWithText(" × ", substring = true).fetchSemanticsNode()
        val text = node.config.getOrElseNullable(SemanticsProperties.Text) { null }.orEmpty().joinToString { it.text }
        val (first, second) = checkNotNull(Regex("""(\d+) × (\d+)""").find(text)).destructured
        return first.toInt() * second.toInt()
    }

    private fun goToNewCode() {
        composeRule.onNodeWithText(string(R.string.caregiver_gate_forgotten)).performClick()
        composeRule.onNodeWithText(string(R.string.caregiver_recovery_answer)).performTextInput("${recoveryAnswer()}")
        confirm()
    }

    @Test
    fun withoutCaregiverTheParentalQuestionComesBack() {
        show(emptyList())

        composeRule.onNodeWithText(string(R.string.parental_gate_title)).assertExists()
        composeRule.onNodeWithText(string(R.string.caregiver_gate_title)).assertDoesNotExist()
    }

    /** Opened by the calculation, the mode names nobody: the route reads `null` as "no caregiver". */
    @Test
    fun theRightCalculationPassesWithoutACaregiver() {
        show(emptyList())
        val question = composeRule.onNodeWithText(" + ", substring = true).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
        val (first, second) = checkNotNull(Regex("""(\d+) \+ (\d+)""").find(question)).destructured

        composeRule.onNodeWithText(string(R.string.parental_gate_answer)).performTextInput("${first.toInt() + second.toInt()}")
        composeRule.onNodeWithText(string(R.string.parental_gate_confirm)).performClick()

        composeRule.waitUntil { passedCount == 1 }
        assertEquals(listOf<Long?>(null), passedCaregivers)
        assertTrue(verified.isEmpty())
    }

    @Test
    fun nothingShowsWhileTheCaregiversAreUnknown() {
        show(null)

        composeRule.onNodeWithText(string(R.string.parental_gate_title)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.caregiver_gate_title)).assertDoesNotExist()
    }

    @Test
    fun withSeveralCaregiversNobodyIsChosenForThem() {
        show(listOf(marie, paul))
        typeCode("Lune 7!")

        composeRule.onNodeWithText(string(R.string.caregiver_gate_confirm)).assertIsNotEnabled()
        composeRule.onNodeWithText(string(R.string.caregiver_gate_forgotten)).assertIsNotEnabled()
        composeRule.onNodeWithText("Paul").performClick()
        composeRule.onNodeWithText(string(R.string.caregiver_gate_confirm)).assertIsEnabled()
        confirm()

        composeRule.waitUntil { passedCount == 1 }
        assertEquals(listOf(paul.id to "Lune 7!"), verified)
        assertEquals(listOf<Long?>(paul.id), passedCaregivers)
    }

    /** Le clavier cacherait les noms tant que personne n'est choisi, puis le code se tape sans toucher le champ. */
    @Test
    fun choosingACaregiverMovesTheFocusToTheCode() {
        show(listOf(marie, paul))
        composeRule.onNodeWithText(string(R.string.caregiver_code)).assertIsNotFocused()

        composeRule.onNodeWithText("Marie").performClick()

        composeRule.onNodeWithText(string(R.string.caregiver_code)).assertIsFocused()
    }

    /** Touché dans la liste des personnes : son code seul, sans la liste, le champ prêt à la saisie. */
    @Test
    fun aCaregiverChosenInThePeopleListIsTheOnlyOneAsked() {
        show(listOf(marie, paul), preselectedId = paul.id)

        composeRule.onNodeWithText(string(R.string.caregiver_gate_title_named, "Paul")).assertExists()
        composeRule.onNodeWithText("Marie").assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.caregiver_code)).assertIsFocused()
        typeCode("Lune 7!")
        confirm()

        composeRule.waitUntil { passedCount == 1 }
        assertEquals(listOf(paul.id to "Lune 7!"), verified)
        assertEquals(listOf<Long?>(paul.id), passedCaregivers)
    }

    /** Rien n'aide à deviner : ni la longueur dans un texte, ni « Valider » qui attendrait un nombre de caractères. */
    @Test
    fun theGateNeverTellsTheLengthOfTheCode() {
        show(listOf(marie))
        val tellsALength = SemanticsMatcher("text with a digit or « caractère »") { node ->
            val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                listOfNotNull(node.config.getOrNull(SemanticsProperties.EditableText)?.text)
            texts.any { text -> text.any(Char::isDigit) || text.contains("caractère") }
        }

        composeRule.onAllNodes(tellsALength, useUnmergedTree = true).assertCountEquals(0)
        typeCode("  ")
        composeRule.onNodeWithText(string(R.string.caregiver_gate_confirm)).assertIsNotEnabled()
        typeCode("a")
        composeRule.onNodeWithText(string(R.string.caregiver_gate_confirm)).assertIsEnabled()
    }

    /** Affiché, le code n'est plus un mot de passe pour TalkBack : il l'épelle. */
    @Test
    fun theEyeShowsTheCodeToTalkBackToo() {
        show(listOf(marie))
        typeCode("Lune 7!")
        val passwordFields = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)
        composeRule.onAllNodes(passwordFields, useUnmergedTree = true).assertCountEquals(1)

        composeRule.onNodeWithContentDescription(string(R.string.caregiver_code_show)).performClick()

        composeRule.onAllNodes(passwordFields, useUnmergedTree = true).assertCountEquals(0)
        // Recréé par l'œil, le champ garde le focus et le curseur au bout : la suite du code s'ajoute à la fin.
        composeRule.onNode(hasSetTextAction()).assertIsFocused().performTextInput("x")
        composeRule.onNodeWithText("Lune 7!x").assertExists()

        composeRule.onNodeWithContentDescription(string(R.string.caregiver_code_hide)).performClick()

        composeRule.onAllNodes(passwordFields, useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNode(hasSetTextAction()).assertIsFocused()
    }

    /** Un code enregistré par l'autoremplissage d'Android serait suggéré à l'enfant. */
    @Test
    fun theCodeFieldsAreLeftOutOfAutofill() {
        show(listOf(marie))
        assertCodeFieldsLeftOutOfAutofill(expectedCount = 1)

        goToNewCode()
        assertCodeFieldsLeftOutOfAutofill(expectedCount = 2)
    }

    private fun assertCodeFieldsLeftOutOfAutofill(expectedCount: Int) {
        val secretFields = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertEquals(expectedCount, secretFields.size)
        for (field in secretFields) assertEquals(ContentDataType.None, field.config.getOrNull(SemanticsProperties.ContentDataType))
    }

    @Test
    fun aWrongCodeClosesWithoutPassing() {
        show(listOf(marie), isRightCode = false)
        typeCode("0000")
        confirm()

        composeRule.waitUntil { closedCount == 1 }
        assertEquals(0, passedCount)
    }

    @Test
    fun aWrongRecoveryAnswerClosesWithoutChangingAnyCode() {
        show(listOf(marie))
        composeRule.onNodeWithText(string(R.string.caregiver_gate_forgotten)).performClick()
        composeRule.onNodeWithText(string(R.string.caregiver_recovery_answer)).performTextInput("${recoveryAnswer() + 1}")
        confirm()

        assertEquals(1, closedCount)
        assertEquals(0, passedCount)
        assertTrue(recovered.isEmpty())
    }

    /** Le code remis est celui de l'accompagnant choisi, jamais du premier de la liste. */
    @Test
    fun aRecoveredCodeGoesToTheChosenCaregiver() {
        show(listOf(marie, paul))
        composeRule.onNodeWithText("Paul").performClick()
        goToNewCode()
        composeRule.onNodeWithText(string(R.string.caregiver_code)).performTextInput("1357")
        composeRule.onNodeWithText(string(R.string.caregiver_code_again)).performTextInput("1357")
        confirm()

        composeRule.waitUntil { passedCount == 1 }
        assertEquals(listOf(paul.id to "1357"), recovered)
    }

    /** L'adulte a répondu : un disque plein ne doit pas le laisser dehors. */
    @Test
    fun aRecoveredCodeOpensEvenWhenItCannotBeWritten() {
        show(listOf(marie), canWriteRecovered = false)
        goToNewCode()
        composeRule.onNodeWithText(string(R.string.caregiver_code)).performTextInput("1357")
        composeRule.onNodeWithText(string(R.string.caregiver_code_again)).performTextInput("1357")
        confirm()

        composeRule.waitUntil { passedCount == 1 }
        assertEquals(listOf(marie.id to "1357"), recovered)
        assertEquals(0, closedCount)
    }
}
