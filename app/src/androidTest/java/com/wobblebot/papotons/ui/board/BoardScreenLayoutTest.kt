package com.wobblebot.papotons.ui.board

import android.app.Activity
import android.os.Build
import android.view.View
import androidx.activity.compose.LocalActivity
import androidx.core.view.WindowCompat
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.platform.LocalView
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import android.graphics.BitmapFactory
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import com.wobblebot.papotons.apps.AppLink
import com.wobblebot.papotons.apps.AppsUiState
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.then
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.keyboard.KEYBOARD_TEST_TAG
import com.wobblebot.papotons.keyboard.KeyboardInput
import com.wobblebot.papotons.keyboard.KeyboardLayout
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.domain.layoutGrid
import com.wobblebot.papotons.grammar.SentenceToken
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.ui.theme.PapotonsTheme
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import com.wobblebot.papotons.domain.Screen
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.data.board.MAX_SCREENS
import kotlinx.collections.immutable.toImmutableList
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val LARGE_FONT_SCALE = 2f
// Le réglage de police par défaut d'une tablette Samsung.
private const val TABLET_FONT_SCALE = 1.15f
// Plus de mots qu'il n'en tient dans la phrase, même sur tablette.
private const val LONG_SENTENCE_WORD_COUNT = 30
private const val BUNDLED_PICTOGRAM_ID = 6632L
private val BUNDLED_PICTURE = Picture.Pictogram(BUNDLED_PICTOGRAM_ID)
private const val MIN_PICTOGRAM_SHARE = 0.4f
private const val CENTER_TOLERANCE_DP = 2f
// Un peu au-dessus du seuil où l'alerte de voix s'écrit (WRITTEN_ALERT_MIN_BAR_WIDTH, plus marges et insets).
private val WIDE_BAR_WIDTH = 800.dp
private const val WIDTH_TOLERANCE_DP = 0.01f
private val WIDE_BAR_HEIGHT = 900.dp
private val PORTRAIT_PHONE_WIDTH = 360.dp

/** Assez d'écrans aux noms longs pour remplir la rangée d'un téléphone. */
private const val MANY_SCREENS = 4

/** Un téléphone de 360 dp au zoom d'affichage maximal. */
private val MAXIMUM_ZOOM_PHONE_WIDTH = 320.dp

/** Téléphones courants (393 dp, 411 dp), de part et d'autre de la borne de « Terminer » écrit avec une alerte. */
private val COMMON_PHONE_WIDTH = 393.dp
private val WIDE_PHONE_WIDTH = 411.dp
private val PORTRAIT_PHONE_HEIGHT = 740.dp
// Un téléphone couché.
private val LANDSCAPE_PHONE_WIDTH = 740.dp
private val LANDSCAPE_PHONE_HEIGHT = 360.dp
private const val LARGE_CELLS_ROWS = 3
private const val LARGE_CELLS_COLUMNS = 4
// Une barre de navigation à trois boutons, ou plus.
private const val NAVIGATION_BAR_HEIGHT_PX = 200
// Taller than the emulator's cutout, low enough to leave the simulated window a board.
private const val STATUS_BAR_HEIGHT_PX = 200
private const val INSET_TOLERANCE_DP = 0.5f
// Téléphone moyen couché, et tablette couchée : l'une prend la barre basse, l'autre garde la sienne.
private val LANDSCAPE_MEDIUM_PHONE_SIZE = DpSize(914.dp, 411.dp)
private val LANDSCAPE_TABLET_SIZE = DpSize(1280.dp, 800.dp)
// Barre basse de 64 dp moins ses marges de 4 et 12 dp : la cible minimale.
private val COMPACT_SENTENCE_CARD_HEIGHT = 48.dp
// Barre de 104 dp moins ses marges de 6 et 20 dp.
private val REGULAR_SENTENCE_CARD_HEIGHT = 78.dp
private const val MIN_WIDE_PICTOGRAM_SHARE = 0.75f
// Assez long pour rapetisser dans une case de téléphone couché, même sans marque.
private const val LONG_LABEL = "Nourriture"
private const val LINE_HEIGHT_TOLERANCE_PX = 0.5f
// A touch target grows its button by half the missing size, in floats, while the layout centres the button on
// whole pixels: the two edges can be half a pixel apart, which float error puts just past 0.5.
private const val TOUCH_TARGET_ROUNDING_PX = 1f

private val isScreenTabRow = SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)
private val isAdultMenu = SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle)

/**
 * Invariant 3 à l'écran : ce qui change autour de la grille (alerte de voix, message,
 * boutons de navigation, police agrandie, langue écrite de droite à gauche) ne déplace aucune case.
 */
@RunWith(AndroidJUnit4::class)
class BoardScreenLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val cells = listOf(
        Cell(id = 1, row = 0, column = 0, label = "je", linkedBoardId = null),
        Cell(id = 2, row = 1, column = 2, label = "Manger", linkedBoardId = 2),
    )
    private val homeState = BoardUiState(
        board = DisplayedBoard(id = 1, name = "Accueil", grid = layoutGrid(2, 3, cells), canGoBack = false),
        message = persistentListOf(),
        speechStatus = SpeechStatus.Ready,
    )
    private val noActions = BoardActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { _, _ -> }, {})

    private fun cellBounds(label: String) = composeRule.onNodeWithText(label).getBoundsInRoot()

    private fun moreButton() = composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_more))

    private fun assertCellsStayPut(fontScale: Float) {
        var state by mutableStateOf(homeState)
        var profileName by mutableStateOf<String?>(null)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions, profileName = profileName) }
            }
        }
        val original = cellBounds("Manger")

        // Le prénom arrive dans la barre des adultes après la lecture, long ou court : elle garde son épaisseur.
        profileName = "Léo"
        composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_profile_description, "Léo")).assertIsDisplayed()
        assertEquals("profile name", original, cellBounds("Manger"))
        profileName = "Marie-Charlotte Bernadette de la Fontaine"
        assertEquals("long profile name", original, cellBounds("Manger"))
        moreButton().performClick()
        val menuEntry = composeRule.onNodeWithText(context.getString(R.string.settings_open))
        menuEntry.assertIsDisplayed()
        moreButton().performClick()
        menuEntry.assertDoesNotExist()
        assertEquals("adults' menu", original, cellBounds("Manger"))

        state = homeState.copy(speechStatus = SpeechStatus.Unavailable)
        // Écrite sur un écran large, réduite à son icône sur un écran étroit.
        val alertLabel = context.getString(R.string.speech_unavailable)
        composeRule.onNode(hasText(alertLabel) or hasContentDescription(alertLabel)).assertIsDisplayed()
        assertEquals("voice alert", original, cellBounds("Manger"))

        // Des mots avec un picto, deux (élision) ou aucun : la barre ne grandit pour aucun d'eux.
        val words = listOf("oui", "non", "encore", "aide", "fini", "pas", "tu")
        val message = words.map { SentenceToken(it, persistentListOf(BUNDLED_PICTURE)) } +
            SentenceToken("j'ai", persistentListOf(BUNDLED_PICTURE, BUNDLED_PICTURE)) +
            SentenceToken("vite", persistentListOf())
        state = homeState.copy(message = message.toImmutableList())
        composeRule.onNodeWithContentDescription("oui non encore aide fini pas tu j'ai vite").assertIsDisplayed()
        assertEquals("long message", original, cellBounds("Manger"))

        state = homeState.copy(board = checkNotNull(homeState.board).copy(canGoBack = true))
        composeRule.onNodeWithContentDescription(context.getString(R.string.board_back)).assertIsDisplayed()
        assertEquals("navigation buttons", original, cellBounds("Manger"))
        // Mode édition : le bandeau remplace la phrase dans la même barre, les emplacements vides
        // deviennent des « + », et aucune case ne bouge.
        state = homeState.copy(isEditing = true)
        composeRule.onNodeWithContentDescription(context.getString(R.string.edit_add_cell_description, 1, 2)).assertIsDisplayed()
        assertEquals("edit mode", original, cellBounds("Manger"))
        // Dans un dossier, son nom (même long) prend la place du titre.
        val folderName = "Nourriture et boissons du goûter"
        state = homeState.copy(isEditing = true, board = checkNotNull(homeState.board).copy(name = folderName, canGoBack = true))
        composeRule.onNodeWithContentDescription(context.getString(R.string.edit_folder_description, folderName)).assertIsDisplayed()
        assertEquals("edit mode in a folder", original, cellBounds("Manger"))

        // Toutes les alertes à la fois : une seule tient en barre étroite, toutes en barre large.
        state = homeState.copy(speechStatus = SpeechStatus.LanguageMissing, isMuted = true, hasLostBoards = true)
        composeRule.onNodeWithContentDescription(context.getString(R.string.volume_muted_alert)).assertIsDisplayed()
        assertEquals("every alert", original, cellBounds("Manger"))
    }

    @Test
    fun cellsKeepTheirBoundsWhateverChangesAroundTheGrid() {
        assertCellsStayPut(fontScale = 1f)
    }

    @Test
    fun cellsKeepTheirBoundsWithALargeSystemFont() {
        assertCellsStayPut(fontScale = LARGE_FONT_SCALE)
    }

    /**
     * Cases plates (accueil d'une tablette couchée), qui gardent le picto au-dessus du libellé : police à
     * 200 %, le libellé n'est plus limité par la largeur et sa taille adaptative prendrait toute la hauteur
     * si rien ne réservait la part du picto.
     */
    @Test
    fun aPictogramKeepsItsShareOfAFlatCellWithALargeFont() {
        showInWindow(LANDSCAPE_TABLET_SIZE, homeWithPictograms(), fontScale = LARGE_FONT_SCALE)

        val cell = cellBounds("mot1")
        val pictogram = composeRule.onAllNodesWithTag(PICTOGRAM_TEST_TAG, useUnmergedTree = true)[1].getBoundsInRoot()
        // Le texte lui-même, pas la case cliquable qui le fusionne : il doit garder sa place aussi.
        val label = composeRule.onNodeWithText("mot1", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("label at ${label.top}, pictogram ends at ${pictogram.bottom}", label.top >= pictogram.bottom)
        assertTrue(
            "pictogram ${pictogram.height} in cell ${cell.height}",
            pictogram.height.value >= cell.height.value * MIN_PICTOGRAM_SHARE,
        )
        assertTrue("label ${label.height}", label.height.value > 0f && label.bottom <= cell.bottom)
    }

    @Test
    fun aLabelShrinksToTheHeightOfAFlatCell() {
        // Des jambages (g, j, p) : ce sont eux qui sortaient de la case.
        showInWindow(LANDSCAPE_TABLET_SIZE, homeWithPictograms { index -> if (index == 1) "manger" else "jeu$index" }, fontScale = TABLET_FONT_SCALE)

        val layout = textLayoutOf(composeRule.onNodeWithText("manger", useUnmergedTree = true))

        assertFalse("text of ${layout.multiParagraph.height} px in ${layout.size}", layout.hasVisualOverflow)
    }

    @Test
    fun aPortraitPhoneCutsNoWordOfTheHome() {
        assertNoWordIsCutOnAPortraitPhone(fontScale = 1f)
    }

    @Test
    fun aPortraitPhoneCutsNoWordOfTheHomeWithALargeFont() {
        assertNoWordIsCutOnAPortraitPhone(LARGE_FONT_SCALE)
    }

    private fun assertNoWordIsCutOnAPortraitPhone(fontScale: Float) {
        val words = listOf(LONG_LABEL, "Personnes", "toilettes", "beaucoup", "veux")
        showInWindow(
            DpSize(PORTRAIT_PHONE_WIDTH, PORTRAIT_PHONE_HEIGHT),
            homeWithPictograms { index -> words.getOrElse(index) { "mot$index" } },
            fontScale,
        )

        for (word in words) {
            val layout = textLayoutOf(composeRule.onNodeWithText(word, useUnmergedTree = true))
            assertFalse("$word cut in ${layout.size}", layout.hasVisualOverflow)
        }
    }

    private fun textLayoutOf(text: SemanticsNodeInteraction): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        checkNotNull(text.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action)(layouts)
        return layouts.single()
    }

    private fun bundledPictogramImage() = context.assets.open("pictograms/$BUNDLED_PICTOGRAM_ID.png").use(BitmapFactory::decodeStream).asImageBitmap()

    /** L'accueil standard, un picto dans chaque case ; la première est un dossier. */
    private fun homeWithPictograms(label: (Int) -> String = { index -> "mot$index" }): BoardUiState {
        val rowCount = BoardSize.STANDARD.homeRowCount
        val columnCount = BoardSize.STANDARD.homeColumnCount
        val cells = (0 until rowCount * columnCount).map { index ->
            Cell(
                id = index.toLong(),
                row = index / columnCount,
                column = index % columnCount,
                label = label(index),
                linkedBoardId = if (index == 0) 2 else null,
                pictogramId = BUNDLED_PICTOGRAM_ID,
                category = WordCategory.VERB,
            )
        }
        return homeState.copy(board = DisplayedBoard(id = 1, name = "Accueil", grid = layoutGrid(rowCount, columnCount, cells), canGoBack = false))
    }

    /** Une fenêtre de [size] : la place donnée à l'écran, et la hauteur annoncée qui choisit la barre du haut. */
    private fun showInWindow(size: DpSize, state: BoardUiState, fontScale: Float = 1f) {
        val image = bundledPictogramImage()
        composeRule.setContent {
            SimulatedWindow(size) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    LocalPictogramImages provides { image },
                ) {
                    PapotonsTheme { BoardScreen(state = state, actions = noActions) }
                }
            }
        }
    }

    private fun sentenceCardBounds() = composeRule.onNodeWithContentDescription(context.getString(R.string.message_hint)).getBoundsInRoot()

    @Test
    fun aLandscapePhoneGivesTheGridTheHeightOfALowBarAndPutsEachPictureBesideItsLabel() {
        showInWindow(LANDSCAPE_MEDIUM_PHONE_SIZE, homeWithPictograms())

        assertEquals(COMPACT_SENTENCE_CARD_HEIGHT.value, sentenceCardBounds().height.value, INSET_TOLERANCE_DP)
        val pictograms = composeRule.onAllNodesWithTag(PICTOGRAM_TEST_TAG, useUnmergedTree = true)
        val lastIndex = BoardSize.STANDARD.homeRowCount * BoardSize.STANDARD.homeColumnCount - 1
        for (index in listOf(0, lastIndex)) {
            val cell = cellBounds("mot$index")
            val pictogram = pictograms[index].getBoundsInRoot()
            val label = composeRule.onNodeWithText("mot$index", useUnmergedTree = true).getBoundsInRoot()
            assertTrue(
                "pictogram ${pictogram.height} in cell ${cell.height}",
                pictogram.height.value >= cell.height.value * MIN_WIDE_PICTOGRAM_SHARE,
            )
            assertTrue("label at ${label.left}, pictogram ends at ${pictogram.right}", label.left >= pictogram.right && label.right <= cell.right)
        }
    }

    /** Une marque devant le picto prenait au libellé de quoi écrire « Nourriture » en 12 sp près du même mot en 16. */
    @Test
    fun aLandscapePhoneWritesAFolderNameAsLargeAsTheSameWord() {
        showInWindow(LANDSCAPE_MEDIUM_PHONE_SIZE, homeWithPictograms { index -> if (index <= 1) LONG_LABEL else "mot$index" })

        val labels = composeRule.onAllNodesWithText(LONG_LABEL, useUnmergedTree = true)
        val (folderLine, wordLine) = (0..1).map { index -> textLayoutOf(labels[index]).let { it.getLineBottom(0) - it.getLineTop(0) } }
        assertEquals(wordLine, folderLine, LINE_HEIGHT_TOLERANCE_PX)
        // Le contour épais dit le dossier.
        composeRule.onNodeWithTag(FOLDER_MARK_TEST_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun aLandscapePhoneSentencePutsEachPictureBeforeItsWord() {
        showInWindow(LANDSCAPE_MEDIUM_PHONE_SIZE, homeState.copy(message = persistentListOf(SentenceToken("oui", persistentListOf(BUNDLED_PICTURE)))))

        val card = composeRule.onNodeWithContentDescription("oui").getBoundsInRoot()
        val pictogram = composeRule.onNodeWithTag(PICTOGRAM_TEST_TAG, useUnmergedTree = true).getBoundsInRoot()
        val word = composeRule.onNodeWithText("oui", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("word at ${word.left}, pictogram ends at ${pictogram.right}", word.left >= pictogram.right)
        assertTrue("pictogram ${pictogram.top}..${pictogram.bottom} in ${card.top}..${card.bottom}", pictogram.top >= card.top && pictogram.bottom <= card.bottom)
    }

    @Test
    fun aLowBarKeepsEveryAlertAsAnIcon() {
        showInWindow(LANDSCAPE_MEDIUM_PHONE_SIZE, homeState.copy(speechStatus = SpeechStatus.LanguageMissing, isMuted = true, hasLostBoards = true))

        for (alert in listOf(R.string.speech_language_missing, R.string.volume_muted_alert, R.string.lost_boards_alert)) {
            composeRule.onNodeWithContentDescription(context.getString(alert)).assertIsDisplayed()
        }
        // Écrite, l'alerte serait rognée dans la barre basse dès que la police grandit.
        composeRule.onNodeWithText(context.getString(R.string.speech_language_missing), useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun aLandscapeTabletKeepsItsTopBarAndItsPicturesAboveTheLabels() {
        showInWindow(LANDSCAPE_TABLET_SIZE, homeWithPictograms())

        assertEquals(REGULAR_SENTENCE_CARD_HEIGHT.value, sentenceCardBounds().height.value, INSET_TOLERANCE_DP)
        val pictogram = composeRule.onAllNodesWithTag(PICTOGRAM_TEST_TAG, useUnmergedTree = true)[0].getBoundsInRoot()
        val label = composeRule.onNodeWithText("mot0", useUnmergedTree = true).getBoundsInRoot()
        assertTrue("label at ${label.top}, pictogram ends at ${pictogram.bottom}", label.top >= pictogram.bottom)
    }

    @Test
    fun aCellDoesNotMoveWhenItsPictogramArrives() {
        val image = bundledPictogramImage()
        val withPictogram = homeState.copy(
            board = checkNotNull(homeState.board).copy(
                grid = layoutGrid(2, 3, cells.map { it.copy(pictogramId = BUNDLED_PICTOGRAM_ID, category = WordCategory.NOUN) }),
            ),
        )
        var isDecoded by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(LocalPictogramImages provides { if (isDecoded) image else null }) {
                PapotonsTheme { BoardScreen(state = withPictogram, actions = noActions) }
            }
        }
        // Le libellé, pas la case : la case a la même taille quoi qu'elle contienne.
        fun labelBounds() = composeRule.onNodeWithText("Manger", useUnmergedTree = true).getBoundsInRoot()
        val beforeDecoding = labelBounds()

        isDecoded = true

        composeRule.onAllNodesWithTag(PICTOGRAM_TEST_TAG, useUnmergedTree = true)[0].assertIsDisplayed()
        assertEquals(beforeDecoding, labelBounds())
    }

    @Test
    fun aFolderMarkNeverCoversItsPictogram() {
        val image = context.assets.open("pictograms/$BUNDLED_PICTOGRAM_ID.png").use(BitmapFactory::decodeStream).asImageBitmap()
        val folder = Cell(id = 1, row = 0, column = 0, label = "Manger", linkedBoardId = 2, pictogramId = BUNDLED_PICTOGRAM_ID, category = WordCategory.NOUN)
        val state = homeState.copy(board = checkNotNull(homeState.board).copy(grid = layoutGrid(2, 3, listOf(folder))))
        composeRule.setContent {
            CompositionLocalProvider(LocalPictogramImages provides { image }) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions) }
            }
        }

        val mark = composeRule.onNodeWithTag(FOLDER_MARK_TEST_TAG, useUnmergedTree = true).getBoundsInRoot()
        val pictogram = composeRule.onNodeWithTag(PICTOGRAM_TEST_TAG, useUnmergedTree = true).getBoundsInRoot()

        assertTrue("mark ends at ${mark.bottom}, pictogram starts at ${pictogram.top}", mark.bottom <= pictogram.top)
    }

    /**
     * Case plate (accueil d'une tablette couchée) : le picto centré passe à côté de la marque du coin, il
     * ne descend pas sous elle. Descendu, il ne restait presque rien de lui.
     */
    @Test
    fun aFolderPictogramInAFlatCellKeepsTheSizeOfAWordPictogram() {
        showInWindow(LANDSCAPE_TABLET_SIZE, homeWithPictograms())

        val pictograms = composeRule.onAllNodesWithTag(PICTOGRAM_TEST_TAG, useUnmergedTree = true)
        val folderPictogram = pictograms[0].getBoundsInRoot()
        val wordPictogram = pictograms[1].getBoundsInRoot()
        val mark = composeRule.onNodeWithTag(FOLDER_MARK_TEST_TAG, useUnmergedTree = true).getBoundsInRoot()

        assertTrue("cell must be flat for this test: ${folderPictogram.width} x ${folderPictogram.height}", folderPictogram.width > folderPictogram.height)
        assertEquals(wordPictogram.height.value, folderPictogram.height.value, CENTER_TOLERANCE_DP)
        // L'image remplit sa zone et dessine un carré centré (ContentScale.Fit) : c'est lui que la marque ne doit pas toucher.
        val side = minOf(folderPictogram.width, folderPictogram.height)
        val drawnLeft = (folderPictogram.left + folderPictogram.right) / 2 - side / 2
        val drawnTop = (folderPictogram.top + folderPictogram.bottom) / 2 - side / 2
        val overlaps = mark.left < drawnLeft + side && drawnLeft < mark.right && mark.top < drawnTop + side && drawnTop < mark.bottom
        assertFalse("mark $mark covers the drawn pictogram at ($drawnLeft, $drawnTop), side $side", overlaps)
    }

    @Test
    fun aTextOnlyLabelIsCenteredInItsCell() {
        composeRule.setContent { PapotonsTheme { BoardScreen(state = homeState, actions = noActions) } }

        val cell = cellBounds("je")
        val label = composeRule.onNodeWithText("je", useUnmergedTree = true).getBoundsInRoot()

        assertEquals((cell.left + cell.right).value / 2, (label.left + label.right).value / 2, CENTER_TOLERANCE_DP)
        assertEquals((cell.top + cell.bottom).value / 2, (label.top + label.bottom).value / 2, CENTER_TOLERANCE_DP)
    }

    /**
     * Le prénom est un bouton, qui dit le mode et ouvre la liste des personnes ; entrer dans le mode
     * accompagnant ou en sortir ne déplace ni case ni onglet (invariant 3).
     */
    @Test
    fun theFirstNameOpensThePeopleListAndTellsTheModeWithoutMovingACellOrATab() {
        var profileClicks = 0
        val screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD), Screen(1000, "Maison", BoardSize.LARGE_CELLS))
        val userMode = homeState.copy(board = checkNotNull(homeState.board).copy(screens = screens))
        val caregiverMode = userMode.copy(caregiverSession = CaregiverSession(caregiverId = 2))
        var state by mutableStateOf(userMode)
        composeRule.setContent {
            PapotonsTheme { BoardScreen(state = state, actions = noActions.copy(onProfileClick = { profileClicks++ }), profileName = "Léo") }
        }
        // The tabs, not their row: the « + » of caregiver mode lengthens the row after them.
        fun tabBounds(name: String) = composeRule.onNode(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).getBoundsInRoot()
        fun layout() = listOf(cellBounds("je"), cellBounds("Manger"), tabBounds("Accueil"), tabBounds("Maison"))
        val original = layout()
        val name = composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_profile_description, "Léo"))
        name.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, context.getString(R.string.caregiver_mode_off)))
        name.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

        name.performClick()
        assertEquals(1, profileClicks)
        state = caregiverMode

        name.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, context.getString(R.string.caregiver_mode_on)))
        assertEquals("caregiver mode", original, layout())
        state = userMode
        assertEquals("back to the user mode", original, layout())
    }

    @Test
    fun aMessageWordIsCenteredUnderItsPictogram() {
        val image = context.assets.open("pictograms/$BUNDLED_PICTOGRAM_ID.png").use(BitmapFactory::decodeStream).asImageBitmap()
        // Un mot plus large que son picto : c'est le cas où un alignement à gauche se verrait.
        val state = homeState.copy(message = persistentListOf(SentenceToken("aujourd'hui", persistentListOf(BUNDLED_PICTURE))))
        composeRule.setContent {
            CompositionLocalProvider(LocalPictogramImages provides { image }) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions) }
            }
        }

        val pictogram = composeRule.onNodeWithTag(PICTOGRAM_TEST_TAG, useUnmergedTree = true).getBoundsInRoot()
        val label = composeRule.onNodeWithText("aujourd'hui", useUnmergedTree = true).getBoundsInRoot()

        assertTrue("pictogram ${pictogram.height}", pictogram.height.value > 0f)
        // Sinon un mot aligné à gauche serait aussi « centré » : le test ne verrait rien.
        assertTrue("label ${label.width}, pictogram ${pictogram.width}", label.width > pictogram.width)
        assertTrue("label starts at ${label.top}, pictogram ends at ${pictogram.bottom}", pictogram.bottom <= label.top)
        assertEquals((pictogram.left + pictogram.right).value / 2, (label.left + label.right).value / 2, CENTER_TOLERANCE_DP)
    }

    /** Les écrans sont dans la barre du bas, d'épaisseur fixe : créer le deuxième ne déplace aucune case (invariant 3). */
    @Test
    fun aSecondScreenDoesNotMoveTheCells() {
        val home = checkNotNull(homeState.board)
        var state by mutableStateOf(homeState.copy(board = home.copy(screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD)))))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions, profileName = "Léo") } }
        val original = cellBounds("Manger")

        state = homeState.copy(board = home.copy(screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD), Screen(1000, "Maison", BoardSize.LARGE_CELLS))))

        composeRule.onNodeWithText("Maison").assertIsDisplayed()
        assertEquals(original, cellBounds("Manger"))
    }

    /**
     * Centrés sur la barre quand ils tiennent, même quand un long prénom occupe la gauche. Sur une tablette :
     * sur un téléphone de 411 dp, deux onglets ne tiennent pas centrés et partent de la réserve gauche.
     */
    @Test
    fun theScreensAreCenteredOnTheBottomBar() {
        val screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD), Screen(1000, "Maison", BoardSize.LARGE_CELLS))
        val twoScreens = homeState.copy(board = checkNotNull(homeState.board).copy(screens = screens))
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(LANDSCAPE_TABLET_SIZE)) {
                PapotonsTheme { BoardScreen(state = twoScreens, actions = noActions, profileName = "Marie-Charlotte Dupont-Lefèvre") }
            }
        }

        val rowBounds = composeRule.onNode(isScreenTabRow).getBoundsInRoot()
        // The simulated window starts at the root's left edge and overflows the device on the right.
        val windowCenter = composeRule.onRoot().getBoundsInRoot().left + LANDSCAPE_TABLET_SIZE.width / 2

        assertEquals(windowCenter.value, ((rowBounds.left + rowBounds.right) / 2).value, CENTER_TOLERANCE_DP)
    }

    /** On a phone the row starts at the left reserve, which counts the Keyboard even while editing hides it. */
    @Test
    fun startingToEditMovesNoScreenTab() {
        val screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD), Screen(1000, "Maison", BoardSize.LARGE_CELLS))
        val twoScreens = homeState.copy(board = checkNotNull(homeState.board).copy(screens = screens))
        var state by mutableStateOf(twoScreens)
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(PORTRAIT_PHONE_WIDTH, PORTRAIT_PHONE_HEIGHT))) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions, profileName = "Léo") }
            }
        }
        val original = composeRule.onNode(isScreenTabRow).getBoundsInRoot()

        state = twoScreens.copy(isEditing = true)

        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_open)).assertDoesNotExist()
        assertEquals(original, composeRule.onNode(isScreenTabRow).getBoundsInRoot())
    }

    /** Un seul écran : aucun onglet, la grille garde toute sa place. */
    @Test
    fun aSingleScreenShowsNoTabs() {
        val oneScreen = homeState.copy(board = checkNotNull(homeState.board).copy(screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD))))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = oneScreen, actions = noActions) } }

        composeRule.onNode(isScreenTabRow).assertDoesNotExist()
    }

    /** Deux écrans : leurs onglets, l'ouvert marqué ; en toucher un l'ouvre. */
    @Test
    fun twoScreensShowTheirTabsAndATabOpensItsScreen() {
        val chosen = mutableListOf<Long>()
        val screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD), Screen(1000, "Maison", BoardSize.LARGE_CELLS))
        // Dans un dossier (grille 2) de « Maison » : l'onglet marqué est celui de l'écran, pas de la grille.
        val inHouseFolder = homeState.copy(board = checkNotNull(homeState.board).copy(id = 2, canGoBack = true, rootId = 1000, screens = screens))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = inHouseFolder, actions = noActions.copy(onScreenChosen = { chosen += it })) } }

        composeRule.onNode(isScreenTabRow).assertExists()
        composeRule.onNodeWithText("Maison").assertIsSelected()
        composeRule.onNodeWithText("Accueil").assertIsNotSelected().performClick()

        assertEquals(listOf(1L), chosen)
    }

    @Test
    fun theBoardNameFollowsTheOpenedBoardForTalkBack() {
        var state by mutableStateOf(homeState)
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions) } }
        composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Accueil")).assertExists()

        state = homeState.copy(board = checkNotNull(homeState.board).copy(name = "Nourriture", canGoBack = true))

        composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Nourriture")).assertExists()
    }

    @Test
    fun theLastWordStaysWhollyVisibleWhenTheSentenceNarrows() {
        val words = (0 until LONG_SENTENCE_WORD_COUNT).map { SentenceToken("mot$it", persistentListOf()) }
        val lastWord = "mot${LONG_SENTENCE_WORD_COUNT - 1}"
        var state by mutableStateOf(homeState.copy(message = words.toImmutableList()))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions) } }
        fun lastWordBounds() = composeRule.onNodeWithText(lastWord, useUnmergedTree = true).getBoundsInRoot()
        val wholeWord = lastWordBounds()

        // Ouvrir un dossier fait apparaître Retour et Accueil, qui prennent de la largeur à la phrase.
        state = state.copy(board = checkNotNull(homeState.board).copy(canGoBack = true))
        composeRule.waitForIdle()

        assertEquals(wholeWord.width, lastWordBounds().width)
    }

    @Test
    fun aNarrowBarKeepsEveryButtonReachable() {
        // Worst case for width: smallest window with home and « ? », folder open, speech down, long sentence.
        val words = (0 until LONG_SENTENCE_WORD_COUNT).map { SentenceToken("mot$it", persistentListOf()) }
        val state = homeState.copy(
            board = checkNotNull(homeState.board).copy(canGoBack = true),
            message = words.toImmutableList(),
            speechStatus = SpeechStatus.Unavailable,
        )
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(BOTH_NAVIGATION_BUTTONS_MIN_BAR_WIDTH, PORTRAIT_PHONE_HEIGHT))) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions) }
            }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.board_home)).assertIsDisplayed()
        val question = composeRule.onNodeWithContentDescription(context.getString(R.string.message_question)).getBoundsInRoot()
        val deleteLast = composeRule.onNodeWithContentDescription(context.getString(R.string.message_delete_last)).getBoundsInRoot()
        val clear = composeRule.onNodeWithContentDescription(context.getString(R.string.message_clear)).getBoundsInRoot()
        val alertLabel = context.getString(R.string.speech_unavailable)
        val alert = composeRule.onNode(hasText(alertLabel) or hasContentDescription(alertLabel)).getBoundsInRoot()
        val more = moreButton().getBoundsInRoot()

        // Collés, un appui qui tremble sur « Effacer le dernier mot » viderait toute la phrase.
        assertTrue("delete ends at ${deleteLast.right}, clear starts at ${clear.left}", clear.left - deleteLast.right >= TARGET_SPACING)
        assertTrue("question ends at ${question.right}, delete starts at ${deleteLast.left}", deleteLast.left - question.right >= TARGET_SPACING)
        // Between the alert and « ? », the sentence, touched to say it, keeps at least one target.
        assertTrue(
            "alert ends at ${alert.right}, question starts at ${question.left}",
            question.left - alert.right >= CHILD_BUTTON_MIN_WIDTH + TARGET_SPACING * 2,
        )
        assertTrue("More top ${more.top} must be below the top bar (clear bottom ${clear.bottom})", more.top >= clear.bottom)
        assertEquals(clear.width, deleteLast.width)
    }

    @Test
    fun aPhoneAtMaximumZoomKeepsTheSentenceTouchableInAFolder() {
        // Téléphone de 360 dp au zoom d'affichage maximal : environ 320 dp. Dossier, voix en panne, phrase longue.
        val words = (0 until LONG_SENTENCE_WORD_COUNT).map { SentenceToken("mot$it", persistentListOf()) }
        val state = homeState.copy(
            board = checkNotNull(homeState.board).copy(canGoBack = true),
            message = words.toImmutableList(),
            speechStatus = SpeechStatus.Unavailable,
        )
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(MAXIMUM_ZOOM_PHONE_WIDTH, PORTRAIT_PHONE_HEIGHT))) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions) }
            }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.board_back)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.board_home)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(context.getString(R.string.message_question)).assertDoesNotExist()
        val sentence = composeRule.onNodeWithContentDescription(words.joinToString(" ") { it.text }).getBoundsInRoot()
        val clear = composeRule.onNodeWithContentDescription(context.getString(R.string.message_clear)).getBoundsInRoot()
        assertTrue("sentence is ${sentence.width} wide", sentence.width >= CHILD_BUTTON_MIN_WIDTH)
        assertTrue("clear ends at ${clear.right}", clear.right <= MAXIMUM_ZOOM_PHONE_WIDTH)
    }

    @Test
    fun aPhoneWithALargeFontKeepsTheFolderEditableAndDoneReachable() {
        assertFolderTitleKeepsATarget(PORTRAIT_PHONE_WIDTH, LARGE_FONT_SCALE, isMuted = false)
    }

    // « Terminer » en icône d'un côté de la borne, écrit de l'autre : le titre garde sa cible.
    @Test
    fun aCommonPhoneWithAnAlertKeepsTheFolderEditableAndDoneReachable() {
        assertFolderTitleKeepsATarget(COMMON_PHONE_WIDTH, fontScale = 1f, isMuted = true)
    }

    @Test
    fun aWidePhoneWithAnAlertKeepsTheFolderEditableAndDoneReachable() {
        assertFolderTitleKeepsATarget(WIDE_PHONE_WIDTH, fontScale = 1f, isMuted = true)
    }

    @Test
    fun aPhoneAtTheHomeThresholdKeepsTheFolderEditableAndDoneReachable() {
        assertFolderTitleKeepsATarget(BOTH_NAVIGATION_BUTTONS_MIN_BAR_WIDTH, fontScale = 1f, isMuted = false)
    }

    /**
     * En édition dans un dossier au nom long : entre la dernière icône de gauche et « Terminer », la
     * place d'une cible pour le titre. Pas sa largeur : celle d'un `IconButton` écrasé reste de 40 dp.
     */
    private fun assertFolderTitleKeepsATarget(width: Dp, fontScale: Float, isMuted: Boolean) {
        val folderName = "Nourriture et boissons du goûter"
        val state = homeState.copy(
            isEditing = true,
            isMuted = isMuted,
            board = checkNotNull(homeState.board).copy(name = folderName, canGoBack = true),
        )
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.WindowSize(DpSize(width, PORTRAIT_PHONE_HEIGHT)) then DeviceConfigurationOverride.FontScale(fontScale),
            ) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions) }
            }
        }

        val leftmost = when {
            isMuted -> R.string.volume_muted_alert
            width >= BOTH_NAVIGATION_BUTTONS_MIN_BAR_WIDTH -> R.string.board_home
            else -> R.string.board_back
        }
        val left = composeRule.onNodeWithContentDescription(context.getString(leftmost)).getBoundsInRoot()
        val done = composeRule.onNode(
            hasText(context.getString(R.string.edit_done)) or hasContentDescription(context.getString(R.string.edit_done)),
        ).getBoundsInRoot()
        composeRule.onNodeWithContentDescription(context.getString(R.string.edit_folder_description, folderName)).assertIsDisplayed()
        assertTrue(
            "title room is ${done.left - left.right} at $width",
            done.left - left.right >= CHILD_BUTTON_MIN_WIDTH + TARGET_SPACING * 2,
        )
        assertTrue("done ends at ${done.right} at $width", done.right <= width)
    }

    @Test
    fun aPhoneWithANormalFontKeepsDoneWrittenInAFolder() {
        // « Terminer », seule sortie de l'édition, reste écrit en entrant dans un dossier.
        val state = homeState.copy(
            isEditing = true,
            board = checkNotNull(homeState.board).copy(name = "Nourriture et boissons du goûter", canGoBack = true),
        )
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(PORTRAIT_PHONE_WIDTH, PORTRAIT_PHONE_HEIGHT))) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions) }
            }
        }

        val done = composeRule.onNodeWithText(context.getString(R.string.edit_done)).getBoundsInRoot()
        assertTrue("done ends at ${done.right}", done.right <= PORTRAIT_PHONE_WIDTH)
    }

    @Test
    fun aPhoneAtTheQuestionThresholdKeepsBackTheQuestionButtonAndATouchableSentence() {
        assertTopBarAt(QUESTION_BUTTON_MIN_BAR_WIDTH, hasHomeButton = false, hasQuestionButton = true)
    }

    @Test
    fun aPhoneJustBelowTheQuestionThresholdDropsTheQuestionButton() {
        assertTopBarAt(QUESTION_BUTTON_MIN_BAR_WIDTH - 1.dp, hasHomeButton = false, hasQuestionButton = false)
    }

    @Test
    fun aPhoneJustBelowTheHomeThresholdKeepsOnlyBackAndTheQuestionButton() {
        assertTopBarAt(BOTH_NAVIGATION_BUTTONS_MIN_BAR_WIDTH - 1.dp, hasHomeButton = false, hasQuestionButton = true)
    }

    @Test
    fun aPhoneAtTheHomeThresholdKeepsBothNavigationButtonsTheQuestionButtonAndATouchableSentence() {
        assertTopBarAt(BOTH_NAVIGATION_BUTTONS_MIN_BAR_WIDTH, hasHomeButton = true, hasQuestionButton = true)
    }

    @Test
    fun aCaregiverPhoneAtTheShortcutThresholdKeepsModifyAndATouchableSentence() {
        assertTopBarAt(EDIT_SHORTCUT_MIN_BAR_WIDTH, hasHomeButton = false, hasQuestionButton = false, isCaregiverMode = true)
        editShortcut().assertIsDisplayed()
    }

    @Test
    fun aCaregiverPhoneJustBelowTheShortcutThresholdLeavesModifyToTheSettings() {
        assertTopBarAt(EDIT_SHORTCUT_MIN_BAR_WIDTH - 1.dp, hasHomeButton = false, hasQuestionButton = false, isCaregiverMode = true)
        editShortcut().assertDoesNotExist()
    }

    /** Folder, speech down, long sentence: the worst case at [width]. */
    private fun assertTopBarAt(width: Dp, hasHomeButton: Boolean, hasQuestionButton: Boolean, isCaregiverMode: Boolean = false) {
        val words = (0 until LONG_SENTENCE_WORD_COUNT).map { SentenceToken("mot$it", persistentListOf()) }
        val state = homeState.copy(
            board = checkNotNull(homeState.board).copy(canGoBack = true),
            message = words.toImmutableList(),
            speechStatus = SpeechStatus.Unavailable,
            caregiverSession = if (isCaregiverMode) CaregiverSession(caregiverId = null) else null,
        )
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(width, PORTRAIT_PHONE_HEIGHT))) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions) }
            }
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.board_back)).assertIsDisplayed()
        val home = composeRule.onNodeWithContentDescription(context.getString(R.string.board_home))
        if (hasHomeButton) home.assertIsDisplayed() else home.assertDoesNotExist()
        val sentence = composeRule.onNodeWithContentDescription(words.joinToString(" ") { it.text }).getBoundsInRoot()
        val deleteLast = composeRule.onNodeWithContentDescription(context.getString(R.string.message_delete_last)).getBoundsInRoot()
        val clear = composeRule.onNodeWithContentDescription(context.getString(R.string.message_clear)).getBoundsInRoot()
        assertTrue("sentence is ${sentence.width} wide at $width", sentence.width >= CHILD_BUTTON_MIN_WIDTH)
        assertTrue("clear ends at ${clear.right} at $width", clear.right <= width)
        val questionNode = composeRule.onNodeWithContentDescription(context.getString(R.string.message_question))
        if (hasQuestionButton) {
            val question = questionNode.getBoundsInRoot()
            assertTrue("question starts at ${question.left}, sentence ends at ${sentence.right}", question.left >= sentence.right)
            assertTrue("question ends at ${question.right}, delete starts at ${deleteLast.left}", deleteLast.left - question.right >= TARGET_SPACING)
            assertEquals(clear.width.value, question.width.value, INSET_TOLERANCE_DP)
        } else {
            questionNode.assertDoesNotExist()
        }
    }

    @Test
    fun touchingTheSentenceSaysItAndEachEraseButtonDoesItsOwnJob() {
        var spoken = 0
        var asked = 0
        var deleted = 0
        var cleared = 0
        val actions = noActions.copy(onSpeakMessage = { spoken++ }, onAskQuestion = { asked++ }, onDeleteLastWord = { deleted++ }, onClearMessage = { cleared++ })
        val state = homeState.copy(message = persistentListOf(SentenceToken("je", persistentListOf()), SentenceToken("veux", persistentListOf())))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = actions) } }

        val speakLabel = context.getString(R.string.message_speak)
        val sentence = composeRule.onNodeWithContentDescription("je veux")
        // TalkBack annonce l'action « Dire la phrase » sur la carte.
        sentence.assert(SemanticsMatcher("says the sentence") { it.config.getOrNull(SemanticsActions.OnClick)?.label == speakLabel })
        sentence.performClick()
        // Par l'action d'accessibilité aussi (TalkBack, contacteur), pas seulement au toucher.
        sentence.performSemanticsAction(SemanticsActions.OnClick)
        val question = composeRule.onNodeWithContentDescription(context.getString(R.string.message_question)).assertIsEnabled()
        repeat(3) { question.performClick() }
        val deleteLast = composeRule.onNodeWithContentDescription(context.getString(R.string.message_delete_last)).assertIsEnabled()
        deleteLast.performClick()
        deleteLast.performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.message_clear)).assertIsEnabled().performClick()

        // Asymmetric counts: swapping two buttons shows.
        assertEquals(listOf(2, 3, 2, 1), listOf(spoken, asked, deleted, cleared))
    }

    @Test
    fun theChildButtonsAreAnnouncedAsButtonsAndTheEraseButtonsWaitForAWord() {
        val state = homeState.copy(board = checkNotNull(homeState.board).copy(canGoBack = true))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions) } }
        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

        composeRule.onNodeWithContentDescription(context.getString(R.string.board_back)).assert(isButton)
        composeRule.onNodeWithContentDescription(context.getString(R.string.message_question)).assert(isButton).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription(context.getString(R.string.message_delete_last)).assert(isButton).assertIsNotEnabled()
        composeRule.onNodeWithContentDescription(context.getString(R.string.message_clear)).assertIsNotEnabled()
    }

    @Test
    fun screenTabsAreSpacedAndWideEnough() {
        // Un nom d'une lettre : la pastille garde la largeur d'une cible.
        val screens = persistentListOf(Screen(1, "A", BoardSize.STANDARD), Screen(1000, "Maison", BoardSize.LARGE_CELLS))
        val state = homeState.copy(board = checkNotNull(homeState.board).copy(screens = screens))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions) } }

        val first = composeRule.onNodeWithText("A").getBoundsInRoot()
        val house = composeRule.onNodeWithText("Maison").getBoundsInRoot()

        assertTrue("tabs ${first.right} → ${house.left}", house.left - first.right >= TARGET_SPACING)
        assertTrue("tab is ${first.width} wide", first.width >= CHILD_BUTTON_MIN_WIDTH)
    }

    @Test
    fun manyScreenTabsKeepAwayFromMore() {
        // Assez d'écrans aux noms longs pour que la rangée prenne toute sa place, sur un téléphone.
        val screens = (0 until MANY_SCREENS).map { Screen(1000L + it, "Écran au nom très long $it", BoardSize.STANDARD) }.toImmutableList()
        val state = homeState.copy(board = checkNotNull(homeState.board).copy(screens = screens))
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(PORTRAIT_PHONE_WIDTH, PORTRAIT_PHONE_HEIGHT))) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions) }
            }
        }

        val row = composeRule.onNode(isScreenTabRow).getBoundsInRoot()
        val more = moreButton().getBoundsInRoot()

        assertTrue("tabs end at ${row.right}, More starts at ${more.left}", more.left - row.right >= TARGET_SPACING)
    }

    @Test
    fun theMutedAlertRaisesTheVolume() {
        var raiseCount = 0
        val actions = noActions.copy(onMutedAlertClick = { raiseCount++ })
        composeRule.setContent { PapotonsTheme { BoardScreen(state = homeState.copy(isMuted = true), actions = actions) } }

        composeRule.onNodeWithContentDescription(context.getString(R.string.volume_muted_alert)).performClick()

        assertEquals(1, raiseCount)
    }

    @Test
    fun anAlertThatComesOrGoesNeverMovesTheMessageButtons() {
        // Son coupé détecté en disant la phrase, puis remonté par l'appui : le second appui au même
        // endroit ne doit ni effacer un mot ni vider la phrase.
        var state by mutableStateOf(homeState.copy(message = persistentListOf(SentenceToken("je", persistentListOf()))))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions) } }
        fun buttons() = listOf(R.string.message_question, R.string.message_delete_last, R.string.message_clear)
            .map { composeRule.onNodeWithContentDescription(context.getString(it)).getBoundsInRoot() }
        val withoutAlert = buttons()

        state = state.copy(isMuted = true)
        composeRule.onNodeWithContentDescription(context.getString(R.string.volume_muted_alert)).assertIsDisplayed()
        assertEquals("alert appearing", withoutAlert, buttons())

        state = state.copy(isMuted = false)
        composeRule.waitForIdle()
        assertEquals("alert vanishing", withoutAlert, buttons())
    }

    @Test
    fun aNarrowBarWithEveryAlertShowsOnlyTheMostImportant() {
        // L'émulateur fait 411 dp : barre étroite. Dossier ouvert, phrase longue, toutes les alertes.
        val words = (0 until LONG_SENTENCE_WORD_COUNT).map { SentenceToken("mot$it", persistentListOf()) }
        val state = homeState.copy(
            board = checkNotNull(homeState.board).copy(canGoBack = true),
            message = words.toImmutableList(),
            speechStatus = SpeechStatus.LanguageMissing,
            isMuted = true,
            hasLostBoards = true,
        )
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions) } }

        val clear = composeRule.onNodeWithContentDescription(context.getString(R.string.message_clear)).getBoundsInRoot()
        val muted = composeRule.onNodeWithContentDescription(context.getString(R.string.volume_muted_alert)).getBoundsInRoot()
        val more = moreButton().getBoundsInRoot()
        composeRule.onNodeWithContentDescription(context.getString(R.string.lost_boards_alert)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(context.getString(R.string.speech_language_missing)).assertDoesNotExist()

        val question = composeRule.onNodeWithContentDescription(context.getString(R.string.message_question)).getBoundsInRoot()
        assertTrue("muted alert ends at ${muted.right}, question starts at ${question.left}", muted.right <= question.left)
        assertTrue("More top ${more.top} must be below the top bar (clear bottom ${clear.bottom})", more.top >= clear.bottom)
    }

    @Test
    fun aWideBarWithEveryAlertKeepsEveryButtonReachable() {
        // Le pire cas en barre large : à peine assez pour écrire l'alerte de voix, dossier ouvert,
        // phrase longue, voix française manquante, son coupé, grilles perdues.
        val words = (0 until LONG_SENTENCE_WORD_COUNT).map { SentenceToken("mot$it", persistentListOf()) }
        val state = homeState.copy(
            board = checkNotNull(homeState.board).copy(canGoBack = true),
            message = words.toImmutableList(),
            speechStatus = SpeechStatus.LanguageMissing,
            isMuted = true,
            hasLostBoards = true,
        )
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(WIDE_BAR_WIDTH, WIDE_BAR_HEIGHT))) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions) }
            }
        }

        val question = composeRule.onNodeWithContentDescription(context.getString(R.string.message_question)).getBoundsInRoot()
        val deleteLast = composeRule.onNodeWithContentDescription(context.getString(R.string.message_delete_last)).getBoundsInRoot()
        val clear = composeRule.onNodeWithContentDescription(context.getString(R.string.message_clear)).getBoundsInRoot()
        val speech = composeRule.onNodeWithText(context.getString(R.string.speech_language_missing)).getBoundsInRoot()
        val muted = composeRule.onNodeWithContentDescription(context.getString(R.string.volume_muted_alert)).getBoundsInRoot()
        val lost = composeRule.onNodeWithContentDescription(context.getString(R.string.lost_boards_alert)).getBoundsInRoot()
        val more = moreButton().getBoundsInRoot()

        assertTrue("delete ends at ${deleteLast.right}, clear starts at ${clear.left}", clear.left - deleteLast.right >= TARGET_SPACING)
        assertTrue("voice alert ends at ${speech.right}, muted starts at ${muted.left}", muted.left - speech.right >= TARGET_SPACING)
        assertTrue("muted ends at ${muted.right}, lost boards starts at ${lost.left}", lost.left - muted.right >= TARGET_SPACING)
        assertTrue("lost boards ends at ${lost.right}, question starts at ${question.left}", lost.right <= question.left)
        assertTrue("question ends at ${question.right}, delete starts at ${deleteLast.left}", deleteLast.left - question.right >= TARGET_SPACING)
        assertTrue("More top ${more.top} must be below the top bar (clear bottom ${clear.bottom})", more.top >= clear.bottom)
        // Densité forcée : arrondis au millième de dp près.
        assertEquals(clear.width.value, deleteLast.width.value, WIDTH_TOLERANCE_DP)
    }

    @Test
    fun columnsStayLeftToRightInARightToLeftLanguage() {
        composeRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                PapotonsTheme { BoardScreen(state = homeState, actions = noActions) }
            }
        }

        assertTrue(cellBounds("je").left < cellBounds("Manger").left)
    }

    @Test
    fun inPortraitTheAdultBarIsBelowTheGrid() {
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(PORTRAIT_PHONE_WIDTH, PORTRAIT_PHONE_HEIGHT))) {
                PapotonsTheme { BoardScreen(state = homeState, actions = noActions, profileName = "Léo") }
            }
        }

        assertAdultBarBelow(cellBounds("Manger"))
        composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_profile_description, "Léo")).assertIsDisplayed()
    }

    /** Téléphone couché, grandes cases : la barre reste en bas (plus de rail), sous la dernière ligne. */
    @Test
    fun inLandscapeTheAdultBarStaysBelowTheGrid() {
        val largeCells = (0 until LARGE_CELLS_ROWS * LARGE_CELLS_COLUMNS).map { index ->
            Cell(id = index + 1L, row = index / LARGE_CELLS_COLUMNS, column = index % LARGE_CELLS_COLUMNS, label = "c$index", linkedBoardId = null)
        }
        val state = homeState.copy(board = DisplayedBoard(id = 13, name = "Grandes cases", grid = layoutGrid(LARGE_CELLS_ROWS, LARGE_CELLS_COLUMNS, largeCells), canGoBack = false))
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(LANDSCAPE_PHONE_WIDTH, LANDSCAPE_PHONE_HEIGHT))) {
                PapotonsTheme { BoardScreen(state = state, actions = noActions, profileName = "Léo") }
            }
        }

        assertAdultBarBelow(cellBounds("c${LARGE_CELLS_ROWS * LARGE_CELLS_COLUMNS - 1}"))
    }

    private fun assertAdultBarBelow(lastCell: DpRect) {
        val more = moreButton().getBoundsInRoot()
        assertTrue("More top ${more.top}, last cell bottom ${lastCell.bottom}", more.top >= lastCell.bottom)
    }

    /** The Bureau entry calls its own action, gated (greyed but touchable) or not: the check is decided higher up. */
    @Test
    fun theLeaveEntryCallsItsActionEvenWhenGated() {
        var leaveClicks = 0
        var settingsClicks = 0
        var isLeaveGated by mutableStateOf(true)
        val actions = noActions.copy(onLeaveClick = { leaveClicks++ }, onSettingsClick = { settingsClicks++ })
        composeRule.setContent { PapotonsTheme { BoardScreen(state = homeState, actions = actions, isLeaveGated = isLeaveGated) } }
        val leaveEntry = composeRule.onNodeWithText(context.getString(R.string.adult_bar_leave))
        val gated = hasStateDescription(context.getString(R.string.adult_bar_leave_gated_state))

        moreButton().performClick()
        leaveEntry.assert(gated).performClick()
        leaveEntry.assertDoesNotExist()
        isLeaveGated = false
        moreButton().performClick()
        leaveEntry.assert(!gated).performClick()

        assertEquals(2, leaveClicks)
        assertEquals(0, settingsClicks)
    }

    /**
     * The menu rests on the bar, its right edge on More's, two target spacings above More, and is read after
     * the bar. More is its 48 dp touch target, the box the bar places, not the 40 dp button drawn inside,
     * which is all its semantics bounds cover.
     */
    @Test
    fun theAdultMenuOpensAboveMore() {
        composeRule.setContent { PapotonsTheme { BoardScreen(state = homeState, actions = noActions) } }
        val (more, roundingTolerance) = with(composeRule.density) {
            val touchTarget = moreButton().fetchSemanticsNode().touchBoundsInRoot
            DpRect(touchTarget.left.toDp(), touchTarget.top.toDp(), touchTarget.right.toDp(), touchTarget.bottom.toDp()) to TOUCH_TARGET_ROUNDING_PX.toDp().value
        }

        moreButton().performClick()
        val settings = composeRule.onNodeWithText(context.getString(R.string.settings_open)).getBoundsInRoot()
        val leave = composeRule.onNodeWithText(context.getString(R.string.adult_bar_leave)).getBoundsInRoot()

        assertTrue("settings bottom ${settings.bottom}, leave top ${leave.top}", settings.bottom <= leave.top)
        assertTrue("leave bottom ${leave.bottom}, More top ${more.top}", (more.top - leave.bottom).value >= (TARGET_SPACING * 2).value - WIDTH_TOLERANCE_DP)
        assertEquals(more.right.value, leave.right.value, roundingTolerance)
        composeRule.onNode(isAdultMenu).assert(SemanticsMatcher.expectValue(SemanticsProperties.IsTraversalGroup, true))
        composeRule.onNode(isAdultMenu).assert(SemanticsMatcher.expectValue(SemanticsProperties.TraversalIndex, 1f))
    }

    /** With the menu open the grid is under the scrim: a touch where a cell answers does nothing and keeps the menu. */
    @Test
    fun theScrimTakesTheTouchesOfTheGrid() {
        var cellClicks = 0
        composeRule.setContent { PapotonsTheme { BoardScreen(state = homeState, actions = noActions.copy(onCellClick = { cellClicks++ })) } }
        val cell = cellBounds("Manger")
        val touchCell = {
            composeRule.onRoot().performTouchInput {
                click(Offset(((cell.left + cell.right) / 2).toPx(), ((cell.top + cell.bottom) / 2).toPx()))
            }
        }
        touchCell()
        assertEquals("the touch must reach the cell while the menu is closed", 1, cellClicks)

        moreButton().performClick()
        composeRule.onNodeWithText("Manger").assertDoesNotExist()
        val menu = composeRule.onNode(isAdultMenu).getBoundsInRoot()
        val cellCenterY = (cell.top + cell.bottom) / 2
        assertTrue("the cell centre must be outside the menu, or the menu would take the touch", cellCenterY < menu.top || cellCenterY > menu.bottom)
        touchCell()

        assertEquals(1, cellClicks)
        composeRule.onNodeWithText(context.getString(R.string.settings_open)).assertIsDisplayed()
    }

    /** The bottom bar's targets stay live with the menu open: they close it, then act. */
    @Test
    fun theBottomBarClosesTheMenuThenActs() {
        var chosenScreen: Long? = null
        var settingsClicks = 0
        var keyboardClicks = 0
        var profileClicks = 0
        val screens = persistentListOf(Screen(1, "Accueil", BoardSize.STANDARD), Screen(2, "École", BoardSize.STANDARD))
        val state = homeState.copy(board = checkNotNull(homeState.board).copy(screens = screens))
        val actions = noActions.copy(
            onScreenChosen = { chosenScreen = it },
            onSettingsClick = { settingsClicks++ },
            onKeyboardClick = { keyboardClicks++ },
            onProfileClick = { profileClicks++ },
        )
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = actions, profileName = "Léo") } }
        val settingsEntry = composeRule.onNodeWithText(context.getString(R.string.settings_open))

        moreButton().performClick()
        composeRule.onNodeWithText("École").performClick()
        settingsEntry.assertDoesNotExist()
        moreButton().performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_open)).performClick()
        settingsEntry.assertDoesNotExist()
        moreButton().performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.adult_bar_profile_description, "Léo")).performClick()
        settingsEntry.assertDoesNotExist()
        moreButton().performClick()
        settingsEntry.performClick()
        settingsEntry.assertDoesNotExist()

        assertEquals(2L, chosenScreen)
        assertEquals(1, keyboardClicks)
        assertEquals(1, profileClicks)
        assertEquals(1, settingsClicks)
    }

    /** The keyboard takes the place of the grid, the bar keeps its thickness: closed again, no cell has moved. */
    @Test
    fun openingAndClosingTheKeyboardMovesNoCell() {
        var state by mutableStateOf(homeState)
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions, profileName = "Léo") } }
        val original = cellBounds("Manger")
        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_open)).assertIsDisplayed()

        state = homeState.copy(keyboard = KeyboardInput())
        composeRule.onNodeWithTag(KEYBOARD_TEST_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("Manger").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_close)).assertIsDisplayed()

        state = homeState
        assertEquals(original, cellBounds("Manger"))
    }

    @Test
    fun theKeyboardButtonIsHiddenWhileEditing() {
        composeRule.setContent { PapotonsTheme { BoardScreen(state = homeState.copy(isEditing = true), actions = noActions) } }

        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_open)).assertDoesNotExist()
    }

    /** A phone, font doubled, as many long screen names as fit: the button stays whole, away from the first tab. */
    @Test
    fun theKeyboardButtonKeepsAwayFromTheScreenTabs() {
        val screens = (0 until MANY_SCREENS).map { Screen(1000L + it, "Écran au nom très long $it", BoardSize.STANDARD) }.toImmutableList()
        val state = homeState.copy(board = checkNotNull(homeState.board).copy(screens = screens))
        composeRule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(DpSize(PORTRAIT_PHONE_WIDTH, PORTRAIT_PHONE_HEIGHT))) {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, LARGE_FONT_SCALE)) {
                    PapotonsTheme { BoardScreen(state = state, actions = noActions, profileName = "Marie-Charlotte Dupont-Lefèvre") }
                }
            }
        }

        val button = composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_open)).getBoundsInRoot()
        val row = composeRule.onNode(isScreenTabRow).getBoundsInRoot()

        assertTrue("button is ${button.width} wide", button.width >= CHILD_BUTTON_MIN_WIDTH)
        assertTrue("button ends at ${button.right}, tabs start at ${row.left}", row.left - button.right >= TARGET_SPACING)
    }

    /** Letters, a long press for the accent, then validate: the word reaches the sentence once, whole. */
    @Test
    fun aWordTypedWithAnAccentReachesTheSentence() {
        val words = mutableListOf<Pair<String, Boolean>>()
        val switches = mutableListOf<KeyboardLayout>()
        setKeyboardContent(words) { it.copy(onSwitchKeyboardLayout = { layout -> switches += layout }) }
        val validate = composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_validate))
        validate.assertIsNotEnabled()

        for (letter in "caf") composeRule.onNodeWithContentDescription(letter.toString()).performClick()
        composeRule.onNodeWithContentDescription("e").performTouchInput { longClick() }
        // The variants row starts with an « e » too: the letter pressed is the one that says so.
        composeRule.onAllNodesWithContentDescription("e").filterToOne(hasStateDescription(context.getString(R.string.keyboard_accents_shown))).assertExists()
        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_e_acute)).performClick()

        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_word_description, "café")).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_switch_to_alphabetical_description)).performClick()
        assertEquals(listOf(KeyboardLayout.AZERTY), switches)
        validate.performClick()

        assertEquals(listOf("café" to true), words)
        composeRule.onNodeWithTag(KEYBOARD_TEST_TAG).assertDoesNotExist()
    }

    @Test
    fun spaceSendsTheWordKeepsTheKeyboardAndEmptiesTheInput() {
        val words = mutableListOf<Pair<String, Boolean>>()
        setKeyboardContent(words)
        val space = composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_space_description))
        val delete = composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_delete_letter))
        fun assertWord(text: String) = composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_word_description, text)).assertIsDisplayed()

        for (key in "cat") composeRule.onNodeWithContentDescription(key.toString()).performClick()
        delete.performClick()
        assertWord("ca")
        composeRule.onNodeWithContentDescription("e").performTouchInput { longClick() }
        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_close_accents)).performClick()
        composeRule.onNodeWithContentDescription("1").assertIsDisplayed()
        delete.performClick()
        space.performClick()

        assertEquals(listOf("ca" to false), words)
        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_word_empty)).assertIsDisplayed()
        space.assertIsNotEnabled()
        delete.assertIsNotEnabled()
        composeRule.onNodeWithTag(KEYBOARD_TEST_TAG).assertIsDisplayed()
    }

    /** The board with its keyboard open, standing in for the view model: the sent words land in [words]. */
    private fun setKeyboardContent(words: MutableList<Pair<String, Boolean>>, extraActions: (BoardActions) -> BoardActions = { it }) {
        var state by mutableStateOf(homeState.copy(keyboard = KeyboardInput()))
        val actions = noActions.copy(
            onKeyboardInput = { change -> state = state.copy(keyboard = state.keyboard?.let(change)) },
            onTypedWord = { closes ->
                state.keyboard?.word?.let { words += it to closes }
                state = state.copy(keyboard = if (closes) null else KeyboardInput())
            },
        )
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = extraActions(actions)) } }
    }

    /** Hidden on a landscape phone, the status bar comes back over the board (dialog); in split screen and on a tablet, its room is kept, even before it is back. */
    @Test
    fun theStatusBarComingBackOnALandscapePhoneMovesNoCell() {
        lateinit var view: View
        lateinit var activity: Activity
        var statusBarTop = 0
        var isInMultiWindow by mutableStateOf(false)
        var windowSize by mutableStateOf(LANDSCAPE_MEDIUM_PHONE_SIZE)
        composeRule.setContent {
            view = LocalView.current
            activity = checkNotNull(LocalActivity.current)
            statusBarTop = WindowInsets.statusBars.getTop(LocalDensity.current)
            DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(windowSize)) {
                PapotonsTheme { BoardScreen(state = homeState, actions = noActions, isInMultiWindow = isInMultiWindow) }
            }
        }
        // Same precautions as theNavigationBarComingBackMovesNoCell, so that the injected insets hold.
        composeRule.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(activity.window, false) }
        composeRule.waitUntil {
            statusBarTop == checkNotNull(ViewCompat.getRootWindowInsets(view)).getInsets(WindowInsetsCompat.Type.statusBars()).top
        }
        fun setStatusBar(isVisible: Boolean, fullHeightPx: Int = STATUS_BAR_HEIGHT_PX) {
            val heightPx = if (isVisible) fullHeightPx else 0
            val insets = WindowInsetsCompat.Builder(checkNotNull(ViewCompat.getRootWindowInsets(view)))
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, heightPx, 0, 0))
                .setInsetsIgnoringVisibility(WindowInsetsCompat.Type.statusBars(), Insets.of(0, fullHeightPx, 0, 0))
                .setVisible(WindowInsetsCompat.Type.statusBars(), isVisible)
                .build()
            composeRule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, insets) }
            composeRule.waitForIdle()
            assertEquals("injected status bar", heightPx, statusBarTop)
        }
        setStatusBar(isVisible = false)
        val original = cellBounds("Manger")

        setStatusBar(isVisible = true)
        assertEquals("status bar back", original, cellBounds("Manger"))

        isInMultiWindow = true
        composeRule.waitForIdle()
        assertTrue("room kept in split screen", cellBounds("Manger").top > original.top)

        isInMultiWindow = false
        windowSize = LANDSCAPE_TABLET_SIZE
        setStatusBar(isVisible = true)
        val tablet = cellBounds("Manger")
        setStatusBar(isVisible = false)
        assertEquals("status bar not back yet on a tablet", tablet, cellBounds("Manger"))
        setStatusBar(isVisible = true, fullHeightPx = 0)
        assertTrue("room kept on a tablet", tablet.top > cellBounds("Manger").top)
    }

    /**
     * La barre de navigation masquée revient par-dessus (glissement, modale, clavier) : son encart ne
     * déplace aucune case. En écran partagé, Android ne la masque pas : sa place est réservée.
     */
    @Test
    fun theNavigationBarComingBackMovesNoCell() {
        lateinit var view: View
        lateinit var activity: Activity
        var statusBarTop = 0
        var navigationBarBottom = 0
        var isInMultiWindow by mutableStateOf(false)
        composeRule.setContent {
            view = LocalView.current
            activity = checkNotNull(LocalActivity.current)
            statusBarTop = WindowInsets.statusBars.getTop(LocalDensity.current)
            navigationBarBottom = WindowInsets.navigationBars.getBottom(LocalDensity.current)
            PapotonsTheme { BoardScreen(state = homeState, actions = noActions, isInMultiWindow = isInMultiWindow) }
        }
        // Bord à bord comme l'appli : avant Android 15, l'activité du test ne l'est pas, et la barre d'état
        // des encarts injectés plus bas arriverait en plus de la barre de navigation.
        composeRule.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(activity.window, false) }
        // Android renvoie ses encarts plus tard, hors de ce que suit le test : ils écraseraient ceux injectés.
        composeRule.waitUntil {
            statusBarTop == checkNotNull(ViewCompat.getRootWindowInsets(view)).getInsets(WindowInsetsCompat.Type.statusBars()).top
        }
        val original = cellBounds("Manger")
        val more = moreButton().getBoundsInRoot()
        // Les encarts du moment (barre d'état, encoche), plus la barre de navigation.
        val navigationBar = WindowInsetsCompat.Builder(checkNotNull(ViewCompat.getRootWindowInsets(view)))
            // En bas comme sur une tablette ; sur le côté comme sur un téléphone couché à trois boutons.
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, NAVIGATION_BAR_HEIGHT_PX, NAVIGATION_BAR_HEIGHT_PX))
            .setVisible(WindowInsetsCompat.Type.navigationBars(), true)
            .build()

        composeRule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, navigationBar) }
        composeRule.waitForIdle()
        assertEquals("navigation bar shown", original, cellBounds("Manger"))

        isInMultiWindow = true
        composeRule.waitForIdle()
        val reservedMore = moreButton().getBoundsInRoot()
        // Exactement la barre injectée : preuve qu'elle est bien arrivée jusqu'à l'écran. Avant Android 11,
        // la compatibilité la borne à la vraie barre, déjà là : c'est elle qui arrive.
        val arrivedBar = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) NAVIGATION_BAR_HEIGHT_PX else navigationBarBottom
        assertTrue("no navigation bar", arrivedBar > 0)
        val navigationBarHeight = with(composeRule.density) { arrivedBar.toDp() }
        assertEquals(navigationBarHeight.value, (more.bottom - reservedMore.bottom).value, INSET_TOLERANCE_DP)
    }

    /** Une grille qui ne se charge pas ne doit pas fermer l'accès aux Réglages (sauvegarde, utilisateurs). */
    @Test
    fun theSettingsStayReachableWhileTheGridLoads() {
        composeRule.setContent { PapotonsTheme { BoardScreen(state = homeState.copy(board = null), actions = noActions) } }

        moreButton().performClick()
        composeRule.onNodeWithText(context.getString(R.string.settings_open)).assertIsDisplayed()
        // Opened now, the first board would close it at once.
        composeRule.onNodeWithContentDescription(context.getString(R.string.keyboard_open)).assertDoesNotExist()
    }

    private fun editShortcut() = composeRule.onNode(
        hasText(context.getString(R.string.edit_shortcut)) or hasContentDescription(context.getString(R.string.edit_open)),
    )

    @Test
    fun modifyShowsInCaregiverModeOnlyAndStartsEditing() {
        var started = 0
        var state by mutableStateOf(homeState)
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions.copy(onStartEditing = { started++ })) } }

        editShortcut().assertDoesNotExist()
        state = homeState.copy(caregiverSession = CaregiverSession(caregiverId = null))
        editShortcut().performClick()
        assertEquals(1, started)

        state = state.copy(isEditing = true)
        editShortcut().assertDoesNotExist()
    }

    /** One menu at a time: More closes the apps list it would cover. */
    @Test
    fun theAppsButtonOpensItsListAndMoreClosesIt() {
        val apps = AppsUiState(apps = persistentListOf(AppLink("com.example.drawing", minutes = 15)))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = homeState, actions = noActions, appsState = apps) } }
        val appsList = composeRule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, context.getString(R.string.apps_menu_title)))

        composeRule.onNodeWithContentDescription(context.getString(R.string.apps_open)).performClick()
        appsList.assertExists()

        moreButton().performClick()
        appsList.assertDoesNotExist()
        composeRule.onNode(isAdultMenu).assertExists()

        composeRule.onNodeWithContentDescription(context.getString(R.string.apps_open)).performClick()
        composeRule.onNode(isAdultMenu and !SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, context.getString(R.string.apps_menu_title))).assertDoesNotExist()
        appsList.assertExists()
    }

    private fun stateWithScreens(count: Int, isCaregiverMode: Boolean): BoardUiState {
        val screens = (1..count).map { Screen(it.toLong(), "Écran $it", BoardSize.STANDARD) }.toImmutableList()
        return homeState.copy(
            board = checkNotNull(homeState.board).copy(screens = screens),
            caregiverSession = if (isCaregiverMode) CaregiverSession(caregiverId = null) else null,
        )
    }

    private fun plusButton() = composeRule.onNodeWithContentDescription(context.getString(R.string.screen_add))

    @Test
    fun thePlusOffersOneMoreScreenUpToTheCap() {
        var added = 0
        var state by mutableStateOf(stateWithScreens(MAX_SCREENS - 1, isCaregiverMode = true))
        composeRule.setContent { PapotonsTheme { BoardScreen(state = state, actions = noActions.copy(onAddScreen = { added++ })) } }

        plusButton().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, added)

        state = stateWithScreens(MAX_SCREENS, isCaregiverMode = true)
        plusButton().assertDoesNotExist()
    }

    @Test
    fun theChildNeverSeesThePlus() {
        composeRule.setContent { PapotonsTheme { BoardScreen(state = stateWithScreens(2, isCaregiverMode = false), actions = noActions) } }

        plusButton().assertDoesNotExist()
    }
}
