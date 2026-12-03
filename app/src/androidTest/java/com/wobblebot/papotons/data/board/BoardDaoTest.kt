package com.wobblebot.papotons.data.board

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.data.PapotonsDatabase
import com.wobblebot.papotons.data.history.MAX_HISTORY_SENTENCES
import com.wobblebot.papotons.data.profile.ProfileAppEntity
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.grammar.SentenceWord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

private val LEO = ProfileEntity(id = 1, name = "Léo", startBoardId = null)

/** Les grandes cases dans `CoreVocabulary` : l'accueil et son dossier. */
private const val LARGE_CELLS_HOME_ID = 13L
private const val LARGE_CELLS_FOOD_ID = 14L

/** Ce que le DAO factice des tests JVM ne sait pas faire : index, clés étrangères, conflits. */
@RunWith(AndroidJUnit4::class)
class BoardDaoTest {
    private lateinit var database: PapotonsDatabase
    private lateinit var boardDao: BoardDao

    private val home = BoardEntity(id = 1, name = "home", rowCount = 2, columnCount = 2, profileId = 1)
    private val folderBoard = BoardEntity(id = 2, name = "folder", rowCount = 1, columnCount = 1, profileId = 1)

    private fun word(row: Int, column: Int, label: String) =
        CellEntity(boardId = home.id, row = row, column = column, label = label, linkedBoardId = null, pictogramId = null, category = null)

    private val folder = CellEntity(boardId = home.id, row = 1, column = 1, label = "folder", linkedBoardId = folderBoard.id, pictogramId = null, category = null)

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, PapotonsDatabase::class.java).build()
        boardDao = database.boardDao()
        // Toute grille vise un utilisateur (clé étrangère) : celui des grilles de ces tests.
        runBlocking { boardDao.insertProfile(LEO) }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun seedingFillsAnEmptyDatabaseOnlyOnce() = runBlocking {
        assertTrue(boardDao.seedIfEmpty(VocabularySeed(listOf(home, folderBoard), listOf(word(0, 0, "je"), folder)), "Léo"))
        assertFalse(boardDao.seedIfEmpty(VocabularySeed(listOf(home.copy(id = 3)), emptyList()), "Léo"))

        val stored = checkNotNull(boardDao.observeBoard(home.id).first())
        assertEquals(setOf("je", "folder"), stored.cells.map { it.label }.toSet())
        assertEquals(2, boardDao.countBoards())
    }

    @Test
    fun observedBoardsAreTheRequestedOnesOnly() = runBlocking {
        val other = BoardEntity(id = 3, name = "other", rowCount = 1, columnCount = 1, profileId = 1)
        boardDao.insertAll(listOf(home, folderBoard, other), emptyList())

        assertEquals(setOf("home", "other"), boardDao.observeBoards(listOf(home.id, other.id, 99)).first().map { it.name }.toSet())
    }

    @Test
    fun aFailedSeedLeavesNothingBehindAndCanBeRetried() = runBlocking {
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { boardDao.seedIfEmpty(VocabularySeed(listOf(home), listOf(word(0, 0, "a"), word(0, 0, "b"))), "Léo") }
        }

        assertEquals(0, boardDao.countBoards())
        assertTrue(boardDao.seedIfEmpty(VocabularySeed(listOf(home), listOf(word(0, 0, "a"))), "Léo"))
    }

    @Test
    fun cellsAreReadBackAtTheirStoredPositions() = runBlocking {
        boardDao.insertAll(listOf(home), listOf(word(1, 0, "low"), word(0, 1, "right")))

        val stored = checkNotNull(boardDao.observeBoard(home.id).first())

        assertEquals(1 to 0, stored.cells.single { it.label == "low" }.let { it.row to it.column })
        assertEquals(0 to 1, stored.cells.single { it.label == "right" }.let { it.row to it.column })
    }

    @Test
    fun twoCellsCannotShareASlot() {
        runBlocking { boardDao.insertAll(listOf(home), listOf(word(0, 1, "je"))) }

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { boardDao.insertAll(emptyList(), listOf(word(0, 1, "veux"))) }
        }
    }

    @Test
    fun reinsertingABoardFailsAndKeepsItsCells() = runBlocking {
        boardDao.insertAll(listOf(home), listOf(word(0, 0, "je")))

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { boardDao.insertAll(listOf(home.copy(name = "other")), emptyList()) }
        }

        val stored = checkNotNull(boardDao.observeBoard(home.id).first())
        assertEquals("home", stored.board.name)
        assertEquals(listOf("je"), stored.cells.map { it.label })
    }

    @Test
    fun aBoardOpenedByAFolderCannotBeDeleted() = runBlocking {
        boardDao.insertAll(listOf(home, folderBoard), listOf(folder))

        assertThrows(SQLiteConstraintException::class.java) {
            database.openHelper.writableDatabase.execSQL("DELETE FROM boards WHERE id = ${folderBoard.id}")
        }

        val stored = checkNotNull(boardDao.observeBoard(home.id).first())
        assertEquals(folderBoard.id, stored.cells.single().linkedBoardId)
    }

    @Test
    fun deletingANestedFolderRemovesItsWholeSubtreeWhateverTheIdOrder() = runBlocking {
        // Accueil → A (id 9) → B (id 3) → C (id 7) : un enfant d'id plus petit que son parent ferait
        // échouer RESTRICT si les grilles partaient avant ce qui les vise.
        val boards = listOf(home, BoardEntity(9, "A", 1, 2, profileId = 1), BoardEntity(3, "B", 1, 2, profileId = 1), BoardEntity(7, "C", 1, 1, profileId = 1))
        fun link(boardId: Long, column: Int, target: Long) =
            CellEntity(boardId = boardId, row = 0, column = column, label = "to$target", linkedBoardId = target, pictogramId = null, category = null)
        boardDao.insertAll(boards, listOf(link(1, 0, 9), link(9, 0, 3), link(3, 0, 7), word(1, 0, "reste")))
        val folderCellId = checkNotNull(boardDao.observeBoard(1).first()).cells.single { it.linkedBoardId == 9L }.id

        assertEquals(3, boardDao.deleteCellAndOrphanBoards(folderCellId, setOf(1L)).boardCount)

        assertEquals(1, boardDao.countBoards())
        assertEquals(listOf("reste"), checkNotNull(boardDao.observeBoard(1).first()).cells.map { it.label })
    }

    @Test
    fun aLinkedFolderIsRenamedEverywhereAndGoesOnlyWithItsLastCell() = runBlocking {
        val other = BoardEntity(3, "other", 1, 2, profileId = 1)
        boardDao.insertAll(listOf(home, folderBoard, other), listOf(folder))

        val linkId = boardDao.insertFolderLink(
            CellEntity(boardId = other.id, row = 0, column = 1, label = "Repas", linkedBoardId = folderBoard.id, pictogramId = null, category = null),
        )
        assertThrows(FolderNotLinkableException::class.java) {
            runBlocking { boardDao.insertFolderLink(folder.copy(row = 0, column = 0)) }
        }

        assertEquals("Repas", boardDao.board(folderBoard.id)?.name)
        assertEquals(listOf("Repas"), checkNotNull(boardDao.observeBoard(home.id).first()).cells.map { it.label })
        assertEquals(0, boardDao.deleteCellAndOrphanBoards(linkId, setOf(home.id)).boardCount)
        val homeLinkId = checkNotNull(boardDao.observeBoard(home.id).first()).cells.single().id
        assertEquals(1, boardDao.deleteCellAndOrphanBoards(homeLinkId, setOf(home.id)).boardCount)
        assertNull(boardDao.board(folderBoard.id))
    }

    @Test
    fun aBoardStillLinkedElsewhereAndACycleSurviveAFolderDeletion() = runBlocking {
        // A et B se visent l'un l'autre (cycle) ; S est visée par A et par l'accueil.
        val boards = listOf(home, BoardEntity(2, "A", 1, 3, profileId = 1), BoardEntity(3, "B", 1, 1, profileId = 1), BoardEntity(4, "S", 1, 1, profileId = 1))
        fun link(boardId: Long, column: Int, target: Long) =
            CellEntity(boardId = boardId, row = 0, column = column, label = "to$target", linkedBoardId = target, pictogramId = null, category = null)
        boardDao.insertAll(boards, listOf(link(1, 0, 2), link(1, 1, 4), link(2, 0, 3), link(2, 1, 4), link(3, 0, 2)))
        val folderCellId = checkNotNull(boardDao.observeBoard(1).first()).cells.single { it.linkedBoardId == 2L }.id

        assertEquals(0, boardDao.deleteCellAndOrphanBoards(folderCellId, setOf(1L)).boardCount)

        // Le cycle A↔B reste (rien ne s'efface sans certitude), S aussi : l'accueil la vise encore.
        assertEquals(boards.size, boardDao.countBoards())
        assertEquals(listOf(4L), checkNotNull(boardDao.observeBoard(1).first()).cells.mapNotNull { it.linkedBoardId })
    }

    @Test
    fun aFolderIsInsertedWithItsBoardOrNotAtAll() = runBlocking {
        boardDao.insertAll(listOf(home), listOf(word(0, 0, "pris")))

        // Emplacement déjà pris : la case échoue, la grille créée juste avant doit partir avec elle.
        val failure = runCatching { boardDao.insertFolder(BoardEntity(name = "dossier", rowCount = 4, columnCount = 6), word(0, 0, "dossier")) }

        assertTrue(failure.exceptionOrNull()?.message.orEmpty().contains("UNIQUE"))
        assertEquals(1, boardDao.countBoards())
    }

    @Test
    fun anEditChangesOnlyItsCellAndItsFolderBoard() = runBlocking {
        boardDao.insertAll(listOf(home, folderBoard), listOf(word(0, 0, "je"), folder))
        val folderCellId = checkNotNull(boardDao.observeBoard(home.id).first()).cells.single { it.linkedBoardId != null }.id

        boardDao.updateCellContentAndFolderName(folderCellId, null, folderBoard.id, "Jeux", 9813, "NOUN", "photo.jpg", "Les jeux")

        val cells = checkNotNull(boardDao.observeBoard(home.id).first()).cells.associateBy { it.label }
        val edited = cells.getValue("Jeux")
        assertEquals(Triple(1, 1, 9813L), Triple(edited.row, edited.column, edited.pictogramId))
        assertEquals("NOUN", edited.category)
        assertEquals("photo.jpg" to "Les jeux", edited.photoFile to edited.spokenText)
        assertEquals("je", cells.getValue("je").label)
        assertEquals("Jeux", checkNotNull(boardDao.observeBoard(folderBoard.id).first()).board.name)
        assertEquals("home", checkNotNull(boardDao.observeBoard(home.id).first()).board.name)
    }

    @Test
    fun deletingAFolderGivesBackThePhotosOfTheCellsItTook() = runBlocking {
        val boards = listOf(home, BoardEntity(9, "A", 1, 2, profileId = 1))
        val folderCell = CellEntity(boardId = 1, row = 0, column = 0, label = "A", linkedBoardId = 9, pictogramId = null, category = null, photoFile = "dossier.jpg")
        val inside = CellEntity(boardId = 9, row = 0, column = 0, label = "Mamie", linkedBoardId = null, pictogramId = null, category = null, photoFile = "mamie.jpg")
        val stays = CellEntity(boardId = 1, row = 0, column = 1, label = "Papi", linkedBoardId = null, pictogramId = null, category = null, photoFile = "papi.jpg")
        boardDao.insertAll(boards, listOf(folderCell, inside, stays))
        val folderCellId = checkNotNull(boardDao.observeBoard(1).first()).cells.single { it.linkedBoardId == 9L }.id

        val deleted = boardDao.deleteCellAndOrphanBoards(folderCellId, setOf(1L))

        assertEquals(setOf("dossier.jpg", "mamie.jpg"), deleted.photoFiles.toSet())
    }

    @Test
    fun referencedImagesListEveryPictogramAndPhoto() = runBlocking {
        boardDao.insertAll(
            listOf(home, folderBoard),
            listOf(
                word(0, 0, "a").copy(pictogramId = 11),
                // Picto et photo sur la même case : les deux sont visés.
                word(0, 1, "b").copy(pictogramId = 12, photoFile = "mamie.jpg"),
                word(1, 0, "c").copy(pictogramId = 11),
                folder.copy(pictogramId = 13),
            ),
        )

        val referenced = boardDao.referencedImages()

        assertEquals(ReferencedImages(boardCount = 2, pictogramIds = setOf(11L, 12L, 13L), photoFiles = setOf("mamie.jpg")), referenced)
    }

    @Test
    fun aReplacementThatFailsLeavesTheBoardsAsTheyWere() = runBlocking {
        boardDao.insertAll(listOf(home, folderBoard), listOf(word(0, 0, "je"), folder))

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { boardDao.replaceAll(listOf(LEO), listOf(home.copy(name = "new")), listOf(word(0, 0, "a"), word(0, 0, "b")), apps = emptyList()) }
        }

        assertEquals(listOf("home", "folder"), boardDao.allBoards().map { it.name })
        assertEquals(setOf("je", "folder"), boardDao.allCells().map { it.label }.toSet())
    }

    @Test
    fun aReplacementRemovesEveryOldBoardAndCell() = runBlocking {
        boardDao.insertAll(listOf(home, folderBoard), listOf(word(0, 0, "je"), folder))

        boardDao.replaceAll(listOf(LEO), listOf(home.copy(name = "new")), listOf(word(1, 1, "a")), apps = emptyList())

        assertEquals(listOf(home.copy(name = "new")), boardDao.allBoards())
        assertEquals(listOf("a"), boardDao.allCells().map { it.label })
    }

    private val drawing = ProfileAppEntity(profileId = LEO.id, packageName = "org.example.drawing", minutes = 30, position = 0)

    @Test
    fun aReplacementReplacesTheApps() = runBlocking {
        boardDao.insertAll(listOf(home), emptyList())
        boardDao.addApp(LEO.id, "org.example.video", 15)

        boardDao.replaceAll(listOf(LEO), listOf(home), emptyList(), apps = listOf(drawing))

        assertEquals(listOf("org.example.drawing" to 30), boardDao.allApps().map { it.packageName to it.minutes })
    }

    @Test
    fun aReplacementThatFailsLeavesTheAppsAsTheyWere() = runBlocking {
        boardDao.insertAll(listOf(home), emptyList())
        boardDao.addApp(LEO.id, "org.example.video", 15)

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { boardDao.replaceAll(listOf(LEO), listOf(home), listOf(word(0, 0, "a"), word(0, 0, "b")), apps = listOf(drawing)) }
        }

        assertEquals(listOf("org.example.video" to 15), boardDao.allApps().map { it.packageName to it.minutes })
    }

    @Test
    fun aBoardWithoutAProfileIsRefused() {
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { boardDao.insertAll(listOf(BoardEntity(id = 5, name = "orphan", rowCount = 1, columnCount = 1)), emptyList()) }
        }
    }

    /** Le RESTRICT réel des dossiers imbriqués : les cases d'abord, puis les grilles, puis l'utilisateur ; l'autre reste. */
    @Test
    fun aProfileIsCreatedWithItsVocabularyAndDeletedWithAllItsBoards() = runBlocking {
        val vocabulary = CoreVocabulary.build { "label$it" }
        val seed = vocabulary.subtree(HOME_BOARD_ID)
        assertTrue(boardDao.seedIfEmpty(seed, "Léo"))
        val leoBoards = boardDao.allBoards()

        val anna = boardDao.insertProfileWithCoreVocabulary("Anna", seed)
        val annaHome = checkNotNull(boardDao.firstScreenOf(anna))
        boardDao.insertScreen(anna, "Maison", vocabulary.subtree(LARGE_CELLS_HOME_ID), LARGE_CELLS_HOME_ID)
        val nested = boardDao.insertFolder(BoardEntity(name = "dossier", rowCount = 1, columnCount = 1), word(6, 7, "dossier").copy(boardId = annaHome))
        boardDao.insertFolder(BoardEntity(name = "dedans", rowCount = 1, columnCount = 1), word(0, 0, "dedans").copy(boardId = nested))
        assertEquals(anna, boardDao.profileOf(nested))

        boardDao.insertCell(word(6, 7, "Papi").copy(boardId = HOME_BOARD_ID, photoFile = "leo.jpg"))
        boardDao.insertCell(word(6, 6, "Mamie").copy(boardId = annaHome, photoFile = "anna.jpg"))
        val leoCells = boardDao.allCells().filter { cell -> leoBoards.any { it.id == cell.boardId } }

        val deleted = boardDao.deleteProfile(anna)

        assertEquals(seed.boards.size + 2 + 2, deleted.boardCount)
        assertEquals(listOf("anna.jpg"), deleted.photoFiles)
        assertEquals(leoBoards, boardDao.allBoards())
        assertEquals(leoCells, boardDao.allCells())
        assertThrows(LastProfileException::class.java) { runBlocking { boardDao.deleteProfile(LEO.id) } }
        assertEquals(listOf(LEO.id), boardDao.allProfiles().map { it.id })
    }

    /** Chaque requête d'écrans ne regarde que les grilles de l'utilisateur : le SQL réel, que le DAO factice imite. */
    @Test
    fun screenQueriesStayWithinTheProfile() = runBlocking {
        val vocabulary = CoreVocabulary.build { "label$it" }
        boardDao.seedIfEmpty(vocabulary.subtree(HOME_BOARD_ID), "Léo")
        val anna = boardDao.insertProfileWithCoreVocabulary("Anna", vocabulary.subtree(HOME_BOARD_ID))
        val annaHome = checkNotNull(boardDao.firstScreenOf(anna))
        val annaHouse = boardDao.insertScreen(anna, "Maison", vocabulary.subtree(LARGE_CELLS_HOME_ID), LARGE_CELLS_HOME_ID)
        val annaHouseFolder = boardDao.allBoards().single { it.profileId == anna && it.coreBoardId == LARGE_CELLS_FOOD_ID }.id

        assertTrue(annaHome >= FIRST_USER_BOARD_ID)
        assertEquals(HOME_BOARD_ID, boardDao.firstScreenOf(LEO.id))
        assertTrue(boardDao.isScreenOf(annaHouse, anna))
        assertFalse(boardDao.isScreenOf(annaHouse, LEO.id))
        assertFalse(boardDao.isScreenOf(annaHouseFolder, anna))
        assertEquals(listOf(annaHome, annaHouse), boardDao.screensOf(anna).map { it.id })
        assertEquals("Maison", boardDao.screensOf(anna).last().name)
        assertEquals(listOf(annaHome, annaHouse), boardDao.observeScreensOfOwner(annaHouseFolder).first().map { it.id })
        assertEquals(setOf(HOME_BOARD_ID, annaHome, annaHouse), boardDao.allScreenIds().toSet())
        assertEquals(0, boardDao.renameScreen(LEO.id, annaHouse, "Volé"))
        assertEquals(anna, boardDao.smallestOtherProfileWithBoards(LEO.id))
    }

    /** L'index unique réel : deux écrans au même rang refusés, un déplacement passe par des rangs temporaires. */
    @Test
    fun screensMoveUnderTheUniqueIndexAndNeverShareAPlace() = runBlocking<Unit> {
        val vocabulary = CoreVocabulary.build { "label$it" }
        boardDao.seedIfEmpty(vocabulary.subtree(HOME_BOARD_ID), "Léo")
        val house = boardDao.insertScreen(LEO.id, "Maison", vocabulary.subtree(LARGE_CELLS_HOME_ID), LARGE_CELLS_HOME_ID)

        val school = boardDao.insertScreen(LEO.id, "École", vocabulary.subtree(LARGE_CELLS_HOME_ID), LARGE_CELLS_HOME_ID)

        boardDao.moveScreen(LEO.id, school, 0)

        assertEquals(listOf(school to 0, HOME_BOARD_ID to 1, house to 2), boardDao.screensOf(LEO.id).map { it.id to it.screenPosition })
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { boardDao.insertAll(listOf(BoardEntity(id = 3000, name = "doublon", rowCount = 1, columnCount = 1, profileId = LEO.id, screenPosition = 0)), emptyList()) }
        }
    }

    /** Ensemble ou pas du tout : un déplacement échoue en reprenant les vrais rangs, aucun rang négatif ne reste (l'export le refuserait). */
    @Test
    fun aScreenMoveThatFailsHalfwayKeepsTheOrder() = runBlocking<Unit> {
        val vocabulary = CoreVocabulary.build { "label$it" }
        boardDao.seedIfEmpty(vocabulary.subtree(HOME_BOARD_ID), "Léo")
        val house = boardDao.insertScreen(LEO.id, "Maison", vocabulary.subtree(LARGE_CELLS_HOME_ID), LARGE_CELLS_HOME_ID)
        database.openHelper.writableDatabase.execSQL(
            "CREATE TEMP TRIGGER fail_last_screen_write BEFORE UPDATE OF screen_position ON boards " +
                "WHEN OLD.screen_position < 0 BEGIN SELECT RAISE(ABORT, 'disk full'); END"
        )

        assertThrows(SQLiteException::class.java) { runBlocking { boardDao.moveScreen(LEO.id, house, 0) } }

        assertEquals(listOf(HOME_BOARD_ID to 0, house to 1), boardDao.screensOf(LEO.id).map { it.id to it.screenPosition })
    }

    /** Nom et taille ensemble ou pas du tout, avec la vraie transaction : la dernière grille refusée, rien n'a changé. */
    @Test
    fun aScreenResizeThatFailsHalfwayChangesNeitherNameNorSize() = runBlocking<Unit> {
        val vocabulary = CoreVocabulary.build { "label$it" }
        boardDao.seedIfEmpty(vocabulary.subtree(HOME_BOARD_ID), "Léo")
        val house = boardDao.insertScreen(LEO.id, "Maison", vocabulary.subtree(LARGE_CELLS_HOME_ID), LARGE_CELLS_HOME_ID)
        val before = boardDao.boardsOfProfile(LEO.id)
        database.openHelper.writableDatabase.execSQL(
            "CREATE TEMP TRIGGER fail_folder_resize BEFORE UPDATE OF row_count ON boards " +
                "WHEN OLD.id <> $house BEGIN SELECT RAISE(ABORT, 'disk full'); END"
        )

        assertThrows(SQLiteException::class.java) { runBlocking { boardDao.editScreen(LEO.id, house, "Chez papi", BoardSize.STANDARD) } }

        assertEquals(before, boardDao.boardsOfProfile(LEO.id))
    }

    /** La vraie requête : les places des cases de l'utilisateur, toutes, et seulement les siennes. */
    @Test
    fun cellSlotsAreThoseOfTheProfileOnly() = runBlocking<Unit> {
        val vocabulary = CoreVocabulary.build { "label$it" }
        boardDao.seedIfEmpty(vocabulary.subtree(HOME_BOARD_ID), "Léo")
        val anna = boardDao.insertProfileWithCoreVocabulary("Anna", vocabulary.subtree(HOME_BOARD_ID))
        val annaBoards = boardDao.boardsOfProfile(anna).map { it.id }.toSet()

        val expected = boardDao.allCells().filter { it.boardId in annaBoards }.map { CellSlot(it.boardId, it.row, it.column) }.toSet()

        assertTrue(expected.isNotEmpty())
        assertEquals(expected, boardDao.cellSlotsOfProfile(anna).toSet())
    }

    /** L'index unique réel des positions : l'échange passe par une place hors de la grille, sans rien perdre. */
    @Test
    fun twoCellsSwapUnderTheUniqueIndex() = runBlocking {
        boardDao.insertAll(listOf(home), listOf(word(1, 0, "je"), word(0, 1, "veux")))
        val je = boardDao.allCells().single { it.label == "je" }

        boardDao.moveCell(je.id, home.id, 1, 0, 0, 1)

        assertEquals(mapOf("je" to (0 to 1), "veux" to (1 to 0)), boardDao.allCells().associate { it.label to (it.row to it.column) })
    }

    /** Ensemble ou pas du tout : la dernière écriture de l'échange échoue, aucune case ne reste hors de la grille. */
    @Test
    fun aSwapThatFailsHalfwayLeavesBothCellsInPlace() = runBlocking<Unit> {
        boardDao.insertAll(listOf(home), listOf(word(1, 0, "je"), word(0, 1, "veux")))
        val je = boardDao.allCells().single { it.label == "je" }
        database.openHelper.writableDatabase.execSQL(
            "CREATE TEMP TRIGGER fail_last_swap_write BEFORE UPDATE OF grid_row ON cells " +
                "WHEN OLD.grid_row = -1 BEGIN SELECT RAISE(ABORT, 'disk full'); END"
        )

        assertThrows(SQLiteException::class.java) { runBlocking { boardDao.moveCell(je.id, home.id, 1, 0, 0, 1) } }

        assertEquals(mapOf("je" to (1 to 0), "veux" to (0 to 1)), boardDao.allCells().associate { it.label to (it.row to it.column) })
    }

    /** Le RESTRICT réel : l'écran part avec ses dossiers imbriqués, l'autre écran et ses dossiers restent. */
    @Test
    fun aScreenIsDeletedWithItsNestedFoldersOnly() = runBlocking<Unit> {
        val vocabulary = CoreVocabulary.build { "label$it" }
        boardDao.seedIfEmpty(vocabulary.subtree(HOME_BOARD_ID), "Léo")
        val leoBoards = boardDao.allBoards()
        val house = boardDao.insertScreen(LEO.id, "Maison", vocabulary.subtree(LARGE_CELLS_HOME_ID), LARGE_CELLS_HOME_ID)
        val houseFood = boardDao.allBoards().single { it.coreBoardId == LARGE_CELLS_FOOD_ID }.id
        // Les grandes cases sont pleines : une place libérée pour le dossier.
        boardDao.allCells().singleOrNull { it.boardId == houseFood && it.row == 1 && it.column == 2 }?.let { boardDao.deleteCell(it.id) }
        val nested = boardDao.insertFolder(BoardEntity(name = "dedans", rowCount = 1, columnCount = 1), word(1, 2, "dedans").copy(boardId = houseFood))
        boardDao.insertCell(word(0, 0, "Papi").copy(boardId = nested, photoFile = "papi.jpg"))

        val deleted = boardDao.deleteScreen(LEO.id, house)

        assertEquals(3, deleted.boardCount)
        assertEquals(listOf("papi.jpg"), deleted.photoFiles)
        assertEquals(leoBoards, boardDao.allBoards())
        assertThrows(LastScreenException::class.java) { runBlocking { boardDao.deleteScreen(LEO.id, HOME_BOARD_ID) } }
    }

    /** Ensemble ou pas du tout : un utilisateur sans grille ne s'ouvrirait jamais et bloquerait l'export. */
    @Test
    fun aProfileWhoseVocabularyFailsIsNotCreated() = runBlocking {
        boardDao.insertAll(listOf(home), emptyList())
        val clashing = VocabularySeed(listOf(home), listOf(word(0, 0, "a"), word(0, 0, "b")))

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { boardDao.insertProfileWithCoreVocabulary("Anna", clashing) }
        }

        assertEquals(listOf(LEO), boardDao.allProfiles())
        assertEquals(listOf(home), boardDao.allBoards())
    }

    @Test
    fun theExitLockIsWrittenForTheTargetedProfileOnly() = runBlocking {
        val anna = ProfileEntity(id = 5, name = "Anna", startBoardId = null)
        boardDao.insertProfile(anna)

        assertEquals(1, boardDao.setExitLocked(anna.id, isLocked = false))

        assertEquals(listOf(LEO, anna.copy(isExitLocked = false)), boardDao.allProfiles())
        // Un id absent n'écrit rien : le dépôt en fait un échec.
        assertEquals(0, boardDao.setExitLocked(42, isLocked = false))
    }

    @Test
    fun reseedingRemovesOnlyTheProfilesLeftWithoutBoards() = runBlocking {
        boardDao.insertProfile(ProfileEntity(id = 5, name = "Anna", startBoardId = null))

        assertTrue(boardDao.seedIfEmpty(VocabularySeed(listOf(home), listOf(word(0, 0, "je"))), "Léo"))

        assertEquals(listOf(LEO), boardDao.allProfiles())
        assertTrue(boardDao.allBoards().all { it.profileId == LEO.id })
    }

    /** The real CASCADE and unique index of `profile_apps`, which the JVM fake only imitates. */
    @Test
    fun appsKeepTheirOrderAndLeaveWithTheirProfile() = runBlocking {
        boardDao.insertAll(listOf(home), emptyList())
        val anna = boardDao.insertProfile(ProfileEntity(name = "Anna", startBoardId = null))
        boardDao.insertAll(listOf(home.copy(id = 3, profileId = anna)), emptyList())
        boardDao.addApp(LEO.id, "org.example.video", 15)
        boardDao.addApp(LEO.id, "org.example.drawing", 30)
        boardDao.addApp(LEO.id, "org.example.video", 45)
        boardDao.addApp(anna, "org.example.music", 10)

        assertEquals(listOf("org.example.video" to 15, "org.example.drawing" to 30), boardDao.observeApps(LEO.id).first().map { it.packageName to it.minutes })
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { boardDao.insertApp(boardDao.appsOf(LEO.id).first().copy(id = 0, position = 9)) }
        }

        boardDao.deleteProfile(anna)

        assertEquals(listOf(LEO.id), boardDao.allApps().map { it.profileId }.distinct())
    }

    private fun sentence(vararg labels: String, photo: String? = null) =
        labels.map { SentenceWord(it, category = null, picture = photo?.let(Picture::Photo)) }

    /** As the board reads it: the order is the query's own, newest first. */
    private suspend fun historyOf(profileId: Long) = boardDao.observeSentenceHistory(profileId).first().map { it.toWords() }

    @Test
    fun aSentenceSaidAgainMovesToTheHeadAndTheOldestDropsPastTheLimit() = runBlocking {
        boardDao.recordSentence(LEO.id, sentence("je", "veux"))
        boardDao.recordSentence(LEO.id, sentence("eau"))
        boardDao.recordSentence(LEO.id, sentence("je", "veux"))
        assertEquals(listOf(sentence("je", "veux"), sentence("eau")), historyOf(LEO.id))

        repeat(MAX_HISTORY_SENTENCES) { index -> boardDao.recordSentence(LEO.id, sentence("mot$index")) }

        val history = historyOf(LEO.id)
        assertEquals(MAX_HISTORY_SENTENCES, history.size)
        assertEquals(sentence("mot${MAX_HISTORY_SENTENCES - 1}"), history.first())
        assertEquals(sentence("mot0"), history.last())
    }

    @Test
    fun theWordsOfASentenceComeBackInTheirOrder() = runBlocking {
        val words = listOf(
            SentenceWord("je", WordCategory.PEOPLE, Picture.Pictogram(6632)),
            SentenceWord("ai", WordCategory.VERB, Picture.Photo("cell-9.jpg"), isConjugated = true),
            SentenceWord("faim", category = null, picture = null),
        )

        boardDao.recordSentence(LEO.id, words)

        assertEquals(listOf(words), historyOf(LEO.id))
    }

    @Test
    fun aUserDeletedOrReplacedTakesTheirHistoryWithThem() = runBlocking {
        val anna = ProfileEntity(id = 2, name = "Anna", startBoardId = null)
        boardDao.insertProfile(anna)
        boardDao.insertAll(listOf(home, BoardEntity(id = 3, name = "anna", rowCount = 1, columnCount = 1, profileId = 2, screenPosition = 0)), emptyList())
        boardDao.recordSentence(LEO.id, sentence("je"))
        boardDao.recordSentence(anna.id, sentence("papa"))

        boardDao.deleteProfile(anna.id)
        assertTrue(boardDao.sentenceHistory(anna.id).isEmpty())
        assertEquals(1, boardDao.sentenceHistory(LEO.id).size)

        boardDao.replaceAll(listOf(LEO), listOf(home), emptyList(), apps = emptyList())
        assertTrue(boardDao.sentenceHistory(LEO.id).isEmpty())
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM sentence_history_words").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
    }

    @Test
    fun picturesShownOnlyByTheHistoryStayReferenced() = runBlocking {
        boardDao.insertAll(listOf(home), listOf(word(0, 0, "a").copy(pictogramId = 11, photoFile = "cell.jpg")))
        boardDao.recordSentence(LEO.id, listOf(SentenceWord("mamie", null, Picture.Photo("mamie.jpg")), SentenceWord("chat", null, Picture.Pictogram(12))))

        val referenced = boardDao.referencedImages()

        assertEquals(setOf(11L, 12L), referenced.pictogramIds)
        assertEquals(setOf("cell.jpg", "mamie.jpg"), referenced.photoFiles)
        assertEquals(listOf("mamie.jpg"), boardDao.historyPhotoFiles())
    }

    @Test
    fun eachUserKeepsTheirOwnSentencesWhateverTheOtherSays() = runBlocking {
        boardDao.insertProfile(ProfileEntity(id = 2, name = "Anna", startBoardId = null))
        boardDao.recordSentence(2, sentence("je", "veux"))
        boardDao.recordSentence(LEO.id, sentence("je", "veux"))

        repeat(MAX_HISTORY_SENTENCES) { index -> boardDao.recordSentence(LEO.id, sentence("mot$index")) }

        assertEquals(listOf(sentence("je", "veux")), historyOf(2))
        assertEquals(MAX_HISTORY_SENTENCES, historyOf(LEO.id).size)
    }

    @Test
    fun eachSentenceOptionIsWrittenToItsOwnColumnAndUser() = runBlocking {
        boardDao.insertProfile(ProfileEntity(id = 2, name = "Anna", startBoardId = null))

        assertEquals(1, boardDao.setClearsSentenceAfterSpeaking(2, true))
        assertEquals(1, boardDao.setReturnsHomeAfterFolderWord(LEO.id, true))
        // On for both: written to another option's column, it would turn that option on for the other user.
        listOf(LEO.id, 2L).forEach { assertEquals(1, boardDao.setAgreesVerbsWithSubject(it, true)) }

        val profiles = boardDao.observeProfiles().first().associateBy { it.id }
        assertEquals(listOf(false, true), listOf(LEO.id, 2L).map { profiles.getValue(it).clearsSentenceAfterSpeaking })
        assertEquals(listOf(true, false), listOf(LEO.id, 2L).map { profiles.getValue(it).returnsHomeAfterFolderWord })
        assertEquals(listOf(true, true), listOf(LEO.id, 2L).map { profiles.getValue(it).agreesVerbsWithSubject })
    }
}
