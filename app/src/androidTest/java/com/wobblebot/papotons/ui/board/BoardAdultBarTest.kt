package com.wobblebot.papotons.ui.board

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Screen
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

private val TABLET_WIDTH = 1280.dp
private val PHONE_WIDTH = 360.dp
private val NARROWEST_WIDTH = 320.dp
private val MIN_TARGET = 48.dp
private val BAR_TEST_HEIGHT = 48.dp
private const val LARGE_FONT_SCALE = 2f
private const val TOLERANCE_DP = 2f
private const val SHORT_NAME = "Léo"
private const val TINY_NAME = "Al"
private const val CAREGIVER_NAME = "Marie"
private const val LONG_NAME = "Marie-Charlotte-Eugénie de la Fontaine"
private const val FIRST_SCREEN_NAME = "Accueil"
private val SCREENS = persistentListOf(Screen(1, FIRST_SCREEN_NAME, BoardSize.STANDARD), Screen(2, "Maison", BoardSize.STANDARD))
private val SHORT_SCREENS = persistentListOf(Screen(1, "Maison", BoardSize.STANDARD), Screen(2, "École", BoardSize.STANDARD))
private val LONG_PATH = persistentListOf(FIRST_SCREEN_NAME, "Nourriture et boissons", "Fruits et légumes du jardin", "Fruits rouges", "Fraises")

@RunWith(AndroidJUnit4::class)
class BoardAdultBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Read by the bar: a test can change the path after [setBar]. */
    private val shownPath = mutableStateOf<ImmutableList<String>>(persistentListOf())
    private val isMenuOpen = mutableStateOf(false)
    private val shownCaregiverName = mutableStateOf<String?>(null)
    private val shownOnAddScreen = mutableStateOf<(() -> Unit)?>(null)

    private fun setBar(
        profileName: String,
        path: ImmutableList<String>,
        width: Dp,
        fontScale: Float = 1f,
        isCaregiverMode: Boolean = false,
        screens: ImmutableList<Screen> = SCREENS,
        caregiverName: String? = null,
        onAddScreen: (() -> Unit)? = null,
        onAppsClick: (() -> Unit)? = null,
    ) {
        shownPath.value = path
        shownCaregiverName.value = caregiverName
        shownOnAddScreen.value = onAddScreen
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(width, BAR_TEST_HEIGHT)) then DeviceConfigurationOverride.FontScale(fontScale),
            ) {
                PapotonsTheme {
                    BoardAdultBar(
                        profileName = profileName,
                        isCaregiverMode = isCaregiverMode,
                        onProfileClick = {},
                        caregiverName = shownCaregiverName.value,
                        boardPath = shownPath.value,
                        isAdultMenuOpen = isMenuOpen.value,
                        onMoreClick = { isMenuOpen.value = !isMenuOpen.value },
                        screens = screens,
                        selectedScreenId = screens.first().id,
                        onScreenChosen = {},
                        onAddScreen = shownOnAddScreen.value,
                        onKeyboardClick = {},
                        hasApps = onAppsClick != null,
                        onAppsClick = onAppsClick,
                    )
                }
            }
        }
    }

    private fun pathBounds(path: List<String>) = composeRule.onNodeWithContentDescription(
        context.getString(R.string.adult_bar_path_description, path.joinToString(context.getString(R.string.adult_bar_path_spoken_separator))),
    ).getBoundsInRoot()

    private fun nameBounds(name: String) =
        composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_profile_description, name)).getBoundsInRoot()

    /**
     * A long path takes all the room up to the tabs, not a fixed share a short name would leave. Its
     * text is not a text node: only the tab holds the first screen's name.
     */
    @Test
    fun aLongPathAfterAShortNameReachesTheTabs() {
        setBar(SHORT_NAME, LONG_PATH, TABLET_WIDTH, LARGE_FONT_SCALE)

        val firstTab = composeRule.onNodeWithText(FIRST_SCREEN_NAME).getBoundsInRoot()
        val gap = firstTab.left - pathBounds(LONG_PATH).right
        assertTrue("gap to the tabs is $gap", abs(gap.value - TARGET_SPACING.value) <= TOLERANCE_DP)
    }

    @Test
    fun talkBackReadsTheWholePathWithoutTheShownSeparator() {
        setBar(SHORT_NAME, LONG_PATH, TABLET_WIDTH, LARGE_FONT_SCALE)

        composeRule.onNodeWithContentDescription("Grille ouverte : Accueil, Nourriture et boissons, Fruits et légumes du jardin, Fruits rouges, Fraises")
            .assertExists()
    }

    @Test
    fun aLongNameStopsAtItsCap() {
        assertNameCappedAt(fontScale = 1f)
    }

    @Test
    fun theCapOfTheNameGrowsWithTheFont() {
        assertNameCappedAt(fontScale = LARGE_FONT_SCALE)
    }

    private fun assertNameCappedAt(fontScale: Float) {
        setBar(LONG_NAME, LONG_PATH, TABLET_WIDTH, fontScale)

        val nameWidth = nameBounds(LONG_NAME).width
        val cap = PROFILE_NAME_MAX_WIDTH * fontScale
        assertTrue("name is $nameWidth wide, cap $cap", abs(nameWidth.value - cap.value) <= TOLERANCE_DP)
    }

    /** Tabs filling their room, at the narrowest display zoom: the name still keeps a whole target. */
    @Test
    fun theNameKeepsAWholeTargetBesideFullTabs() {
        setBar(LONG_NAME, LONG_PATH, NARROWEST_WIDTH, LARGE_FONT_SCALE)

        val nameWidth = nameBounds(LONG_NAME).width
        assertTrue("name is $nameWidth wide", nameWidth.value >= MIN_TARGET.value - TOLERANCE_DP)
    }

    @Test
    fun aShortNameStillMakesAWholeTarget() {
        setBar(TINY_NAME, persistentListOf(), TABLET_WIDTH)

        val nameWidth = nameBounds(TINY_NAME).width
        assertTrue("name is $nameWidth wide", nameWidth.value >= MIN_TARGET.value - TOLERANCE_DP)
    }

    @Test
    fun noPathIsShownBeforeTheBoardIsRead() {
        setBar(SHORT_NAME, persistentListOf(), TABLET_WIDTH)

        composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_profile_description, SHORT_NAME)).assertExists()
        composeRule.onAllNodesWithContentDescription(context.getString(R.string.adult_bar_path_description, ""), substring = true).assertCountEquals(0)
    }

    @Test
    fun onAPhoneTheKeyboardButtonStaysWhole() {
        setBar(LONG_NAME, LONG_PATH, PHONE_WIDTH, LARGE_FONT_SCALE)

        val keyboard = composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_open)).getBoundsInRoot()
        assertTrue("keyboard is ${keyboard.width} wide", keyboard.width.value >= CHILD_BUTTON_MIN_WIDTH.value - TOLERANCE_DP)
    }

    /** The path is measured after the name: on a phone it never eats the room of the name's button. */
    @Test
    fun onAPhoneInCaregiverModeThePathLeavesTheNameButtonWhole() {
        setBar(LONG_NAME, persistentListOf(), PHONE_WIDTH, isCaregiverMode = true)
        val widthWithoutPath = nameBounds(LONG_NAME).width

        shownPath.value = LONG_PATH
        composeRule.waitForIdle()

        val name = composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_profile_description, LONG_NAME))
        name.assertHasClickAction()
        val width = name.getBoundsInRoot().width
        assertTrue("name is $width wide, $widthWithoutPath without the path", abs(width.value - widthWithoutPath.value) <= TOLERANCE_DP)
    }

    /** Without the adults' two buttons, two short screens fit whole on a 360 dp phone, away from More. */
    @Test
    fun onAPhoneTwoShortTabsAreWholeAndAwayFromMore() {
        setBar(SHORT_NAME, LONG_PATH, PHONE_WIDTH, screens = SHORT_SCREENS)

        val more = composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_more)).getBoundsInRoot()
        SHORT_SCREENS.forEach { screen ->
            val tab = composeRule.onNodeWithText(screen.name)
            assertEquals("tab ${screen.name} is cut", tab.getUnclippedBoundsInRoot(), tab.getBoundsInRoot())
        }
        val gap = more.left - composeRule.onNodeWithText(SHORT_SCREENS.last().name).getBoundsInRoot().right
        assertTrue("gap to More is $gap", gap.value >= TARGET_SPACING.value - TOLERANCE_DP)
    }

    @Test
    fun theMoreButtonSaysWhetherTheMenuIsOpen() {
        setBar(SHORT_NAME, persistentListOf(), PHONE_WIDTH)
        val more = composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_more))
        more.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, context.getString(R.string.adult_bar_more_collapsed)))

        more.performClick()

        more.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, context.getString(R.string.adult_bar_more_expanded)))
    }

    /** The bar draws the caregiver's name and TalkBack reads it before the child's. */
    @Test
    fun inCaregiverModeTheCaregiverIsShownAndRead() {
        setBar(SHORT_NAME, persistentListOf(), TABLET_WIDTH, isCaregiverMode = true, caregiverName = TINY_NAME)
        val withShortCaregiver = composeRule.onNodeWithContentDescription(
            context.getString(R.string.adult_bar_caregiver_description, TINY_NAME, SHORT_NAME),
        ).getBoundsInRoot().width

        shownCaregiverName.value = CAREGIVER_NAME
        composeRule.waitForIdle()

        val withLongerCaregiver = composeRule.onNodeWithContentDescription(
            context.getString(R.string.adult_bar_caregiver_description, CAREGIVER_NAME, SHORT_NAME),
        ).getBoundsInRoot().width
        assertTrue("$withShortCaregiver then $withLongerCaregiver", withLongerCaregiver > withShortCaregiver)
    }

    /** Opened by the calculation: no one to name, TalkBack reads the child as outside caregiver mode. */
    @Test
    fun withoutACaregiverToNameTheChildIsReadAlone() {
        setBar(SHORT_NAME, persistentListOf(), TABLET_WIDTH, isCaregiverMode = true)

        composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_profile_description, SHORT_NAME)).assertExists()
    }

    @Test
    fun thePlusComesAfterTheTabsAndAddsAScreen() {
        var added = 0
        setBar(SHORT_NAME, persistentListOf(), TABLET_WIDTH, isCaregiverMode = true, onAddScreen = { added++ })

        val plus = composeRule.onNodeWithContentDescription(context.getString(R.string.screen_add))
        assertTrue(plus.getBoundsInRoot().left > composeRule.onNodeWithText(SCREENS.last().name).getBoundsInRoot().right)
        plus.performClick()
        assertEquals(1, added)
    }

    /** Invariant 3 for the tabs: the « + » hangs after them, it never pushes them aside. */
    @Test
    fun thePlusDoesNotMoveTheTabs() {
        setBar(SHORT_NAME, persistentListOf(), TABLET_WIDTH, isCaregiverMode = true, screens = SHORT_SCREENS)
        fun firstTab() = composeRule.onNodeWithText(SHORT_SCREENS.first().name).getBoundsInRoot()
        val withoutPlus = firstTab()

        shownOnAddScreen.value = {}

        composeRule.onNodeWithContentDescription(context.getString(R.string.screen_add)).assertExists()
        assertEquals(withoutPlus.left, firstTab().left)
    }

    /** One screen shows no tab, except in caregiver mode, where the « + » needs the row. */
    @Test
    fun withOneScreenThePlusStillShows() {
        setBar(SHORT_NAME, persistentListOf(), TABLET_WIDTH, isCaregiverMode = true, screens = persistentListOf(SCREENS.first()), onAddScreen = {})

        composeRule.onNodeWithText(FIRST_SCREEN_NAME).assertExists()
        composeRule.onNodeWithContentDescription(context.getString(R.string.screen_add)).assertExists()
    }

    @Test
    fun theAppsButtonSitsLeftOfTheKeyboard() {
        var opened = 0
        setBar(SHORT_NAME, persistentListOf(), PHONE_WIDTH, onAppsClick = { opened++ })

        val apps = composeRule.onNodeWithContentDescription(context.getString(R.string.apps_open))
        val keyboard = composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_open)).getBoundsInRoot()
        assertTrue(apps.getBoundsInRoot().right <= keyboard.left)
        apps.performClick()
        assertEquals(1, opened)
    }
}
