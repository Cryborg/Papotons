package com.wobblebot.papotons.ui.board

import com.wobblebot.papotons.data.board.BoardEntity
import com.wobblebot.papotons.data.board.CellEntity
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.grammar.ConjugationTable
import com.wobblebot.papotons.grammar.Conjugations
import com.wobblebot.papotons.grammar.FakeConjugations
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

private const val OTHER_PROFILE_ID = 2L

/** With the option on, the first verb takes the person of its subject, on the line, in the voice and in the history. */
@OptIn(ExperimentalCoroutinesApi::class)
class VerbAgreementTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val speaker = FakeSpeaker()
    private val labels = listOf("il" to "PEOPLE", "je" to "PEOPLE", "veux" to "VERB", "ouvrir" to "VERB")
    private val dao = FakeBoardDao(
        boards = listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 1, columnCount = labels.size, profileId = FIRST_PROFILE_ID, screenPosition = 0)),
        cells = labels.mapIndexed { index, (label, category) ->
            CellEntity(id = index + 1L, boardId = HOME_BOARD_ID, row = 0, column = index, label = label, linkedBoardId = null, pictogramId = null, category = category)
        },
        profiles = listOf(ProfileEntity(FIRST_PROFILE_ID, "Léo", startBoardId = null), ProfileEntity(OTHER_PROFILE_ID, "Zoé", startBoardId = null)),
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

    private suspend fun TestScope.startViewModel(agrees: Boolean = true, conjugations: Conjugations = FakeConjugations()): BoardViewModel {
        // Through the repository and its profiles: a column the mapping forgets would leave the option off.
        repository.setAgreesVerbsWithSubject(FIRST_PROFILE_ID, agrees)
        return startBoardViewModel(repository, speaker, conjugations)
    }

    @Test
    fun `with the option off the words stay as touched`() = runTest(dispatcher) {
        val viewModel = startViewModel(agrees = false)

        viewModel.touch("il", "veux")

        assertEquals(listOf("il", "veux"), viewModel.line())
        assertEquals(listOf("il", "veux"), speaker.spoken)
    }

    @Test
    fun `the line and the voice say the agreed verb`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.touch("il", "veux")
        viewModel.onSpeakMessage()

        assertEquals(listOf("il", "veut"), viewModel.line())
        assertEquals(listOf("il", "veut", "il veut"), speaker.spoken)
    }

    @Test
    fun `the touched words are kept, so turning the option off brings them back`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.touch("il", "veux")

        repository.setAgreesVerbsWithSubject(FIRST_PROFILE_ID, false)

        assertEquals(listOf("il", "veux"), viewModel.line())
        viewModel.onSpeakMessage()
        assertEquals("il veux", speaker.spoken.last())
    }

    /** Opposite options, then swapped: an option read from any user but the open one shows one way or the other. */
    @Test
    fun `the option is the open user's`() = runTest(dispatcher) {
        repository.setAgreesVerbsWithSubject(OTHER_PROFILE_ID, false)
        val viewModel = startViewModel()
        viewModel.touch("il", "veux")
        assertEquals(listOf("il", "veut"), viewModel.line())

        repository.setAgreesVerbsWithSubject(FIRST_PROFILE_ID, false)
        repository.setAgreesVerbsWithSubject(OTHER_PROFILE_ID, true)

        assertEquals(listOf("il", "veux"), viewModel.line())
    }

    @Test
    fun `the voice says the agreed word alone, the line elides before it`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.touch("je", "ouvrir")

        assertEquals(listOf("j'ouvre"), viewModel.line())
        assertEquals(listOf("je", "ouvre"), speaker.spoken)
    }

    @Test
    fun `a form taken in the forms page stays as chosen`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.touch("il")

        viewModel.onCellLongClick(viewModel.shownCell("veux"))
        viewModel.onVerbFormClick("voulais")

        assertEquals(listOf("il", "voulais"), viewModel.line())
    }

    @Test
    fun `the sentences already said agree as the line does`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.touch("il", "veux")

        viewModel.onSpeakMessage()

        assertEquals(listOf("il", "veut"), viewModel.uiState.value.sentenceHistory.single().words.map { it.text })
        repository.setAgreesVerbsWithSubject(FIRST_PROFILE_ID, false)
        assertEquals(listOf("il", "veux"), viewModel.uiState.value.sentenceHistory.single().words.map { it.text })
    }

    @Test
    fun `a sentence touched before the table is read agrees once it is`() = runTest(dispatcher) {
        val table = CompletableDeferred<ConjugationTable>()
        val viewModel = startViewModel(conjugations = object : Conjugations {
            override suspend fun table() = table.await()
        })
        viewModel.touch("il", "veux")
        assertEquals(listOf("il", "veux"), viewModel.line())

        table.complete(FakeConjugations().table())

        assertEquals(listOf("il", "veut"), viewModel.line())
    }
}
