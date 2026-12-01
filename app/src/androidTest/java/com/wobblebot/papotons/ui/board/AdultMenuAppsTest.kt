package com.wobblebot.papotons.ui.board

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdultMenuAppsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val apps = context.getString(R.string.apps_page_title)
    private val settings = context.getString(R.string.settings_open)

    private fun setMenu(onAppsClick: (() -> Unit)?) {
        composeRule.setContent {
            PapotonsTheme {
                AdultMenu(isLeaveGated = false, onAppsClick = onAppsClick, onSettingsClick = {}, onLeaveClick = {})
            }
        }
    }

    /** Apps sits on top, far from Bureau, and opens the child's apps rather than the settings. */
    @Test
    fun appsComesFirstAndOpensTheAppsPage() {
        var appsClicks = 0
        setMenu(onAppsClick = { appsClicks++ })

        val appsTop = composeRule.onNodeWithText(apps).getBoundsInRoot().top
        assertTrue(appsTop < composeRule.onNodeWithText(settings).getBoundsInRoot().top)

        composeRule.onNodeWithText(apps).performClick()
        assertEquals(1, appsClicks)
    }

    @Test
    fun noAppsMeansNoAppsEntry() {
        setMenu(onAppsClick = null)

        composeRule.onNodeWithText(apps).assertDoesNotExist()
        composeRule.onNodeWithText(settings).assertExists()
    }
}
