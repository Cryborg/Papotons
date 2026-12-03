package com.wobblebot.papotons.data.board

import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.domain.WordCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les dossiers existants qu'une nouvelle case peut ouvrir. */
class FolderChoicesTest {
    private val home = board(1, "Accueil", rows = 7, columns = 8, screenPosition = 0, coreBoardId = HOME_BOARD_ID)
    private val food = board(2, "Nourriture")
    private val games = board(3, "Jeux")
    private val fruits = board(4, "Fruits")
    private val ime = board(10, "IME", rows = 3, columns = 4, screenPosition = 1, coreBoardId = BoardSize.LARGE_CELLS.homeBoardId)
    private val imeFood = board(11, "Repas", rows = 2, columns = 3)

    /** Accueil : Nourriture (qui contient Fruits) puis Jeux. IME : Repas, puis la Nourriture de l'Accueil. */
    private val boards = listOf(home, food, games, fruits, ime, imeFood)
    private val cells = listOf(
        folderCell(home, 0, 0, food, pictogramId = 2_349, category = WordCategory.NOUN),
        folderCell(home, 0, 1, games),
        wordCell(home, 0, 2),
        folderCell(food, 3, 5, fruits),
        folderCell(ime, 0, 0, imeFood),
        folderCell(ime, 0, 1, food),
    )

    @Test
    fun `every folder of every screen is offered once, with the screens it is reached from, in tab then reach order`() {
        val choices = folderChoices(boards, cells, targetBoardId = games.id, BoardSize.STANDARD)

        assertEquals(listOf(food.id, fruits.id, imeFood.id), choices.map { it.boardId })
        assertEquals(listOf(listOf("Accueil", "IME"), listOf("Accueil", "IME"), listOf("IME")), choices.map { it.screenNames })
        assertEquals(listOf("Nourriture", "Fruits", "Repas"), choices.map { it.name })
    }

    @Test
    fun `screens go by tab and folders by reach, whatever the ids and the order they are read in`() {
        val second = board(1, "École", screenPosition = 1, coreBoardId = HOME_BOARD_ID)
        val first = board(10, "Maison", screenPosition = 0, coreBoardId = HOME_BOARD_ID)
        val deep = board(11, "Profond")
        val inner = board(12, "Dedans")
        val near = board(13, "Proche")
        val school = board(14, "Classe")
        val shuffledCells = listOf(
            folderCell(second, 0, 0, school),
            folderCell(deep, 0, 0, inner),
            folderCell(first, 0, 1, near),
            folderCell(first, 0, 0, deep),
        )

        val choices = folderChoices(listOf(second, school, inner, near, deep, first), shuffledCells, targetBoardId = NO_BOARD_ID, BoardSize.STANDARD)

        assertEquals(listOf(deep.id, near.id, inner.id, school.id), choices.map { it.boardId })
    }

    @Test
    fun `on a screen, the folders it already opens are not offered`() {
        val choices = folderChoices(boards, cells, targetBoardId = ime.id, BoardSize.LARGE_CELLS)

        assertEquals(listOf(games.id, fruits.id), choices.map { it.boardId })
        assertEquals(listOf("Accueil", "IME"), choices.single { it.boardId == fruits.id }.screenNames)
    }

    @Test
    fun `neither the displayed folder, nor a folder leading to it, nor a folder holding one of those is offered`() {
        // Jeux ouvre aussi Nourriture : il mène à Fruits par elle.
        val withGamesOpeningFood = cells + folderCell(games, 1, 1, food)

        val choices = folderChoices(boards, withGamesOpeningFood, targetBoardId = fruits.id, BoardSize.STANDARD)

        assertEquals(listOf(imeFood.id), choices.map { it.boardId })
    }

    @Test
    fun `a folder beside the displayed one stays offered, one it already opens does not`() {
        val choices = folderChoices(boards, cells, targetBoardId = food.id, BoardSize.STANDARD)

        assertEquals(listOf(games.id, imeFood.id), choices.map { it.boardId })
    }

    @Test
    fun `a screen, even one a folder opens, and a board no screen reaches are never offered`() {
        val hidden = board(20, "Caché")
        val withFolderOpeningScreen = cells + folderCell(games, 2, 2, ime) + folderCell(hidden, 0, 0, fruits)

        val choices = folderChoices(boards + hidden, withFolderOpeningScreen, targetBoardId = games.id, BoardSize.STANDARD)

        assertEquals(listOf(food.id, fruits.id, imeFood.id), choices.map { it.boardId })
        assertEquals(listOf("IME"), choices.single { it.boardId == imeFood.id }.screenNames)
    }

    @Test
    fun `a folder leading to the displayed one through a screen is not offered`() {
        val withImeFoodOpeningHome = cells + folderCell(imeFood, 1, 1, home)

        val choices = folderChoices(boards, withImeFoodOpeningHome, targetBoardId = fruits.id, BoardSize.STANDARD)

        assertEquals(listOf(games.id), choices.map { it.boardId })
    }

    @Test
    fun `a link to a board of another user or gone is skipped`() {
        val elsewhere = board(30, "Ailleurs")

        val choices = folderChoices(boards, cells + folderCell(games, 1, 1, elsewhere), targetBoardId = fruits.id, BoardSize.STANDARD)

        assertEquals(listOf(games.id, imeFood.id), choices.map { it.boardId })
    }

    @Test
    fun `a folder is marked when no screen of the displayed size reaches it`() {
        val standard = folderChoices(boards, cells, targetBoardId = games.id, BoardSize.STANDARD).associateBy { it.boardId }
        val large = folderChoices(boards, cells, targetBoardId = imeFood.id, BoardSize.LARGE_CELLS).associateBy { it.boardId }

        assertFalse(checkNotNull(standard[food.id]).isOtherSize)
        assertTrue(checkNotNull(standard[imeFood.id]).isOtherSize)
        assertFalse(checkNotNull(large[food.id]).isOtherSize)
        assertFalse(checkNotNull(large[fruits.id]).isOtherSize)
        assertTrue(checkNotNull(large[games.id]).isOtherSize)
    }

    @Test
    fun `a screen of unknown size counts as standard`() {
        val unknownHome = home.copy(rowCount = 6, columnCount = 6)

        val choices = folderChoices(listOf(unknownHome, food, games, fruits, ime, imeFood), cells, targetBoardId = fruits.id, BoardSize.STANDARD)

        assertFalse(choices.first { it.boardId == games.id }.isOtherSize)
    }

    @Test
    fun `a folder brings the pictogram and category of a cell that opens it, one with a pictogram first`() {
        val withImeOpeningGames = cells + folderCell(ime, 0, 2, games, pictogramId = 7, category = WordCategory.VERB)

        val choices = folderChoices(boards, withImeOpeningGames, targetBoardId = imeFood.id, BoardSize.LARGE_CELLS).associateBy { it.boardId }

        assertEquals(2_349L, checkNotNull(choices[food.id]).pictogramId)
        assertEquals(WordCategory.NOUN, checkNotNull(choices[food.id]).category)
        assertEquals(7L, checkNotNull(choices[games.id]).pictogramId)
        assertEquals(WordCategory.VERB, checkNotNull(choices[games.id]).category)
    }

    @Test
    fun `a loop already in the base ends the walk and none of its folders leading to the displayed one is offered`() {
        val withLoop = cells + folderCell(fruits, 0, 0, food)

        val choices = folderChoices(boards, withLoop, targetBoardId = fruits.id, BoardSize.STANDARD)

        assertEquals(listOf(games.id, imeFood.id), choices.map { it.boardId })
    }

    /** La taille d'un écran se lit à ses dimensions : un écran agrandi n'est plus de son ancienne taille. */
    @Test
    fun `a resized screen counts with its new size`() {
        val grownIme = ime.copy(rowCount = BoardSize.STANDARD.homeRowCount, columnCount = BoardSize.STANDARD.homeColumnCount)

        val choices = folderChoices(listOf(home, food, games, fruits, grownIme, imeFood), cells, targetBoardId = games.id, BoardSize.STANDARD)

        assertFalse(choices.first { it.boardId == imeFood.id }.isOtherSize)
    }

    /** Ce que le changement de taille d'un écran entraîne : ses dossiers, pas ceux qu'un autre écran atteint aussi. */
    @Test
    fun `a screen's own folders leave out the ones another screen reaches`() {
        assertEquals(setOf(imeFood.id), ownFoldersOf(ime.id, boards, cells))
        assertEquals(setOf(games.id), ownFoldersOf(home.id, boards, cells))
    }

    @Test
    fun `a loop is found through any path, the folder itself included`() {
        assertTrue(wouldLoop(folderBoardId = food.id, boardId = fruits.id, cells))
        assertTrue(wouldLoop(folderBoardId = food.id, boardId = food.id, cells))
        assertFalse(wouldLoop(folderBoardId = fruits.id, boardId = food.id, cells))
        assertFalse(wouldLoop(folderBoardId = games.id, boardId = fruits.id, cells))
        assertTrue(wouldLoop(folderBoardId = games.id, boardId = fruits.id, cells + folderCell(games, 1, 1, food)))
    }

    private companion object {
        const val NO_BOARD_ID = 99L
    }

    private fun board(id: Long, name: String, rows: Int = 4, columns: Int = 6, screenPosition: Int? = null, coreBoardId: Long? = null) =
        BoardEntity(id, name, rows, columns, profileId = 1, coreBoardId = coreBoardId, screenPosition = screenPosition)

    private fun folderCell(board: BoardEntity, row: Int, column: Int, folder: BoardEntity, pictogramId: Long? = null, category: WordCategory? = null) =
        CellEntity(boardId = board.id, row = row, column = column, label = folder.name, linkedBoardId = folder.id, pictogramId = pictogramId, category = category?.name, photoFile = "photo.jpg")

    private fun wordCell(board: BoardEntity, row: Int, column: Int) =
        CellEntity(boardId = board.id, row = row, column = column, label = "mot", linkedBoardId = null, pictogramId = null, category = null)
}
