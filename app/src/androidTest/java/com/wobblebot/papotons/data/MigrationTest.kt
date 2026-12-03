package com.wobblebot.papotons.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.board.Migration4To5
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val DATABASE_NAME = "migration-test.db"

/** Invariant 4 : une base de la version 1 garde ses grilles en passant à la version 2. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PapotonsDatabase::class.java)

    @Test
    fun version1BoardsAndCellsSurviveTheMoveToVersion2() {
        helper.createDatabase(DATABASE_NAME, 1).apply {
            execSQL("INSERT INTO boards (id, name, row_count, column_count) VALUES (1, 'home', 2, 2), (2, 'folder', 1, 1)")
            execSQL(
                "INSERT INTO cells (id, board_id, grid_row, grid_column, label, linked_board_id) " +
                    "VALUES (1, 1, 0, 1, 'je', NULL), (2, 1, 1, 0, 'dossier', 2)"
            )
            close()
        }

        helper.runMigrationsAndValidate(DATABASE_NAME, 2, true).close()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = buildDatabase(context, DATABASE_NAME)
        try {
            val home = runBlocking { checkNotNull(database.boardDao().observeBoard(1).first()) }
            assertEquals("home", home.board.name)
            val word = home.cells.single { it.label == "je" }
            assertEquals(0 to 1, word.row to word.column)
            assertNull(word.pictogramId)
            assertNull(word.category)
            assertEquals(2L, home.cells.single { it.label == "dossier" }.linkedBoardId)
        } finally {
            database.close()
        }
    }

    @Test
    fun version2CellsGainEmptyPhotoAndSpokenText() {
        helper.createDatabase(DATABASE_NAME, 2).apply {
            execSQL("INSERT INTO boards (id, name, row_count, column_count) VALUES (1, 'home', 2, 2)")
            execSQL(
                "INSERT INTO cells (id, board_id, grid_row, grid_column, label, linked_board_id, pictogram_id, word_category) " +
                    "VALUES (1, 1, 1, 0, 'eau', NULL, 32464, 'NOUN')"
            )
            close()
        }

        helper.runMigrationsAndValidate(DATABASE_NAME, 3, true).close()

        val database = buildDatabase(InstrumentationRegistry.getInstrumentation().targetContext, DATABASE_NAME)
        try {
            val cell = runBlocking { checkNotNull(database.boardDao().observeBoard(1).first()) }.cells.single()
            assertEquals(Triple("eau", 1 to 0, 32464L), Triple(cell.label, cell.row to cell.column, cell.pictogramId))
            assertNull(cell.photoFile)
            assertNull(cell.spokenText)
        } finally {
            database.close()
        }
    }

    /**
     * Les grilles deviennent celles d'un premier utilisateur, sans qu'aucune case ni aucun lien ne
     * se perde. Chaîne de dossiers où le parent a un id plus grand que l'enfant ; un 13 visé par un
     * dossier (avant les tailles, un dossier de l'adulte) ne doit pas passer pour un accueil, un 7
     * libre si.
     */
    @Test
    fun version3BoardsBecomeTheFirstProfileWithoutLosingAnything() {
        helper.createDatabase(DATABASE_NAME, 3).apply {
            execSQL(
                "INSERT INTO boards (id, name, row_count, column_count) VALUES " +
                    "(1, 'home', 2, 2), (2, 'food', 1, 1), (7, 'medium', 1, 1), (13, 'Mamie', 1, 2), (1000, 'animaux', 1, 1)"
            )
            execSQL(
                "INSERT INTO cells (id, board_id, grid_row, grid_column, label, linked_board_id) VALUES " +
                    "(1, 1, 0, 0, 'je', NULL), (2, 1, 0, 1, 'manger', 2), (3, 1, 1, 0, 'Mamie', 13), " +
                    "(4, 13, 0, 0, 'animaux', 1000), (5, 1000, 0, 0, 'chat', NULL), (6, 13, 0, 1, 'bisou', NULL)"
            )
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        helper.runMigrationsAndValidate(DATABASE_NAME, 4, true, migration3To4(context)).apply {
            query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
            close()
        }

        val database = buildDatabase(context, DATABASE_NAME)
        try {
            val (profiles, boards, cells) = runBlocking { database.boardDao().snapshot() }
            // Protégé par la valeur par défaut de la colonne, comme un nouvel utilisateur.
            assertEquals(listOf(ProfileEntity(1, context.getString(R.string.profile_default_name), startBoardId = null, isExitLocked = true)), profiles)
            assertEquals(listOf(1L, 2L, 7L, 13L, 1000L), boards.map { it.id })
            assertTrue(boards.all { it.profileId == 1L })
            assertEquals(listOf(1L, 2L, 7L, null, null), boards.map { it.coreBoardId })
            assertEquals(6, cells.size)
            assertEquals(mapOf("manger" to 2L, "Mamie" to 13L, "animaux" to 1000L), cells.filter { it.linkedBoardId != null }.associate { it.label to it.linkedBoardId })
        } finally {
            database.close()
        }
    }

    /**
     * L'écran de départ de chaque utilisateur devient son premier écran, sans qu'aucun id, aucune case
     * ni aucun lien ne bouge. Léo avait choisi les moyennes ; Anna n'avait rien choisi, et son accueil
     * a un id plus grand que son dossier ; Zoé visait la grille de Léo (restauration) : son accueil.
     */
    @Test
    fun version4StartBoardsBecomeFirstScreensWithoutLosingAnything() {
        helper.createDatabase(DATABASE_NAME, 4).apply {
            execSQL("INSERT INTO profiles (id, name, start_board_id) VALUES (1, 'Léo', 7), (2, 'Anna', NULL), (3, 'Zoé', 1)")
            execSQL(
                "INSERT INTO boards (id, name, row_count, column_count, profile_id, core_board_id) VALUES " +
                    "(1, 'home', 2, 2, 1, 1), (2, 'food', 1, 1, 1, 2), (7, 'medium', 1, 1, 1, 7), " +
                    "(1000, 'food', 1, 1, 2, 2), (1001, 'home', 2, 3, 2, 1), (1100, 'home', 1, 1, 3, 1)"
            )
            execSQL(
                "INSERT INTO cells (id, board_id, grid_row, grid_column, label, linked_board_id) VALUES " +
                    "(1, 1, 0, 0, 'manger', 2), (2, 7, 0, 0, 'je', NULL), (3, 1001, 1, 2, 'manger', 1000), (4, 1000, 0, 0, 'pomme', NULL)"
            )
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        val cellsBefore = listOf(
            listOf<Any?>(1L, 1L, 0L, 0L, "manger", 2L),
            listOf<Any?>(2L, 7L, 0L, 0L, "je", null),
            listOf<Any?>(3L, 1001L, 1L, 2L, "manger", 1000L),
            listOf<Any?>(4L, 1000L, 0L, 0L, "pomme", null),
        )

        helper.runMigrationsAndValidate(DATABASE_NAME, 5, true, Migration4To5).apply {
            query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
            close()
        }

        val database = buildDatabase(context, DATABASE_NAME)
        try {
            val (_, boards, cells) = runBlocking { database.boardDao().snapshot() }
            assertEquals(listOf(1L, 2L, 7L, 1000L, 1001L, 1100L), boards.map { it.id })
            assertEquals(listOf(null, null, 0, null, 0, 0), boards.map { it.screenPosition })
            // Chaque case à sa place, avec son lien : la migration n'en touche aucune (invariants 3 et 4).
            assertEquals(cellsBefore, cells.sortedBy { it.id }.map { listOf(it.id, it.boardId, it.row.toLong(), it.column.toLong(), it.label, it.linkedBoardId) })
            assertEquals(1001L, runBlocking { database.boardDao().firstScreenOf(2) })
        } finally {
            database.close()
        }
    }

    /**
     * Une colonne ajoutée, rien de recréé : chaque utilisateur garde son nom et son option de sortie,
     * prend la voix automatique, et aucune grille ni case ne bouge (la clé étrangère des grilles vers
     * les utilisateurs tient).
     */
    @Test
    fun version5ProfilesGainTheAutomaticVoiceWithoutLosingAnything() {
        helper.createDatabase(DATABASE_NAME, 5).apply {
            execSQL("INSERT INTO profiles (id, name, start_board_id, is_exit_locked) VALUES (1, 'Léo', NULL, 1), (2, 'Anna', NULL, 0)")
            execSQL(
                "INSERT INTO boards (id, name, row_count, column_count, profile_id, core_board_id, screen_position) VALUES " +
                    "(1, 'home', 2, 2, 1, 1, 0), (2, 'food', 1, 1, 1, 2, NULL), (1000, 'home', 2, 3, 2, 1, 0)"
            )
            execSQL(
                "INSERT INTO cells (id, board_id, grid_row, grid_column, label, linked_board_id) VALUES " +
                    "(1, 1, 0, 1, 'manger', 2), (2, 1000, 1, 2, 'moi', NULL)"
            )
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        helper.runMigrationsAndValidate(DATABASE_NAME, 6, true).apply {
            query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
            close()
        }

        val database = buildDatabase(context, DATABASE_NAME)
        try {
            val (profiles, boards, cells) = runBlocking { database.boardDao().snapshot() }
            assertEquals(listOf(Triple(1L, "Léo", true), Triple(2L, "Anna", false)), profiles.map { Triple(it.id, it.name, it.isExitLocked) })
            assertEquals(listOf(null, null), profiles.map { it.voiceName })
            assertEquals(listOf(1L to 1L, 2L to 1L, 1000L to 2L), boards.map { it.id to it.profileId })
            assertEquals(
                listOf(listOf<Any?>(1L, 1L, 0L, 1L, "manger", 2L), listOf<Any?>(2L, 1000L, 1L, 2L, "moi", null)),
                cells.sortedBy { it.id }.map { listOf(it.id, it.boardId, it.row.toLong(), it.column.toLong(), it.label, it.linkedBoardId) },
            )
        } finally {
            database.close()
        }
    }

    /** Les colonnes d'une appli arrivent vides : aucune case ne change ni ne bouge (invariants 3 et 4). */
    @Test
    fun version6CellsGainNoAppAndKeepEverything() {
        helper.createDatabase(DATABASE_NAME, 6).apply {
            execSQL("INSERT INTO profiles (id, name, start_board_id, is_exit_locked) VALUES (1, 'Léo', NULL, 1)")
            execSQL("INSERT INTO boards (id, name, row_count, column_count, profile_id, core_board_id, screen_position) VALUES (1, 'home', 2, 2, 1, 1, 0), (2, 'food', 1, 1, 1, 2, NULL)")
            execSQL(
                "INSERT INTO cells (id, board_id, grid_row, grid_column, label, linked_board_id, pictogram_id, word_category, photo_file, spoken_text) VALUES " +
                    "(1, 1, 1, 0, 'manger', 2, 4610, 'VERB', NULL, NULL), (2, 1, 0, 1, 'eau', NULL, 32464, 'NOUN', NULL, 'de l''eau')"
            )
            close()
        }

        helper.runMigrationsAndValidate(DATABASE_NAME, 7, true).close()

        val database = buildDatabase(InstrumentationRegistry.getInstrumentation().targetContext, DATABASE_NAME)
        try {
            val cells = runBlocking { database.boardDao().snapshot() }.cells.sortedBy { it.id }
            assertEquals(
                listOf(listOf<Any?>(1L, 1L, 1, 0, "manger", 2L, null), listOf<Any?>(2L, 1L, 0, 1, "eau", null, "de l'eau")),
                cells.map { listOf(it.id, it.boardId, it.row, it.column, it.label, it.linkedBoardId, it.spokenText) },
            )
        } finally {
            database.close()
        }
    }

    /** Une colonne ajoutée, rien de recréé : chaque utilisateur garde voix et option de sortie, à la vitesse normale. */
    @Test
    fun version7ProfilesGainTheNormalSpeedAndKeepEverything() {
        helper.createDatabase(DATABASE_NAME, 7).apply {
            execSQL("INSERT INTO profiles (id, name, start_board_id, is_exit_locked, voice_name) VALUES (1, 'Léo', NULL, 0, 'fr-fr-x-leo'), (2, 'Anna', NULL, 1, NULL)")
            execSQL("INSERT INTO boards (id, name, row_count, column_count, profile_id, core_board_id, screen_position) VALUES (1, 'home', 2, 2, 1, 1, 0), (1000, 'home', 2, 3, 2, 1, 0)")
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        helper.runMigrationsAndValidate(DATABASE_NAME, 8, true).apply {
            query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
            close()
        }

        val database = buildDatabase(context, DATABASE_NAME)
        try {
            val (profiles, boards, _) = runBlocking { database.boardDao().snapshot() }
            assertEquals(
                listOf(listOf<Any?>(1L, "Léo", false, "fr-fr-x-leo"), listOf<Any?>(2L, "Anna", true, null)),
                profiles.map { listOf(it.id, it.name, it.isExitLocked, it.voiceName) },
            )
            assertEquals(listOf(SpeechRate.NORMAL.percent, SpeechRate.NORMAL.percent), profiles.map { it.speechRatePercent })
            assertEquals(listOf(1L to 1L, 1000L to 2L), boards.map { it.id to it.profileId })
        } finally {
            database.close()
        }
    }

    /** Une colonne ajoutée, rien de recréé : chaque utilisateur garde voix, vitesse et option de sortie, en clair. */
    @Test
    fun version8ProfilesGainTheLightThemeAndKeepEverything() {
        helper.createDatabase(DATABASE_NAME, 8).apply {
            execSQL("INSERT INTO profiles (id, name, start_board_id, is_exit_locked, voice_name, speech_rate_percent) VALUES (1, 'Léo', NULL, 0, 'fr-fr-x-leo', 75), (2, 'Anna', NULL, 1, NULL, 100)")
            execSQL("INSERT INTO boards (id, name, row_count, column_count, profile_id, core_board_id, screen_position) VALUES (1, 'home', 2, 2, 1, 1, 0), (1000, 'home', 2, 3, 2, 1, 0)")
            close()
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        helper.runMigrationsAndValidate(DATABASE_NAME, 9, true).apply {
            query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
            close()
        }

        val database = buildDatabase(context, DATABASE_NAME)
        try {
            val (profiles, boards, _) = runBlocking { database.boardDao().snapshot() }
            assertEquals(
                listOf(listOf<Any?>(1L, "Léo", false, "fr-fr-x-leo", 75), listOf<Any?>(2L, "Anna", true, null, 100)),
                profiles.map { listOf(it.id, it.name, it.isExitLocked, it.voiceName, it.speechRatePercent) },
            )
            assertEquals(listOf(ThemeChoice.LIGHT.storedValue, ThemeChoice.LIGHT.storedValue), profiles.map { it.theme })
            assertEquals(listOf(1L to 1L, 1000L to 2L), boards.map { it.id to it.profileId })
        } finally {
            database.close()
        }
    }

    /**
     * Première recréation de `cells` : Room la recopie sans les colonnes d'appli. Ids, places, dossiers,
     * photos et textes dits restent (invariants 3 et 4) ; une case qui ouvrait une appli redevient un mot.
     */
    @Test
    fun version9CellsLoseTheirAppAndKeepEverythingElse() {
        helper.createDatabase(DATABASE_NAME, 9).apply {
            execSQL("INSERT INTO profiles (id, name, start_board_id, is_exit_locked, voice_name, speech_rate_percent, theme) VALUES (1, 'Léo', NULL, 1, NULL, 100, 'light')")
            execSQL("INSERT INTO boards (id, name, row_count, column_count, profile_id, core_board_id, screen_position) VALUES (1, 'home', 2, 2, 1, 1, 0), (2, 'food', 1, 1, 1, 2, NULL)")
            execSQL(
                "INSERT INTO cells (id, board_id, grid_row, grid_column, label, linked_board_id, pictogram_id, word_category, photo_file, spoken_text, app_package, app_minutes) VALUES " +
                    "(7, 1, 1, 0, 'manger', 2, 4610, 'VERB', NULL, NULL, NULL, NULL), " +
                    "(3, 1, 0, 1, 'eau', NULL, NULL, 'NOUN', 'cell-3.jpg', 'de l''eau', NULL, NULL), " +
                    "(5, 1, 1, 1, 'Dessin', NULL, NULL, NULL, NULL, NULL, 'org.example.drawing', 15)"
            )
            close()
        }

        helper.runMigrationsAndValidate(DATABASE_NAME, 10, true).apply {
            query("PRAGMA foreign_key_check").use { assertEquals(0, it.count) }
            close()
        }

        val database = buildDatabase(InstrumentationRegistry.getInstrumentation().targetContext, DATABASE_NAME)
        try {
            val snapshot = runBlocking { database.boardDao().snapshot() }
            assertEquals(
                listOf(
                    listOf<Any?>(3L, 1L, 0, 1, "eau", null, null, "cell-3.jpg", "de l'eau"),
                    listOf<Any?>(5L, 1L, 1, 1, "Dessin", null, null, null, null),
                    listOf<Any?>(7L, 1L, 1, 0, "manger", 2L, 4610L, null, null),
                ),
                snapshot.cells.sortedBy { it.id }.map { listOf(it.id, it.boardId, it.row, it.column, it.label, it.linkedBoardId, it.pictogramId, it.photoFile, it.spokenText) },
            )
            assertTrue(snapshot.apps.isEmpty())
            // The unique index came back with the table: two cells still cannot share a place.
            assertThrows(SQLiteConstraintException::class.java) {
                database.openHelper.writableDatabase.execSQL("INSERT INTO cells (board_id, grid_row, grid_column, label) VALUES (1, 1, 1, 'double')")
            }
        } finally {
            database.close()
        }
    }

    /** Version 11: an empty history of sentences, cleared with its user, and the users' new options off; nothing else moves (invariant 4). */
    @Test
    fun version10GainsAnEmptySentenceHistoryAndKeepsEverything() {
        helper.createDatabase(DATABASE_NAME, 10).apply {
            execSQL("INSERT INTO profiles (id, name, start_board_id, is_exit_locked, voice_name, speech_rate_percent, theme) VALUES (1, 'Léo', NULL, 0, 'fr-a', 80, 'dark')")
            execSQL("INSERT INTO boards (id, name, row_count, column_count, profile_id, core_board_id, screen_position) VALUES (1, 'home', 2, 2, 1, 1, 0)")
            execSQL("INSERT INTO cells (id, board_id, grid_row, grid_column, label, linked_board_id, pictogram_id, word_category, photo_file, spoken_text) VALUES (3, 1, 0, 1, 'eau', NULL, 7, 'NOUN', 'cell-3.jpg', NULL)")
            close()
        }

        helper.runMigrationsAndValidate(DATABASE_NAME, 11, true).apply {
            query("SELECT COUNT(*) FROM sentence_history").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
            query("SELECT name, is_exit_locked, voice_name, speech_rate_percent, theme, clears_sentence_after_speaking, returns_home_after_folder_word FROM profiles").use {
                it.moveToFirst()
                assertEquals(
                    listOf<Any?>("Léo", 0, "fr-a", 80, "dark", 0, 0),
                    listOf(it.getString(0), it.getInt(1), it.getString(2), it.getInt(3), it.getString(4), it.getInt(5), it.getInt(6)),
                )
            }
            query("SELECT label, pictogram_id, photo_file FROM cells").use {
                it.moveToFirst()
                assertEquals(listOf<Any?>("eau", 7L, "cell-3.jpg"), listOf(it.getString(0), it.getLong(1), it.getString(2)))
            }
            // The foreign key came with the new table: a user's sentences leave with the user.
            execSQL("PRAGMA foreign_keys = ON")
            execSQL("INSERT INTO sentence_history (id, profile_id) VALUES (1, 1)")
            execSQL("INSERT INTO sentence_history_words (sentence_id, position, label, word_category, pictogram_id, photo_file, is_conjugated) VALUES (1, 0, 'eau', NULL, NULL, NULL, 0)")
            execSQL("DELETE FROM cells")
            execSQL("DELETE FROM boards")
            execSQL("DELETE FROM profiles")
            query("SELECT COUNT(*) FROM sentence_history_words").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
            close()
        }
    }

    /** Version 12: the verb agreement off for every user, the words of the history not taken in the forms page; nothing else moves (invariant 4). */
    @Test
    fun version11GainsTheVerbAgreementOffAndKeepsTheHistory() {
        helper.createDatabase(DATABASE_NAME, 11).apply {
            execSQL(
                "INSERT INTO profiles (id, name, start_board_id, is_exit_locked, voice_name, speech_rate_percent, theme, clears_sentence_after_speaking, " +
                    "returns_home_after_folder_word) VALUES (1, 'Léo', NULL, 0, 'fr-a', 80, 'dark', 1, 1)",
            )
            execSQL("INSERT INTO sentence_history (id, profile_id) VALUES (1, 1)")
            execSQL("INSERT INTO sentence_history_words (sentence_id, position, label, word_category, pictogram_id, photo_file, is_conjugated) VALUES (1, 0, 'il', 'PEOPLE', 4, NULL, 0)")
            execSQL("INSERT INTO sentence_history_words (sentence_id, position, label, word_category, pictogram_id, photo_file, is_conjugated) VALUES (1, 1, 'voulais', 'VERB', NULL, 'cell-9.jpg', 1)")
            close()
        }

        helper.runMigrationsAndValidate(DATABASE_NAME, 12, true).apply {
            query("SELECT name, clears_sentence_after_speaking, returns_home_after_folder_word, agrees_verbs_with_subject FROM profiles").use {
                it.moveToFirst()
                assertEquals(listOf<Any?>("Léo", 1, 1, 0), listOf(it.getString(0), it.getInt(1), it.getInt(2), it.getInt(3)))
            }
            query("SELECT label, word_category, pictogram_id, photo_file, is_conjugated, is_from_forms_page FROM sentence_history_words ORDER BY position").use {
                val rows = buildList {
                    while (it.moveToNext()) add(listOf<Any?>(it.getString(0), it.getString(1), if (it.isNull(2)) null else it.getLong(2), it.getString(3), it.getInt(4), it.getInt(5)))
                }
                assertEquals(listOf(listOf<Any?>("il", "PEOPLE", 4L, null, 0, 0), listOf<Any?>("voulais", "VERB", null, "cell-9.jpg", 1, 0)), rows)
            }
            close()
        }
    }
}
