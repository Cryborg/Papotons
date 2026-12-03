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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** MVP-15: with the option on, the words said leave the line at the end of their reading, and only then. */
@OptIn(ExperimentalCoroutinesApi::class)
class ClearSentenceAfterSpeakingTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val speaker = FakeSpeaker()
    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { filesDir } answers { File("build/tmp/no-files") }
    }
    private val dao = FakeBoardDao(
        boards = listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 1, columnCount = 4, profileId = FIRST_PROFILE_ID, screenPosition = 0)),
        cells = listOf("je", "veux", "eau", "ça va ?").mapIndexed { index, label ->
            CellEntity(id = index + 1L, boardId = HOME_BOARD_ID, row = 0, column = index, label = label, linkedBoardId = null, pictogramId = null, category = null)
        },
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

    private suspend fun TestScope.startViewModel(clearsSentence: Boolean = true): BoardViewModel {
        // Through the repository and its profiles: a column the mapping forgets would leave the option off.
        repository.setClearsSentenceAfterSpeaking(FIRST_PROFILE_ID, clearsSentence)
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

    private fun BoardViewModel.touch(vararg labels: String) =
        labels.forEach { label -> onCellClick(checkNotNull(uiState.value.board).grid.flatten().filterNotNull().first { it.label == label }) }

    private fun BoardViewModel.line(): List<String> = uiState.value.message.map { it.text }

    @Test
    fun `a sentence said leaves the line at the end of its reading`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.touch("je", "veux", "eau")

        viewModel.onSpeakMessage()
        assertEquals(listOf("je", "veux", "eau"), viewModel.line())
        speaker.finishSpeaking()

        assertTrue(viewModel.line().isEmpty())
    }

    @Test
    fun `with the option off the sentence stays`() = runTest(dispatcher) {
        val viewModel = startViewModel(clearsSentence = false)
        viewModel.touch("je", "veux", "eau")

        viewModel.onSpeakMessage()
        speaker.finishSpeaking()

        assertEquals(listOf("je", "veux", "eau"), viewModel.line())
    }

    @Test
    fun `a question asked leaves the line at the end of its reading`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.touch("ça va ?")

        viewModel.onSpeakMessage()
        speaker.finishSpeaking()

        assertTrue(viewModel.line().isEmpty())
    }

    @Test
    fun `a word touched during the reading stays, alone`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.touch("je", "veux")
        viewModel.onSpeakMessage()

        viewModel.touch("eau")
        speaker.finishSpeaking()

        assertEquals(listOf("eau"), viewModel.line())
    }

    @Test
    fun `a word erased during the reading keeps the line`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.touch("je", "veux", "eau")
        viewModel.onSpeakMessage()

        viewModel.onDeleteLastWord()
        speaker.finishSpeaking()

        assertEquals(listOf("je", "veux"), viewModel.line())
    }

    @Test
    fun `a sentence of the history chosen during the reading stays whole, even when it starts the same`() = runTest(dispatcher) {
        val viewModel = startViewModel(clearsSentence = false)
        viewModel.touch("je", "veux", "eau")
        viewModel.onSpeakMessage()
        speaker.finishSpeaking()
        repository.setClearsSentenceAfterSpeaking(FIRST_PROFILE_ID, true)
        viewModel.onClearMessage()
        viewModel.touch("je", "veux")
        viewModel.onSpeakMessage()

        viewModel.onHistorySentenceChosen(viewModel.uiState.value.sentenceHistory.last().id)
        speaker.finishSpeaking()

        assertEquals(listOf("je", "veux", "eau"), viewModel.line())
    }
}
