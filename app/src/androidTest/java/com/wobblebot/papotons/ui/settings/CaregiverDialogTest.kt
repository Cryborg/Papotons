package com.wobblebot.papotons.ui.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.caregiver.CAREGIVER_CODE_MAX_LENGTH
import com.wobblebot.papotons.data.caregiver.CAREGIVER_CODE_MIN_LENGTH
import com.wobblebot.papotons.domain.Caregiver
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Ce que la modale d'un accompagnant enregistre : le code reste quand ses deux champs restent vides. */
@RunWith(AndroidJUnit4::class)
class CaregiverDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun string(id: Int, vararg args: Any) = context.getString(id, *args)

    private val marie = Caregiver(7, "Marie", codeResetAtMs = null)
    private val saved = mutableListOf<Pair<String, String?>>()

    private fun show(caregiver: Caregiver?) {
        composeRule.setContent {
            PapotonsTheme {
                CaregiverDialog(caregiver, isLast = false, onSave = { name, code -> saved += name to code }, onDelete = {}, onClose = {})
            }
        }
    }

    private fun type(label: Int, text: String) = composeRule.onNodeWithText(string(label)).performTextInput(text)

    private fun save() = composeRule.onNodeWithText(string(R.string.caregiver_save)).performClick()

    @Test
    fun blankCodeFieldsKeepTheCode() {
        show(marie)
        type(R.string.caregiver_new_code, "  ")
        type(R.string.caregiver_code_again, " ")

        save()

        assertEquals(listOf("Marie" to null), saved)
    }

    @Test
    fun aNewCodeIsSavedAsTyped() {
        show(marie)
        type(R.string.caregiver_new_code, " Lune 7! ")
        type(R.string.caregiver_code_again, "Lune 7!")

        save()

        assertEquals(listOf<Pair<String, String?>>("Marie" to " Lune 7! "), saved)
    }

    @Test
    fun aCodeTypedOnceIsNotKept() {
        show(marie)
        type(R.string.caregiver_new_code, "abcd")

        save()

        composeRule.onNodeWithText(string(R.string.caregiver_code_mismatch)).assertExists()
        assertEquals(emptyList<Pair<String, String?>>(), saved)
    }

    @Test
    fun aNewCaregiverNeedsACode() {
        show(null)
        type(R.string.caregiver_name, "Paul")

        save()

        composeRule.onNodeWithText(string(R.string.caregiver_code_length, CAREGIVER_CODE_MIN_LENGTH, CAREGIVER_CODE_MAX_LENGTH)).assertExists()
        assertEquals(emptyList<Pair<String, String?>>(), saved)
    }
}
