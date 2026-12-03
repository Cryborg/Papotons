package com.wobblebot.papotons.ui.board

import android.database.SQLException
import com.wobblebot.papotons.data.board.BoardEntity
import com.wobblebot.papotons.data.board.CellEntity
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.history.MAX_HISTORY_SENTENCES
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.grammar.SentenceWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val SECOND_PROFILE_ID = 2L
private const val SECOND_HOME_ID = 20L
private const val SECOND_SCREEN_ID = 30L

/** The sentences said, per user, newest first, and the photos they keep alive. */
@OptIn(ExperimentalCoroutinesApi::class)
class SentenceHistoryTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val speaker = FakeSpeaker()
    private val dao = FakeBoardDao(
        boards = listOf(
            BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 1, columnCount = 3, profileId = FIRST_PROFILE_ID, screenPosition = 0),
            BoardEntity(id = SECOND_HOME_ID, name = "home", rowCount = 1, columnCount = 1, profileId = SECOND_PROFILE_ID, screenPosition = 0),
            BoardEntity(id = SECOND_SCREEN_ID, name = "famille", rowCount = 1, columnCount = 1, profileId = FIRST_PROFILE_ID, screenPosition = 1),
        ),
        cells = listOf(
            CellEntity(id = 1, boardId = HOME_BOARD_ID, row = 0, column = 0, label = "je", linkedBoardId = null, pictogramId = 10, category = null),
            CellEntity(id = 2, boardId = HOME_BOARD_ID, row = 0, column = 1, label = "veux", linkedBoardId = null, pictogramId = null, category = "VERB"),
            CellEntity(id = 3, boardId = HOME_BOARD_ID, row = 0, column = 2, label = "maman", linkedBoardId = null, pictogramId = null, category = null, photoFile = "maman.jpg"),
            CellEntity(id = 4, boardId = SECOND_HOME_ID, row = 0, column = 0, label = "papa", linkedBoardId = null, pictogramId = null, category = null, photoFile = "papa.jpg"),
            CellEntity(id = 5, boardId = SECOND_SCREEN_ID, row = 0, column = 0, label = "mamie", linkedBoardId = null, pictogramId = null, category = null, photoFile = "mamie.jpg"),
        ),
        profiles = listOf(ProfileEntity(FIRST_PROFILE_ID, "Léo", startBoardId = null), ProfileEntity(SECOND_PROFILE_ID, "Anna", startBoardId = null)),
    )
    private val repository = fixtureRepository(dao, dispatcher)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.startViewModel() = startBoardViewModel(repository, speaker)

    private fun BoardViewModel.say(vararg labels: String) {
        onClearMessage()
        touch(*labels)
        onSpeakMessage()
    }

    private fun BoardViewModel.history(): List<String> = uiState.value.sentenceHistory.map { sentence -> sentence.words.joinToString(" ") { it.text } }

    @Test
    fun `a sentence said goes at the head of the history`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.say("je", "veux")
        viewModel.say("maman")

        assertEquals(listOf("maman", "je veux"), viewModel.history())
    }

    @Test
    fun `a sentence said again moves to the head instead of repeating`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.say("je")
        viewModel.say("veux")
        viewModel.say("maman")

        viewModel.say("je")

        assertEquals(listOf("je", "maman", "veux"), viewModel.history())
    }

    @Test
    fun `past the limit the oldest sentence drops`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        repeat(MAX_HISTORY_SENTENCES + 1) { index -> repository.recordSentence(FIRST_PROFILE_ID, listOf(SentenceWord("mot$index", null, null))) }

        val history = viewModel.history()

        assertEquals(MAX_HISTORY_SENTENCES, history.size)
        assertEquals("mot$MAX_HISTORY_SENTENCES", history.first())
        assertEquals("mot1", history.last())
    }

    @Test
    fun `the same text with another picture is another sentence`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        repository.recordSentence(FIRST_PROFILE_ID, listOf(SentenceWord("chat", null, Picture.Pictogram(1))))
        repository.recordSentence(FIRST_PROFILE_ID, listOf(SentenceWord("chat", null, Picture.Pictogram(2))))

        assertEquals(listOf("chat", "chat"), viewModel.history())
    }

    @Test
    fun `a sentence chosen replaces the line without being said`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.say("je", "veux")
        viewModel.onClearMessage()
        viewModel.touch("maman")
        val spokenBefore = speaker.spoken.toList()

        viewModel.onHistorySentenceChosen(viewModel.uiState.value.sentenceHistory.single().id)

        assertEquals(listOf("je", "veux"), viewModel.uiState.value.message.map { it.text })
        assertEquals(spokenBefore, speaker.spoken)
    }

    @Test
    fun `a sentence removed leaves the others in order`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.say("je")
        viewModel.say("veux")
        viewModel.say("maman")

        viewModel.onHistorySentenceRemoved(viewModel.uiState.value.sentenceHistory[1].id)

        assertEquals(listOf("maman", "je"), viewModel.history())
    }

    @Test
    fun `each user has their own history`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.say("je", "veux")

        repository.switchProfile(SECOND_PROFILE_ID)

        assertTrue(viewModel.history().isEmpty())
        viewModel.say("papa")
        assertEquals(listOf("papa"), viewModel.history())
    }

    @Test
    fun `a history that cannot be written never stops the sentence`() = runTest(dispatcher) {
        dao.historyWriteFailure = SQLException("connection is closed")
        val viewModel = startViewModel()

        viewModel.say("je", "veux")

        assertEquals(listOf("je veux"), speaker.spoken.filter { it.contains(' ') })
        assertTrue(viewModel.history().isEmpty())
    }

    @Test
    fun `a photo only the history shows is not deleted with its cell`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        repository.recordSentence(FIRST_PROFILE_ID, listOf(SentenceWord("maman", null, Picture.Photo("maman.jpg"))))
        val photoCell = checkNotNull(repository.observeBoard(HOME_BOARD_ID).first()).cells.single { it.label == "maman" }

        val toDelete = repository.deleteCell(photoCell, HOME_BOARD_ID, openRootBoardId = HOME_BOARD_ID)

        assertTrue(toDelete.isEmpty())
    }

    @Test
    fun `a photo no sentence shows is deleted with its cell`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        repository.recordSentence(FIRST_PROFILE_ID, listOf(SentenceWord("je", null, Picture.Pictogram(10))))
        val photoCell = checkNotNull(repository.observeBoard(HOME_BOARD_ID).first()).cells.single { it.label == "maman" }

        val toDelete = repository.deleteCell(photoCell, HOME_BOARD_ID, openRootBoardId = HOME_BOARD_ID)

        assertEquals(listOf("maman.jpg"), toDelete)
    }

    @Test
    fun `deleting a user takes their history with them`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        repository.recordSentence(SECOND_PROFILE_ID, listOf(SentenceWord("papa", null, null)))

        repository.deleteProfile(SECOND_PROFILE_ID)

        assertTrue(repository.observeSentenceHistory(SECOND_PROFILE_ID).first().isEmpty())
        assertTrue(dao.historyWords.value.isEmpty())
    }

    @Test
    fun `a photo replaced in its cell but shown by the history is not deleted`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        repository.recordSentence(FIRST_PROFILE_ID, listOf(SentenceWord("maman", null, Picture.Photo("maman.jpg"))))
        val photoCell = checkNotNull(repository.observeBoard(HOME_BOARD_ID).first()).cells.single { it.label == "maman" }

        val toDelete = repository.updateCell(photoCell, CellContent("maman", pictogramId = 5, category = null, photoFile = null, spokenText = null))

        assertNull(toDelete)
    }

    @Test
    fun `a screen deleted keeps the photo the history shows`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        repository.recordSentence(FIRST_PROFILE_ID, listOf(SentenceWord("mamie", null, Picture.Photo("mamie.jpg"))))

        assertTrue(repository.deleteScreen(SECOND_SCREEN_ID).isEmpty())
    }

    @Test
    fun `a user deleted keeps the photos another user's history shows`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        repository.recordSentence(FIRST_PROFILE_ID, listOf(SentenceWord("papa", null, Picture.Photo("papa.jpg"))))

        assertTrue(repository.deleteProfile(SECOND_PROFILE_ID).isEmpty())
    }

    @Test
    fun `a history that cannot be read deletes no photo, the sweep decides later`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        dao.historyReadFailure = SQLException("connection is closed")
        val photoCell = checkNotNull(repository.observeBoard(HOME_BOARD_ID).first()).cells.single { it.label == "maman" }

        val toDelete = repository.deleteCell(photoCell, HOME_BOARD_ID, openRootBoardId = HOME_BOARD_ID)

        assertTrue(toDelete.isEmpty())
    }
}
