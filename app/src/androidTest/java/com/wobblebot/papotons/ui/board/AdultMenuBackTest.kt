package com.wobblebot.papotons.ui.board

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.wobblebot.papotons.MainActivity
import com.wobblebot.papotons.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val SPLASH_TIMEOUT_MS = 10_000L

/**
 * The adults' menu closes before any other use of back, and on a real departure, not on a rotation.
 * Emulator only: the real app starts.
 */
@RunWith(AndroidJUnit4::class)
class AdultMenuBackTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun string(id: Int) = composeRule.activity.getString(id)

    private fun isInFolder() = composeRule.onAllNodesWithContentDescription(string(R.string.board_back)).fetchSemanticsNodes().isNotEmpty()

    private fun openMenu() = composeRule.onNodeWithContentDescription(string(R.string.adult_bar_more)).performClick()

    private fun pressBack() = composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

    private fun openFoodFolder() {
        // The studio card covers the screen at launch and takes the touches: keep trying.
        composeRule.waitUntil(SPLASH_TIMEOUT_MS) {
            runCatching { composeRule.onNodeWithText(string(R.string.vocabulary_board_food)).performClick() }
            isInFolder()
        }
    }

    @Test
    fun backClosesTheMenuBeforeLeavingTheFolder() {
        openFoodFolder()
        openMenu()
        // Under the scrim the top bar is not read any more: its Back goes with it.
        assertTrue(!isInFolder())

        pressBack()

        composeRule.onNodeWithText(string(R.string.settings_open)).assertDoesNotExist()
        assertTrue("the folder was left with the menu", isInFolder())
        assertTrue(composeRule.activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))

        pressBack()

        composeRule.onNodeWithText(string(R.string.vocabulary_board_food)).assertExists()
        assertTrue(composeRule.activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    @Test
    fun aRotationKeepsTheMenuOpen() {
        openFoodFolder()
        openMenu()

        composeRule.activityRule.scenario.recreate()

        composeRule.waitUntil(SPLASH_TIMEOUT_MS) {
            composeRule.onAllNodesWithText(string(R.string.settings_open)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun leavingTheAppClosesTheMenu() {
        openFoodFolder()
        openMenu()
        composeRule.onNodeWithText(string(R.string.settings_open)).assertExists()

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        composeRule.onNodeWithText(string(R.string.settings_open)).assertDoesNotExist()
    }
}
