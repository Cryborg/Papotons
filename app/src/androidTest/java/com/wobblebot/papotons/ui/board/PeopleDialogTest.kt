package com.wobblebot.papotons.ui.board

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.caregiver.Caregiver
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.Profile
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What each row of « Qui utilise Papotons ? » reports; the board route decides what it opens. */
@RunWith(AndroidJUnit4::class)
class PeopleDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    // Asymmetric ids: a "first of the list" or a swap between children and caregivers shows.
    private val leo = profile(4, "Léo")
    private val anna = profile(9, "Anna")
    private val marie = Caregiver(7, "Marie", codeResetAtMs = null)
    private val paul = Caregiver(3, "Paul", codeResetAtMs = null)

    private val chosenProfiles = mutableListOf<Long>()
    private val chosenCaregivers = mutableListOf<Long>()
    private var calculationCount = 0
    private var signOutCount = 0
    private var closeCount = 0

    private fun profile(id: Long, name: String) =
        Profile(id, name, isExitLocked = false, voiceName = null, speechRate = SpeechRate.NORMAL, theme = ThemeChoice.LIGHT, clearsSentenceAfterSpeaking = false, returnsHomeAfterFolderWord = false, agreesVerbsWithSubject = false)

    private fun show(caregivers: List<Caregiver>?, session: CaregiverSession?) {
        composeRule.setContent {
            PapotonsTheme {
                PeopleDialog(
                    profiles = persistentListOf(leo, anna),
                    openProfileId = leo.id,
                    caregivers = caregivers?.let { persistentListOf(*it.toTypedArray()) },
                    session = session,
                    onProfileChosen = { chosenProfiles += it },
                    onCaregiverChosen = { chosenCaregivers += it },
                    onSignInByCalculation = { calculationCount++ },
                    onSignOut = { signOutCount++ },
                    onClose = { closeCount++ },
                )
            }
        }
    }

    private fun string(id: Int) = context.getString(id)

    @Test
    fun aTouchedCaregiverIsReportedByItsId() {
        show(listOf(marie, paul), session = null)

        composeRule.onNodeWithText(paul.name).performScrollTo().performClick()

        assertEquals(listOf(paul.id), chosenCaregivers)
        assertEquals(emptyList<Long>(), chosenProfiles)
    }

    @Test
    fun anotherChildIsReportedAndTheOpenOneIsNotATarget() {
        show(listOf(marie), session = null)

        composeRule.onNode(hasText(leo.name, substring = true) and hasText(string(R.string.profile_open), substring = true))
            .assertHasNoClickAction()
        composeRule.onNodeWithText(anna.name).performClick()

        assertEquals(listOf(anna.id), chosenProfiles)
        assertEquals(emptyList<Long>(), chosenCaregivers)
    }

    @Test
    fun withoutCaregiverTheCalculationOpensTheMode() {
        show(emptyList(), session = null)

        composeRule.onNodeWithText(string(R.string.people_no_caregiver)).assertExists()
        composeRule.onNodeWithText(string(R.string.people_sign_in_by_calculation)).performScrollTo().performClick()

        assertEquals(1, calculationCount)
    }

    @Test
    fun beforeTheCaregiversAreReadNoneIsClaimed() {
        show(caregivers = null, session = null)

        composeRule.onNodeWithText(string(R.string.people_caregivers)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.people_no_caregiver)).assertDoesNotExist()
        composeRule.onNodeWithText(string(R.string.people_sign_in_by_calculation)).assertDoesNotExist()
    }

    @Test
    fun inUserModeThereIsNoWayOutOfTheMode() {
        show(listOf(marie), session = null)

        composeRule.onNodeWithText(string(R.string.caregiver_mode_sign_out)).assertDoesNotExist()
    }

    @Test
    fun inCaregiverModeTheModeCanBeLeft() {
        show(listOf(marie, paul), session = CaregiverSession(marie.id))

        composeRule.onNodeWithText(string(R.string.caregiver_mode_sign_out)).performClick()

        assertEquals(1, signOutCount)
        assertEquals(0, closeCount)
    }

    @Test
    fun inCaregiverModeTheSignedInCaregiverIsMarkedAndOthersStayTargets() {
        show(listOf(marie, paul), session = CaregiverSession(marie.id))

        composeRule.onNode(hasText(marie.name, substring = true) and hasText(string(R.string.people_signed_in), substring = true))
            .performScrollTo()
            .assertHasNoClickAction()
        composeRule.onNode(hasText(paul.name) and hasClickAction()).performScrollTo().assertHasClickAction().performClick()

        assertEquals(listOf(paul.id), chosenCaregivers)
    }

    @Test
    fun inCaregiverModeTheCalculationIsNotOfferedAgain() {
        show(emptyList(), session = CaregiverSession(caregiverId = null))

        composeRule.onNodeWithText(string(R.string.people_sign_in_by_calculation)).assertDoesNotExist()
    }

    @Test
    fun closeReportsTheClose() {
        show(listOf(marie), session = null)

        composeRule.onNodeWithText(string(R.string.people_close)).performClick()

        assertEquals(1, closeCount)
    }
}
