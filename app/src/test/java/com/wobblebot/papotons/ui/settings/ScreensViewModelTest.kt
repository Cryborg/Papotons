package com.wobblebot.papotons.ui.settings

import android.content.Context
import android.database.sqlite.SQLiteException
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.CellEntity
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.board.MAX_SCREENS
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.ui.board.FakePhotoStore
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

private const val HOUSE_PHOTO = "0a1b2c3d-0000-4000-8000-00000000000c.jpg"
private const val HOME_PHOTO = "0a1b2c3d-0000-4000-8000-00000000000d.jpg"

@OptIn(ExperimentalCoroutinesApi::class)
class ScreensViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { filesDir } answers { File("build/tmp/no-files") }
    }
    private val dao = FakeBoardDao()
    private val repository = BoardRepository(dao, FakePreferences(), context)
    private val photos = FakePhotoStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(): ScreensViewModel = ScreensViewModel(repository, photos).also { viewModel ->
        backgroundScope.launch { viewModel.uiState.collect {} }
    }

    private fun screenIds() = dao.boards.value.filter { it.profileId == FIRST_PROFILE_ID && it.screenPosition != null }.sortedBy { it.screenPosition }.map { it.id }

    /** Une case avec photo posée à une place libre de [boardId]. */
    private suspend fun addPhotoWord(boardId: Long, photo: String) {
        val board = dao.boards.value.single { it.id == boardId }
        val taken = dao.cells.value.filter { it.boardId == boardId }.map { it.row to it.column }.toSet()
        val (row, column) = (0 until board.rowCount).flatMap { row -> (0 until board.columnCount).map { row to it } }.first { it !in taken }
        repository.addWord(boardId, row, column, CellContent("Mamie", null, null, photo, null))
    }

    @Test
    fun `deleting a screen deletes its photos, and only those`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val house = repository.createScreen("Maison", BoardSize.MEDIUM, withCoreVocabulary = true)
        addPhotoWord(house, HOUSE_PHOTO)
        addPhotoWord(HOME_BOARD_ID, HOME_PHOTO)
        val viewModel = viewModel()

        viewModel.onDelete(house)

        assertEquals(listOf(HOUSE_PHOTO), photos.deleted)
        assertEquals(listOf(HOME_BOARD_ID), screenIds())
        assertNull(viewModel.uiState.value.failure)
    }

    @Test
    fun `a failed write is said, and a new try clears it`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val viewModel = viewModel()
        dao.insertFailure = SQLiteException("disk full")

        viewModel.onCreate("Maison", BoardSize.LARGE_CELLS, withCoreVocabulary = true)

        assertEquals(ScreenFailure.NotCreated, viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isWorking)
        dao.insertFailure = null
        viewModel.onCreate("Maison", BoardSize.LARGE_CELLS, withCoreVocabulary = true)
        assertNull(viewModel.uiState.value.failure)
        assertEquals(2, screenIds().size)
    }

    @Test
    fun `a screen gets the core vocabulary only when the adult asks for it`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val viewModel = viewModel()

        viewModel.onCreate("Vide", BoardSize.MEDIUM, withCoreVocabulary = false)
        viewModel.onCreate("Rempli", BoardSize.MEDIUM, withCoreVocabulary = true)

        val (empty, filled) = screenIds().drop(1).map { id -> dao.cells.value.count { it.boardId == id } }
        assertEquals(0, empty)
        assertTrue("$filled cells", filled > 0)
    }

    @Test
    fun `the last screen is not deleted, and the refusal is said`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val viewModel = viewModel()

        viewModel.onDelete(HOME_BOARD_ID)

        assertEquals(ScreenFailure.NotDeleted, viewModel.uiState.value.failure)
        assertEquals(listOf(HOME_BOARD_ID), screenIds())
    }

    @Test
    fun `deleting a screen a folder still opens says to remove that folder`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val house = repository.createScreen("Maison", BoardSize.LARGE_CELLS, withCoreVocabulary = true)
        dao.insertCell(CellEntity(boardId = HOME_BOARD_ID, row = 6, column = 7, label = "door", linkedBoardId = house, pictogramId = null, category = null))
        val viewModel = viewModel()

        viewModel.onDelete(house)

        assertEquals(ScreenFailure.StillLinked, viewModel.uiState.value.failure)
        assertEquals(listOf(HOME_BOARD_ID, house), screenIds())
    }

    @Test
    fun `a screen beyond the limit is refused as one too many`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        repeat(MAX_SCREENS - 1) { repository.createScreen("Écran $it", BoardSize.LARGE_CELLS, withCoreVocabulary = true) }
        val viewModel = viewModel()

        viewModel.onCreate("De trop", BoardSize.LARGE_CELLS, withCoreVocabulary = true)

        assertEquals(ScreenFailure.TooMany, viewModel.uiState.value.failure)
        assertEquals(MAX_SCREENS, screenIds().size)
    }

    /** Liste affichée en retard sur la base : la page rend ses poignées sur un échec, pas sur un déplacement muet. */
    @Test
    fun `a move to the same rank is said as not moved`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val house = repository.createScreen("Maison", BoardSize.LARGE_CELLS, withCoreVocabulary = true)
        val viewModel = viewModel()

        var notMovedCalls = 0
        viewModel.onMove(HOME_BOARD_ID, 0) { notMovedCalls++ }

        assertEquals(1, notMovedCalls)
        assertEquals(ScreenFailure.NotMoved, viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isWorking)
        assertEquals(listOf(HOME_BOARD_ID, house), screenIds())
    }

    /** Deux « Monter » pendant une écriture lente : un seul déplacement, le second ne défait pas le premier. */
    @Test
    fun `a second move while the first is written is ignored`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val house = repository.createScreen("Maison", BoardSize.LARGE_CELLS, withCoreVocabulary = true)
        val viewModel = viewModel()
        val slowWrite = CompletableDeferred<Unit>()
        dao.screenPositionGate = slowWrite

        var notMovedCalls = 0
        viewModel.onMove(house, 0) { notMovedCalls++ }
        assertTrue(viewModel.uiState.value.isWorking)
        // Sans la garde, il repartirait de l'ordre pas encore écrit et remettrait la maison au rang 1.
        viewModel.onMove(house, 1)
        slowWrite.complete(Unit)

        assertEquals(listOf(house, HOME_BOARD_ID), screenIds())
        assertNull(viewModel.uiState.value.failure)
        assertEquals(0, notMovedCalls)
        assertFalse(viewModel.uiState.value.isWorking)
    }

    private fun screenOf(id: Long) = dao.boards.value.single { it.id == id }

    @Test
    fun `an edit writes the name, the size, or both`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val house = repository.createScreen("Maison", BoardSize.LARGE_CELLS, withCoreVocabulary = false)
        val viewModel = viewModel()

        viewModel.onEdit(house, "Chez papi", size = null)
        assertEquals("Chez papi" to (3 to 4), screenOf(house).let { it.name to (it.rowCount to it.columnCount) })

        viewModel.onEdit(house, "Chez papi", BoardSize.MEDIUM)
        assertEquals("Chez papi" to (5 to 6), screenOf(house).let { it.name to (it.rowCount to it.columnCount) })

        viewModel.onEdit(house, "Maison", BoardSize.STANDARD)
        assertEquals("Maison" to (7 to 8), screenOf(house).let { it.name to (it.rowCount to it.columnCount) })
        assertNull(viewModel.uiState.value.failure)
    }

    /** Nom et taille ensemble ou pas du tout : la taille refusée ne laisse pas le nouveau nom. */
    @Test
    fun `a size that does not fit is said, and the name is not changed either`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val house = repository.createScreen("Maison", BoardSize.MEDIUM, withCoreVocabulary = false)
        dao.cells.value += CellEntity(boardId = house, row = 4, column = 0, label = "loin", linkedBoardId = null, pictogramId = null, category = null)
        val viewModel = viewModel()

        viewModel.onEdit(house, "Chez papi", BoardSize.LARGE_CELLS)

        assertEquals(ScreenFailure.DoesNotFit, viewModel.uiState.value.failure)
        assertEquals("Maison" to (5 to 6), screenOf(house).let { it.name to (it.rowCount to it.columnCount) })
        assertEquals(mapOf(BoardSize.LARGE_CELLS to "Maison"), viewModel.blockedSizes(house))
    }

    @Test
    fun `an edit of a screen that is gone is said as not changed`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val viewModel = viewModel()

        viewModel.onEdit(screenId = 424_242, "Fantôme", BoardSize.MEDIUM)

        assertEquals(ScreenFailure.NotChanged, viewModel.uiState.value.failure)
    }

    /** Une lecture qui échoue (ici, un écran disparu) ne plante pas la modale : aucune taille grisée, le refus à l'enregistrement prend le relais. */
    @Test
    fun `blocked sizes that cannot be read are none`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val viewModel = viewModel()

        assertEquals(emptyMap<BoardSize, String>(), viewModel.blockedSizes(screenId = 424_242))
    }
}
