package com.wobblebot.papotons.ui.board

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.board.BoardEntity
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.CellEntity
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.grammar.FakeConjugations
import com.wobblebot.papotons.keyboard.KeyboardInput
import com.wobblebot.papotons.speech.OnlineQuestionsStore
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File

private const val DRINKS_ID = 2L
private const val FRUITS_ID = 3L

/** IDEE-6 (slice): with the option on, a word taken in a folder brings the screen back to its root. */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeAfterFolderWordTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val speaker = FakeSpeaker()
    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { filesDir } answers { File("build/tmp/no-files") }
    }
    private val dao = FakeBoardDao(
        boards = listOf(
            BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 1, columnCount = 2, profileId = FIRST_PROFILE_ID, screenPosition = 0),
            BoardEntity(id = DRINKS_ID, name = "boissons", rowCount = 1, columnCount = 3, profileId = FIRST_PROFILE_ID),
            BoardEntity(id = FRUITS_ID, name = "fruits", rowCount = 1, columnCount = 1, profileId = FIRST_PROFILE_ID),
        ),
        cells = listOf(
            CellEntity(id = 1, boardId = HOME_BOARD_ID, row = 0, column = 0, label = "je", linkedBoardId = null, pictogramId = null, category = null),
            CellEntity(id = 2, boardId = HOME_BOARD_ID, row = 0, column = 1, label = "boissons", linkedBoardId = DRINKS_ID, pictogramId = null, category = null),
            CellEntity(id = 3, boardId = DRINKS_ID, row = 0, column = 0, label = "eau", linkedBoardId = null, pictogramId = null, category = null),
            CellEntity(id = 4, boardId = DRINKS_ID, row = 0, column = 1, label = "ai", linkedBoardId = null, pictogramId = null, category = "VERB"),
            CellEntity(id = 5, boardId = DRINKS_ID, row = 0, column = 2, label = "fruits", linkedBoardId = FRUITS_ID, pictogramId = null, category = null),
            CellEntity(id = 6, boardId = FRUITS_ID, row = 0, column = 0, label = "pomme", linkedBoardId = null, pictogramId = null, category = null),
        ),
        profiles = listOf(ProfileEntity(FIRST_PROFILE_ID, "Léo", startBoardId = null)),
    )
    private val repository = BoardRepository(dao, FakePreferences(), context).also { it.fileDispatcher = dispatcher }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun TestScope.startViewModel(returnsHome: Boolean = true): BoardViewModel {
        // Through the repository and its profiles: a column the mapping forgets would leave the option off.
        repository.setReturnsHomeAfterFolderWord(FIRST_PROFILE_ID, returnsHome)
        val viewModel = BoardViewModel(
            repository,
            speaker,
            FakeMediaVolume(),
            FakeArasaacClient(),
            FakePictogramStore(),
            FakePhotoStore(),
            FakeConjugations(),
            OnlineQuestionsStore(FakePreferences()),
            SavedStateHandle(),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun BoardViewModel.cell(label: String) = checkNotNull(uiState.value.board).grid.flatten().filterNotNull().first { it.label == label }

    private fun BoardViewModel.touch(vararg labels: String) = labels.forEach { onCellClick(cell(it)) }

    private fun BoardViewModel.boardId() = uiState.value.board?.id

    private fun BoardViewModel.line() = uiState.value.message.map { it.text }

    @Test
    fun `a word of a folder is said, then the screen goes back to its root`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.touch("boissons", "eau")

        assertEquals(HOME_BOARD_ID, viewModel.boardId())
        assertEquals(listOf("eau"), speaker.spoken)
        assertEquals(listOf("eau"), viewModel.line())
    }

    @Test
    fun `with the option off the folder stays open`() = runTest(dispatcher) {
        val viewModel = startViewModel(returnsHome = false)

        viewModel.touch("boissons", "eau")

        assertEquals(DRINKS_ID, viewModel.boardId())
    }

    @Test
    fun `a word of the root stays on the root, and a folder in a folder opens`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.touch("je", "boissons", "fruits")

        assertEquals(FRUITS_ID, viewModel.boardId())
        assertEquals(listOf("je"), viewModel.line())
    }

    @Test
    fun `a word two folders deep goes back to the root, not to the folder above`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.touch("boissons", "fruits", "pomme")

        assertEquals(HOME_BOARD_ID, viewModel.boardId())
        viewModel.onBack()
        assertEquals(HOME_BOARD_ID, viewModel.boardId())
    }

    @Test
    fun `a form of a verb taken in a folder goes back to the root`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.touch("boissons")
        viewModel.onCellLongClick(viewModel.cell("ai"))

        viewModel.onVerbFormClick("ai eu")

        assertEquals(HOME_BOARD_ID, viewModel.boardId())
        assertEquals(listOf("ai eu"), viewModel.line())
    }

    @Test
    fun `a word typed on the keyboard opened from a folder keeps the folder`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.touch("boissons")
        viewModel.onKeyboardClick()
        viewModel.onKeyboardInput { KeyboardInput("chocolat") }

        viewModel.onTypedWord(closesKeyboard = true)

        assertEquals(DRINKS_ID, viewModel.boardId())
    }
}
