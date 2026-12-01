package com.wobblebot.papotons.apps

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppsMenuTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val drawing = AppLink("com.example.drawing", minutes = 15)
    private val music = AppLink("com.example.music", minutes = 10)
    private val video = AppLink("com.example.video", minutes = 20)
    private val labels = mapOf(drawing.packageName to "Dessin", music.packageName to "Musique", video.packageName to "Vidéo")

    private val clicked = mutableListOf<AppLink>()
    private val iconsRequested = mutableListOf<String>()

    /** Today, drawing has used 4 minutes, music all of its time; video cannot open. */
    private fun setMenu() {
        val today = 20_000L
        val state = AppsUiState(
            apps = persistentListOf(drawing, music, video),
            usage = AppUsage(day = today, usedMsByPackage = persistentMapOf(drawing.packageName to 4 * MILLIS_PER_MINUTE, music.packageName to 10 * MILLIS_PER_MINUTE)),
            today = today,
        )
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLabels provides { labels[it] },
                LocalAppIconLoader provides { iconsRequested += it },
                LocalAppAvailability provides { if (it == video) AppAvailability.NotInstalled else AppAvailability.Available },
            ) {
                PapotonsTheme { AppsMenu(state = state, onAppClick = { clicked += it }) }
            }
        }
    }

    @Test
    fun eachLineShowsTheAppIconNameAndTimeLeftToday() {
        setMenu()

        composeRule.onNode(hasText("Dessin") and hasText(context.getString(R.string.apps_minutes_value, 11)) and hasClickAction())
            .assertIsEnabled()
        composeRule.waitForIdle()
        assertEquals(setOf(drawing.packageName, music.packageName, video.packageName), iconsRequested.toSet())
    }

    @Test
    fun anAppWithTimeLeftOpensOnTouch() {
        setMenu()

        composeRule.onNode(hasText("Dessin") and hasClickAction()).performClick()

        assertEquals(listOf(drawing), clicked)
    }

    @Test
    fun anAppWithNoTimeLeftSaysSoAndDoesNotAnswer() {
        setMenu()

        composeRule.onNode(hasText("Musique") and hasText(context.getString(R.string.apps_menu_no_time_left)) and hasClickAction())
            .assertIsNotEnabled()
    }

    @Test
    fun anAppThatCannotOpenSaysSoAndDoesNotAnswer() {
        setMenu()

        composeRule.onNode(hasText("Vidéo") and hasText(context.getString(R.string.apps_menu_unavailable)) and hasClickAction())
            .assertIsNotEnabled()
    }
}
