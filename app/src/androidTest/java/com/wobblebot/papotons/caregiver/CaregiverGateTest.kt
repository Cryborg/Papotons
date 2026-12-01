package com.wobblebot.papotons.caregiver

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wobblebot.papotons.MainActivity
import com.wobblebot.papotons.R
import com.wobblebot.papotons.ui.board.clickAdultMenuEntry
import com.wobblebot.papotons.ui.board.BoardViewModel
import com.wobblebot.papotons.ui.refusePinConfirmation
import com.wobblebot.papotons.ui.settings.ProfilesViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val SPLASH_TIMEOUT_MS = 10_000L
private const val STORE_TIMEOUT_MS = 5_000L
private const val CODE = "Lune 7!"
private const val OTHER_CHILD = "Zoé test"

/**
 * Dès qu'un accompagnant existe, l'entrée Réglages du menu Plus demande son code, plus le calcul. L'accompagnant est
 * créé dans le vrai fichier de l'appli, puis retiré : EditEntryTest attend le calcul.
 */
@RunWith(AndroidJUnit4::class)
class CaregiverGateTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun string(id: Int) = composeRule.activity.getString(id)

    private val caregivers get() = ViewModelProvider(composeRule.activity)[CaregiversViewModel::class.java]
    private val profiles get() = ViewModelProvider(composeRule.activity)[ProfilesViewModel::class.java]
    private val board get() = ViewModelProvider(composeRule.activity)[BoardViewModel::class.java]

    private fun isSettingsOpen(): Boolean {
        composeRule.waitForIdle()
        return board.uiState.value.isSettingsOpen
    }

    private fun isCaregiverMode(): Boolean {
        composeRule.waitForIdle()
        return board.isCaregiverModeNow
    }

    @Before
    fun addCaregiver() {
        // Un test tué en cours a pu laisser un accompagnant : avec deux, rien n'est présélectionné.
        composeRule.waitUntil(STORE_TIMEOUT_MS) { caregivers.uiState.value.caregivers != null }
        removeCaregivers()
        composeRule.runOnUiThread { caregivers.onSave(null, "Marie", CODE) }
        composeRule.waitUntil(STORE_TIMEOUT_MS) { caregivers.uiState.value.caregivers?.isNotEmpty() == true && !caregivers.uiState.value.isWorking }
    }

    @After
    fun removeCaregivers() {
        for (caregiver in caregivers.uiState.value.caregivers.orEmpty()) {
            composeRule.runOnUiThread { caregivers.onDelete(caregiver.id) }
            // Pas de nouvelle action tant que la précédente tourne : le ViewModel l'ignorerait.
            composeRule.waitUntil(STORE_TIMEOUT_MS) {
                caregivers.uiState.value.caregivers?.none { it.id == caregiver.id } == true && !caregivers.uiState.value.isWorking
            }
        }
    }

    private fun openGate() {
        composeRule.waitUntil(SPLASH_TIMEOUT_MS) {
            try {
                composeRule.clickAdultMenuEntry(R.string.settings_open)
                composeRule.onAllNodesWithText(string(R.string.caregiver_gate_title)).fetchSemanticsNodes().isNotEmpty()
            } catch (exception: IllegalStateException) {
                false
            } catch (exception: AssertionError) {
                refusePinConfirmation()
                false
            }
        }
    }

    /** The name button of the bottom bar, whoever is open. */
    private fun openPeopleList() {
        composeRule.waitUntil(SPLASH_TIMEOUT_MS) {
            try {
                composeRule.onNodeWithContentDescription(string(R.string.adult_bar_profile_description).substringBefore("%"), substring = true).performClick()
                composeRule.onAllNodesWithText(string(R.string.people_title)).fetchSemanticsNodes().isNotEmpty()
            } catch (exception: IllegalStateException) {
                false
            } catch (exception: AssertionError) {
                refusePinConfirmation()
                false
            }
        }
    }

    private fun typeCode(code: String) {
        composeRule.onNodeWithText(string(R.string.caregiver_code)).performTextInput(code)
        composeRule.onNodeWithText(string(R.string.caregiver_gate_confirm)).performClick()
        composeRule.waitUntil(STORE_TIMEOUT_MS) { composeRule.onAllNodesWithText(string(R.string.caregiver_gate_title)).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theGateAsksForTheCodeInsteadOfTheParentalQuestion() {
        openGate()

        composeRule.onNodeWithText(string(R.string.parental_gate_title)).assertDoesNotExist()
        assertFalse(isSettingsOpen())
    }

    @Test
    fun aWrongCodeClosesTheGate() {
        openGate()

        typeCode("0000")

        assertFalse(isSettingsOpen())
    }

    @Test
    fun theRightCodeOpensTheSettings() {
        openGate()

        typeCode(CODE)

        assertTrue(isSettingsOpen())
    }

    /** Passed once, the gate opens the mode: the wheel then opens the Settings straight away. */
    @Test
    fun theRightCodeOpensTheModeAndSettingsNoLongerAsk() {
        openGate()
        typeCode(CODE)
        composeRule.runOnUiThread { board.onCloseSettings() }

        assertTrue(isCaregiverMode())
        composeRule.clickAdultMenuEntry(R.string.settings_open)
        composeRule.onNodeWithText(string(R.string.caregiver_gate_title)).assertDoesNotExist()
        assertTrue(isSettingsOpen())
    }

    @Test
    fun aCaregiverTouchedInThePeopleListIsAskedTheirCodeOpensTheModeOnlyAndIsNamedInTheBar() {
        openPeopleList()
        composeRule.onNodeWithText("Marie").performClick()

        composeRule.onNodeWithText(composeRule.activity.getString(R.string.caregiver_gate_title_named, "Marie")).assertExists()
        typeCode(CODE)

        composeRule.waitUntil(STORE_TIMEOUT_MS) { board.isCaregiverModeNow }
        assertFalse(isSettingsOpen())
        val namedInTheBar = string(R.string.adult_bar_caregiver_description).substringBefore("%") + "Marie"
        composeRule.onNodeWithContentDescription(namedInTheBar, substring = true).assertExists()
    }

    /** In user mode the people list is the only way to another child: it must go through the gate. */
    @Test
    fun anotherChildTouchedInUserModeWaitsForTheGate() {
        composeRule.waitUntil(STORE_TIMEOUT_MS) { profiles.uiState.value.openProfileId != null }
        val openId = profiles.uiState.value.openProfileId
        composeRule.runOnUiThread { profiles.onCreate(OTHER_CHILD) }
        composeRule.waitUntil(STORE_TIMEOUT_MS) { profiles.uiState.value.profiles.any { it.name == OTHER_CHILD } && !profiles.uiState.value.isWorking }
        try {
            openPeopleList()
            composeRule.onNodeWithText(OTHER_CHILD).performClick()

            composeRule.onNodeWithText(string(R.string.caregiver_gate_title), substring = true).assertExists()
            assertEquals(openId, profiles.uiState.value.openProfileId)
            assertFalse(isCaregiverMode())
            composeRule.onNodeWithText(string(R.string.caregiver_gate_cancel)).performClick()
        } finally {
            val created = profiles.uiState.value.profiles.first { it.name == OTHER_CHILD }
            composeRule.runOnUiThread { profiles.onDelete(created.id) }
            composeRule.waitUntil(STORE_TIMEOUT_MS) { profiles.uiState.value.profiles.none { it.name == OTHER_CHILD } && !profiles.uiState.value.isWorking }
        }
    }
}
