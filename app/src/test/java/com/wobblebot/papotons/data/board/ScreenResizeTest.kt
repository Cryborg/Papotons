package com.wobblebot.papotons.data.board

import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Changer la taille d'un écran : lui et ses dossiers propres, sans qu'aucune case bouge (invariant 3).
 * Accueil (standard) : Nourriture, qui contient Fruits, et Jeux. IME (moyennes) : Repas, qui contient
 * Desserts, et la Nourriture de l'Accueil (partagée).
 */
class ScreenResizeTest {
    private val home = board(1, "Accueil", BoardSize.STANDARD.homeRowCount, BoardSize.STANDARD.homeColumnCount, screenPosition = 0)
    private val food = board(2, "Nourriture", 4, 6)
    private val games = board(3, "Jeux", 4, 6)
    private val fruits = board(4, "Fruits", 4, 6)
    private val ime = board(10, "IME", BoardSize.MEDIUM.homeRowCount, BoardSize.MEDIUM.homeColumnCount, screenPosition = 1)
    private val meals = board(11, "Repas", BoardSize.MEDIUM.folderRowCount, BoardSize.MEDIUM.folderColumnCount)
    private val desserts = board(12, "Desserts", BoardSize.MEDIUM.folderRowCount, BoardSize.MEDIUM.folderColumnCount)
    private val boards = listOf(home, food, games, fruits, ime, meals, desserts)
    private val cells = listOf(
        folderCell(home, 0, 0, food),
        folderCell(home, 0, 1, games),
        folderCell(food, 3, 5, fruits),
        folderCell(ime, 0, 0, meals),
        folderCell(ime, 0, 1, food),
        folderCell(meals, 1, 2, desserts),
        wordCell(ime, 2, 3),
    )

    private fun dao(extraCells: List<CellEntity> = emptyList()) = FakeBoardDao(boards, cells + extraCells)

    private fun FakeBoardDao.dimensions() = boards.value.associate { it.id to (it.rowCount to it.columnCount) }

    private fun FakeBoardDao.slots() = cells.value.map { Triple(it.boardId, it.row, it.column) }.toSet()

    @Test
    fun `a bigger size changes the screen and its own folders, keeps the shared one and every cell`() = runTest {
        val dao = dao()

        val resized = dao.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.STANDARD)

        assertEquals(3, resized)
        val dimensions = dao.dimensions()
        assertEquals(7 to 8, dimensions[ime.id])
        assertEquals(4 to 6, dimensions[meals.id])
        assertEquals(4 to 6, dimensions[desserts.id])
        assertEquals(boards.filterNot { it.id in setOf(ime.id, meals.id, desserts.id) }.associate { it.id to (it.rowCount to it.columnCount) }, dimensions - setOf(ime.id, meals.id, desserts.id))
        assertEquals((cells).map { Triple(it.boardId, it.row, it.column) }.toSet(), dao.slots())
    }

    @Test
    fun `a bigger size never shrinks a folder already bigger than its new folder size`() = runTest {
        // An imported screen of no known size, its folder bigger than a standard one, a cell on its last row.
        val imported = board(20, "Importé", 6, 6, screenPosition = 2)
        val big = board(21, "Grand dossier", 6, 6)
        val dao = FakeBoardDao(boards + listOf(imported, big), cells + listOf(folderCell(imported, 0, 0, big), wordCell(big, 5, 0)))

        assertEquals(emptyMap<BoardSize, String>(), dao.blockedScreenSizes(FIRST_PROFILE_ID, imported.id) - BoardSize.LARGE_CELLS - BoardSize.MEDIUM)
        dao.editScreen(FIRST_PROFILE_ID, imported.id, "Importé", BoardSize.STANDARD)

        assertEquals(7 to 8, dao.dimensions()[imported.id])
        assertEquals(6 to 6, dao.dimensions()[big.id])
    }

    @Test
    fun `a screen that grows on one axis only keeps its folders on that axis and shrinks them on the other`() = runTest {
        // 7 rows to 7 (equal: grows), 9 columns to 8 (shrinks).
        val imported = board(20, "Importé", 7, 9, screenPosition = 2)
        val big = board(21, "Grand dossier", 6, 8)
        val dao = FakeBoardDao(boards + listOf(imported, big), cells + listOf(folderCell(imported, 0, 0, big), wordCell(big, 5, 5)))

        dao.editScreen(FIRST_PROFILE_ID, imported.id, "Importé", BoardSize.STANDARD)

        assertEquals(7 to 8, dao.dimensions()[imported.id])
        assertEquals(6 to 6, dao.dimensions()[big.id])
    }

    @Test
    fun `a smaller size where every cell fits is allowed`() = runTest {
        val dao = dao()

        dao.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.LARGE_CELLS)

        assertEquals(3 to 4, dao.dimensions()[ime.id])
        assertEquals(2 to 3, dao.dimensions()[meals.id])
        // Shared with the home screen, directly or through a shared folder: they keep their size.
        assertEquals(4 to 6, dao.dimensions()[food.id])
        assertEquals(4 to 6, dao.dimensions()[fruits.id])
    }

    @Test
    fun `the same size or no size changes no board`() = runTest {
        val dao = dao()
        val before = dao.dimensions()

        assertEquals(0, dao.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.MEDIUM))
        assertEquals(0, dao.editScreen(FIRST_PROFILE_ID, ime.id, "École", size = null))

        assertEquals(before, dao.dimensions())
        assertEquals("École", dao.boards.value.single { it.id == ime.id }.name)
    }

    /** Moyen, puis dense, puis plus dense : chaque case garde ses coordonnées ; le retour est refusé dès qu'une case dépasse. */
    @Test
    fun `the dense sizes grow the screen and its own folders to its dimensions, and keep every cell`() = runTest {
        val dao = dao()

        dao.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.SMALL_CELLS)
        assertEquals(9 to 10, dao.dimensions()[ime.id])
        assertEquals(9 to 10, dao.dimensions()[meals.id])
        assertEquals(4 to 6, dao.dimensions()[food.id])

        dao.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.TINY_CELLS)
        assertEquals(11 to 12, dao.dimensions()[ime.id])
        assertEquals(11 to 12, dao.dimensions()[desserts.id])
        assertEquals(cells.map { Triple(it.boardId, it.row, it.column) }.toSet(), dao.slots())

        dao.insertCell(wordCell(ime, 10, 0))
        assertThrows(ScreenDoesNotFitException::class.java) {
            runBlocking { dao.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.SMALL_CELLS) }
        }
        assertEquals(11 to 12, dao.dimensions()[ime.id])
    }

    /** Lignes et colonnes ne s'échangent pas : (3, 0) sort d'un 3 × 4, (0, 3) y tient. */
    @Test
    fun `a cell below the smaller screen refuses it, a cell on its last column does not`() = runTest {
        val below = dao(listOf(wordCell(ime, 3, 0)))
        assertThrows(ScreenDoesNotFitException::class.java) {
            runBlocking { below.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.LARGE_CELLS) }
        }

        val right = dao(listOf(wordCell(ime, 0, 3)))
        right.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.LARGE_CELLS)
        assertEquals(3 to 4, right.dimensions()[ime.id])
    }

    /** Tout est vérifié avant d'écrire : une case d'un sous-dossier qui dépasse laisse l'écran et son nom tels quels. */
    @Test
    fun `a folder cell that would not fit leaves everything as it was`() = runTest {
        val dao = dao(listOf(wordCell(desserts, 2, 0)))
        val before = dao.boards.value

        assertThrows(ScreenDoesNotFitException::class.java) {
            runBlocking { dao.editScreen(FIRST_PROFILE_ID, ime.id, "École", BoardSize.LARGE_CELLS) }
        }

        assertEquals(before, dao.boards.value)
        assertEquals(mapOf(BoardSize.LARGE_CELLS to "Desserts"), dao.blockedScreenSizes(FIRST_PROFILE_ID, ime.id))
    }

    /** L'écran lui-même est vérifié le premier : c'est lui que la modale nomme. */
    @Test
    fun `the blocking board named is the screen before its folders`() = runTest {
        val dao = dao(listOf(wordCell(ime, 4, 0), wordCell(meals, 2, 0)))

        assertEquals(mapOf(BoardSize.LARGE_CELLS to "IME"), dao.blockedScreenSizes(FIRST_PROFILE_ID, ime.id))
    }

    /** Une case déjà hors de sa grille (import ancien) est cachée : elle ne bloque rien et reste en base. */
    @Test
    fun `a cell already outside its board blocks nothing and stays`() = runTest {
        val hidden = wordCell(meals, 9, 9)
        val dao = dao(listOf(hidden))

        dao.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.LARGE_CELLS)

        assertEquals(2 to 3, dao.dimensions()[meals.id])
        assertEquals(true, Triple(meals.id, 9, 9) in dao.slots())
    }

    /** Une case qui ouvre un autre écran ne mène pas à lui ; un cycle entre dossiers ne boucle pas. */
    @Test
    fun `a link to another screen and a loop between folders change nothing more`() = runTest {
        val dao = dao(listOf(folderCell(ime, 1, 0, home), folderCell(desserts, 0, 0, meals), folderCell(meals, 0, 0, ime)))

        dao.editScreen(FIRST_PROFILE_ID, ime.id, "IME", BoardSize.LARGE_CELLS)

        assertEquals(3 to 4, dao.dimensions()[ime.id])
        assertEquals(2 to 3, dao.dimensions()[desserts.id])
        assertEquals(home.rowCount to home.columnCount, dao.dimensions()[home.id])
    }

    @Test
    fun `the screen of another profile or a folder is not found`() = runTest {
        val dao = dao()

        assertThrows(ScreenNotFoundException::class.java) { runBlocking { dao.editScreen(FIRST_PROFILE_ID + 1, ime.id, "IME", BoardSize.STANDARD) } }
        assertThrows(ScreenNotFoundException::class.java) { runBlocking { dao.editScreen(FIRST_PROFILE_ID, meals.id, "Repas", BoardSize.STANDARD) } }
        assertThrows(ScreenNotFoundException::class.java) { runBlocking { dao.blockedScreenSizes(FIRST_PROFILE_ID, meals.id) } }
    }

    private fun board(id: Long, name: String, rows: Int, columns: Int, screenPosition: Int? = null) =
        BoardEntity(id, name, rows, columns, profileId = FIRST_PROFILE_ID, coreBoardId = null, screenPosition = screenPosition)

    private fun folderCell(board: BoardEntity, row: Int, column: Int, folder: BoardEntity) =
        CellEntity(boardId = board.id, row = row, column = column, label = folder.name, linkedBoardId = folder.id, pictogramId = null, category = null)

    private fun wordCell(board: BoardEntity, row: Int, column: Int) =
        CellEntity(boardId = board.id, row = row, column = column, label = "mot", linkedBoardId = null, pictogramId = null, category = null)
}
