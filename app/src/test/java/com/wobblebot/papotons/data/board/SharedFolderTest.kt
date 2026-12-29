package com.wobblebot.papotons.data.board

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import com.wobblebot.papotons.backup.MAX_CELLS
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.domain.WordCategory
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Un dossier existant posé sur un autre écran : le même, pas une copie (DOSSIER-PARTAGE). */
class SharedFolderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { resources } returns deviceResources(TABLET_SMALLEST_WIDTH_DP)
        every { filesDir } answers { folder.root }
    }

    private val home = BoardEntity(HOME_BOARD_ID, "Accueil", 7, 8, profileId = 1, coreBoardId = HOME_BOARD_ID, screenPosition = 0)
    private val ime = BoardEntity(100, "IME", 3, 4, profileId = 1, coreBoardId = BoardSize.LARGE_CELLS.homeBoardId, screenPosition = 1)
    private val food = BoardEntity(101, "Nourriture", 4, 6, profileId = 1)
    private val fruits = BoardEntity(102, "Fruits", 4, 6, profileId = 1)

    /** Accueil → Nourriture → Fruits (une pomme) ; l'IME n'a qu'un mot. */
    private fun dao(extraBoards: List<BoardEntity> = emptyList(), extraCells: List<CellEntity> = emptyList(), profiles: List<ProfileEntity>? = null) =
        FakeBoardDao(
            listOf(home, ime, food, fruits) + extraBoards,
            listOf(
                cell(1, home, 0, 0, "Nourriture", food).copy(pictogramId = 2_349, photoFile = "food.jpg"),
                cell(2, food, 0, 0, "Fruits", fruits),
                cell(3, fruits, 0, 0, "pomme").copy(photoFile = "pomme.jpg"),
                cell(4, ime, 0, 0, "je"),
            ) + extraCells,
            profiles ?: listOf(ProfileEntity(1, "Léo", startBoardId = null)),
        )

    private fun cell(id: Long, board: BoardEntity, row: Int, column: Int, label: String, linked: BoardEntity? = null) =
        CellEntity(id = id, boardId = board.id, row = row, column = column, label = label, linkedBoardId = linked?.id, pictogramId = null, category = null)

    private fun repository(dao: FakeBoardDao) = BoardRepository(dao, FakePreferences(), context)

    private fun content(label: String) = CellContent(label, null, WordCategory.NOUN, null, null)

    private fun places(dao: FakeBoardDao) = dao.cells.value.associate { it.id to Triple(it.boardId, it.row, it.column) }

    @Test
    fun `a link opens the same board, adds no board and moves no cell`() = runTest {
        val dao = dao()
        val before = places(dao)

        repository(dao).addFolderLink(ime.id, 1, 2, content("Nourriture"), folderBoardId = food.id)

        val link = dao.cells.value.single { it.boardId == ime.id && it.linkedBoardId != null }
        assertEquals(Triple(food.id, 1, 2), Triple(link.linkedBoardId, link.row, link.column))
        assertEquals(4, dao.boards.value.size)
        assertEquals(before, places(dao) - link.id)
    }

    @Test
    fun `a link on a taken place is refused and changes nothing`() = runTest {
        val dao = dao()
        val before = dao.cells.value

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { repository(dao).addFolderLink(ime.id, 0, 0, content("Repas"), folderBoardId = food.id) }
        }

        assertEquals(before, dao.cells.value)
        assertEquals("Nourriture", dao.boards.value.single { it.id == food.id }.name)
    }

    @Test
    fun `a link from a board that is gone is refused`() = runTest {
        val dao = dao()
        val before = dao.cells.value

        assertThrows(BoardNotFoundException::class.java) {
            runBlocking { repository(dao).addFolderLink(999, 0, 0, content("Nourriture"), folderBoardId = food.id) }
        }

        assertEquals(before, dao.cells.value)
    }

    @Test
    fun `a missing folder is refused`() = runTest {
        assertRefused(dao(), boardId = ime.id, folderBoardId = 999)
    }

    @Test
    fun `a screen is refused`() = runTest {
        assertRefused(dao(), boardId = home.id, folderBoardId = ime.id)
    }

    @Test
    fun `a folder of another user is refused`() = runTest {
        val otherScreen = BoardEntity(200, "Autre", 7, 8, profileId = 2, coreBoardId = HOME_BOARD_ID, screenPosition = 0)
        val otherFolder = BoardEntity(201, "Jeux", 4, 6, profileId = 2)
        val dao = dao(
            extraBoards = listOf(otherScreen, otherFolder),
            extraCells = listOf(cell(5, otherScreen, 0, 0, "Jeux", otherFolder)),
            profiles = listOf(ProfileEntity(1, "Léo", startBoardId = null), ProfileEntity(2, "Zoé", startBoardId = null)),
        )

        assertRefused(dao, boardId = ime.id, folderBoardId = otherFolder.id)
    }

    @Test
    fun `a folder the board already opens is refused`() = runTest {
        assertRefused(dao(), boardId = home.id, folderBoardId = food.id)
    }

    @Test
    fun `a folder leading back to the board is refused, itself included`() = runTest {
        assertRefused(dao(), boardId = fruits.id, folderBoardId = food.id)
        assertRefused(dao(), boardId = food.id, folderBoardId = food.id)
    }

    @Test
    fun `a link that would put the cells over the backup limit is refused`() = runTest {
        val dao = dao()
        dao.extraCellCount = MAX_CELLS - 1 - dao.cells.value.size
        val repository = repository(dao)

        repository.addFolderLink(ime.id, 0, 1, content("Nourriture"), folderBoardId = food.id)
        assertThrows(TooManyCellsException::class.java) {
            runBlocking { repository.addFolderLink(ime.id, 0, 2, content("Fruits"), folderBoardId = fruits.id) }
        }

        assertEquals(5, dao.cells.value.size)
    }

    @Test
    fun `a folder has one name, on its board and on every cell that opens it`() = runTest {
        val otherFood = BoardEntity(103, "Nourriture", 4, 6, profileId = 1)
        val dao = dao(extraBoards = listOf(otherFood), extraCells = listOf(cell(6, home, 0, 1, "Nourriture", otherFood)))
        val repository = repository(dao)

        repository.addFolderLink(ime.id, 0, 1, content("Repas"), folderBoardId = food.id)

        assertEquals("Repas", dao.boards.value.single { it.id == food.id }.name)
        assertEquals(listOf("Repas", "Repas"), dao.cells.value.filter { it.linkedBoardId == food.id }.map { it.label })

        val homeCell = checkNotNull(repository.observeBoard(home.id).first()).cells.single { it.id == 1L }
        val before = places(dao)
        repository.updateCell(homeCell, CellContent("Manger", homeCell.pictogramId, homeCell.category, homeCell.photoFile, null))

        assertEquals(before, places(dao))

        assertEquals("Manger", dao.boards.value.single { it.id == food.id }.name)
        assertEquals(listOf("Manger", "Manger"), dao.cells.value.filter { it.linkedBoardId == food.id }.map { it.label })
        assertEquals("Nourriture", dao.boards.value.single { it.id == otherFood.id }.name)
        assertEquals("Nourriture", dao.cells.value.single { it.id == 6L }.label)
    }

    @Test
    fun `removing one cell of a shared folder keeps the folder and its photos, removing the last frees them`() = runTest {
        val dao = dao()
        val repository = repository(dao)
        repository.addFolderLink(ime.id, 0, 1, content("Nourriture"), folderBoardId = food.id)
        assertTrue(repository.isSharedFolder(food.id))

        val imeLink = checkNotNull(repository.observeBoard(ime.id).first()).cells.single { it.linkedBoardId == food.id }
        val keptPhotos = repository.deleteCell(imeLink, ime.id, openRootBoardId = ime.id)

        assertEquals(emptyList<String>(), keptPhotos)
        assertEquals(setOf(home.id, ime.id, food.id, fruits.id), dao.boards.value.map { it.id }.toSet())
        assertFalse(repository.isSharedFolder(food.id))

        val homeLink = checkNotNull(repository.observeBoard(home.id).first()).cells.single { it.linkedBoardId == food.id }
        val freedPhotos = repository.deleteCell(homeLink, home.id, openRootBoardId = home.id)

        assertEquals(setOf("food.jpg", "pomme.jpg"), freedPhotos.toSet())
        assertEquals(setOf(home.id, ime.id), dao.boards.value.map { it.id }.toSet())
    }

    @Test
    fun `deleting a screen keeps the folder another screen shows, with its photos`() = runTest {
        val dao = dao()
        val repository = repository(dao)
        repository.ensureHomeBoard()
        repository.addFolderLink(ime.id, 0, 1, content("Nourriture"), folderBoardId = food.id)

        val photos = repository.deleteScreen(home.id)

        assertEquals(listOf("food.jpg"), photos)
        assertEquals(setOf(ime.id, food.id, fruits.id), dao.boards.value.map { it.id }.toSet())
        assertEquals(listOf("pomme"), dao.cells.value.filter { it.boardId == fruits.id }.map { it.label })
    }

    private suspend fun assertRefused(dao: FakeBoardDao, boardId: Long, folderBoardId: Long) {
        val before = dao.cells.value
        val boardsBefore = dao.boards.value

        assertThrows(FolderNotLinkableException::class.java) {
            runBlocking { repository(dao).addFolderLink(boardId, 2, 3, content("Nourriture"), folderBoardId) }
        }

        assertEquals(before, dao.cells.value)
        assertEquals(boardsBefore, dao.boards.value)
    }
}
