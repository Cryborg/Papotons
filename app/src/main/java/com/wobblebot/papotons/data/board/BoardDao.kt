package com.wobblebot.papotons.data.board

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.wobblebot.papotons.apps.isValidApp
import com.wobblebot.papotons.apps.MAX_APPS_PER_PROFILE
import com.wobblebot.papotons.backup.MAX_BOARD_ID
import com.wobblebot.papotons.backup.MAX_BOARDS
import com.wobblebot.papotons.backup.MAX_CELLS
import com.wobblebot.papotons.data.history.MAX_HISTORY_SENTENCES
import com.wobblebot.papotons.data.history.SentenceHistoryEntity
import com.wobblebot.papotons.data.history.SentenceHistoryWordEntity
import com.wobblebot.papotons.data.history.SentenceWithWords
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.MAX_PROFILES
import com.wobblebot.papotons.data.profile.ProfileAppEntity
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.FolderChoice
import com.wobblebot.papotons.domain.isInsideGrid
import com.wobblebot.papotons.grammar.SentenceWord
import kotlinx.coroutines.flow.Flow

private const val TAG = "BoardDao"

/** Ce qu'une suppression a emporté : les photos de ses cases n'ont plus de raison d'exister. */
data class DeletedCells(val boardCount: Int, val photoFiles: List<String>)

/** La case à modifier a disparu entre l'ouverture de l'éditeur et l'enregistrement. */
class CellNotFoundException(cellId: Long) : SQLiteException("Cell $cellId not found")

/**
 * La case a changé depuis sa lecture : sa photo depuis l'ouverture de l'éditeur (l'écrire remettrait
 * une photo déjà effacée et ferait effacer la nouvelle), ou sa place depuis le début d'un déplacement.
 */
class CellChangedException(cellId: Long) : SQLiteException("Cell $cellId changed since it was read")

/** The target slot is outside its board, which may have shrunk since the editor opened. */
class SlotGoneException(boardId: Long, row: Int, column: Int) : SQLiteException("Slot ($row, $column) is outside board $boardId")

/**
 * Les grilles créées par l'adulte, et les copies du vocabulaire de base des utilisateurs ajoutés,
 * commencent ici : 1 à 999 restent aux ids de `CoreVocabulary` (la copie de la graine ou de la
 * migration), qui peut encore ajouter des grilles à id fixe après les premières installations.
 */
const val FIRST_USER_BOARD_ID = 1000L

/** The first negative rank a moved screen takes until it gets its own; the next ones go down. */
private const val FIRST_TEMPORARY_SCREEN_POSITION = -1

/** La place, hors de toute grille, que prend une case le temps d'un échange. */
private const val SWAP_CELL_ROW = -1
private const val SWAP_CELL_COLUMN = -1

/** Supprimer le dernier utilisateur qui a des grilles viderait la base : refusé. */
class LastProfileException(profileId: Long) : SQLiteException("Profile $profileId is the last one with boards")

/** L'utilisateur visé a disparu entre la lecture et l'écriture. */
class ProfileNotFoundException(profileId: Long) : SQLiteException("Profile $profileId not found")

/** Déjà [MAX_PROFILES] utilisateurs, ou trop de grilles : la sauvegarde refuserait le suivant. */
class TooManyProfilesException : SQLiteException("Too many profiles")

/** The board that would hold a new cell is gone (no slot, no profile to attach a new folder to). */
class BoardNotFoundException(boardId: Long) : SQLiteException("Board $boardId not found")

/** Le dossier choisi a disparu, est un écran, appartient à un autre utilisateur, est déjà ouvert depuis la grille, ou y poser la case ferait une boucle. */
class FolderNotLinkableException(folderBoardId: Long, reason: String) : SQLiteException("Folder $folderBoardId cannot be linked: $reason")

/** Au-delà, la sauvegarde refuserait la base : l'export doit rester possible (invariant 4). */
class TooManyBoardsException : SQLiteException("Too many boards")

/** Au-delà, la sauvegarde refuserait la base : l'export doit rester possible (invariant 4). */
class TooManyCellsException : SQLiteException("Too many cells")

/** Un paquet mal formé ou un temps hors bornes : la sauvegarde le refuserait (invariant 4). */
class InvalidAppException(packageName: String) : SQLiteException("Invalid app $packageName")

/** Already [MAX_APPS_PER_PROFILE] apps: the backup would refuse the next one. */
class TooManyAppsException : SQLiteException("Too many apps")

/** Toute la base, lue d'un coup : une sauvegarde cohérente. */
data class DatabaseSnapshot(
    val profiles: List<ProfileEntity>,
    val boards: List<BoardEntity>,
    val cells: List<CellEntity>,
    val apps: List<ProfileAppEntity>,
)

/** Les pictos (embarqués ou téléchargés) et les photos visés par les cases et par l'historique des phrases, lus d'un coup avec le nombre de grilles. */
data class ReferencedImages(val boardCount: Int, val pictogramIds: Set<Long>, val photoFiles: Set<String>)

@Dao
abstract class BoardDao {
    @Query("SELECT COUNT(*) FROM boards")
    abstract suspend fun countBoards(): Int

    @Query("SELECT COUNT(*) FROM cells")
    abstract suspend fun countCells(): Int

    @Query("SELECT MAX(id) FROM boards")
    abstract suspend fun largestBoardId(): Long?

    // ABORT seulement, jamais REPLACE : REPLACE supprime puis réinsère la ligne, et la
    // clé étrangère en CASCADE effacerait au passage toutes les cases de la grille.
    // Les grilles d'abord : les clés étrangères des cases sont vérifiées à chaque ligne.
    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertAll(boards: List<BoardEntity>, cells: List<CellEntity>)

    /**
     * Inserts [seed] (the subtree of the home [homeCoreBoardId], fixed ids of `CoreVocabulary`) if no board
     * exists yet, for the user with the lowest id, created as [defaultProfileName] if there is none; the home
     * becomes their first screen. True if the insertion took place.
     */
    @Transaction
    open suspend fun seedIfEmpty(seed: VocabularySeed, homeCoreBoardId: Long, defaultProfileName: String): Boolean {
        if (countBoards() > 0) return false
        val profileId = smallestProfileId() ?: insertProfile(ProfileEntity(FIRST_PROFILE_ID, defaultProfileName, startBoardId = null))
        val boards = seed.boards.map { it.copy(profileId = profileId, coreBoardId = it.id) }
        insertAll(boards.asScreen(rootCoreBoardId = homeCoreBoardId, position = FIRST_SCREEN_POSITION, name = null), seed.cells)
        // Les autres, restés sans grille (base abîmée), ne s'ouvriraient jamais et rendraient l'export impossible.
        val removed = deleteProfilesWithoutBoards()
        if (removed > 0) Log.w(TAG, "$removed profiles without boards removed while reseeding")
        return true
    }

    @Query("DELETE FROM profiles WHERE id NOT IN (SELECT profile_id FROM boards)")
    abstract suspend fun deleteProfilesWithoutBoards(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertProfile(profile: ProfileEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertProfiles(profiles: List<ProfileEntity>)

    @Query("SELECT * FROM profiles ORDER BY id")
    abstract suspend fun allProfiles(): List<ProfileEntity>

    @Query("SELECT * FROM profiles ORDER BY id")
    abstract fun observeProfiles(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles WHERE id = :profileId")
    abstract suspend fun profile(profileId: Long): ProfileEntity?

    @Query("SELECT COUNT(*) FROM profiles")
    abstract suspend fun countProfiles(): Int

    @Query("SELECT MIN(id) FROM profiles")
    abstract suspend fun smallestProfileId(): Long?

    @Query("UPDATE profiles SET name = :name WHERE id = :profileId")
    abstract suspend fun renameProfile(profileId: Long, name: String): Int

    @Query("UPDATE profiles SET is_exit_locked = :isLocked WHERE id = :profileId")
    abstract suspend fun setExitLocked(profileId: Long, isLocked: Boolean): Int

    @Query("UPDATE profiles SET voice_name = :voiceName WHERE id = :profileId")
    abstract suspend fun setVoice(profileId: Long, voiceName: String?): Int

    @Query("UPDATE profiles SET speech_rate_percent = :percent WHERE id = :profileId")
    abstract suspend fun setSpeechRate(profileId: Long, percent: Int): Int

    @Query("UPDATE profiles SET theme = :theme WHERE id = :profileId")
    abstract suspend fun setTheme(profileId: Long, theme: String): Int

    @Query("UPDATE profiles SET clears_sentence_after_speaking = :isOn WHERE id = :profileId")
    abstract suspend fun setClearsSentenceAfterSpeaking(profileId: Long, isOn: Boolean): Int

    @Query("UPDATE profiles SET returns_home_after_folder_word = :isOn WHERE id = :profileId")
    abstract suspend fun setReturnsHomeAfterFolderWord(profileId: Long, isOn: Boolean): Int

    @Query("UPDATE profiles SET agrees_verbs_with_subject = :isOn WHERE id = :profileId")
    abstract suspend fun setAgreesVerbsWithSubject(profileId: Long, isOn: Boolean): Int

    @Query("DELETE FROM profiles WHERE id = :profileId")
    abstract suspend fun deleteProfileRow(profileId: Long): Int

    @Query("SELECT EXISTS(SELECT 1 FROM boards WHERE profile_id = :profileId)")
    abstract suspend fun hasBoards(profileId: Long): Boolean

    /** Le plus petit utilisateur qui a des grilles. */
    @Query("SELECT MIN(profile_id) FROM boards")
    abstract suspend fun smallestProfileWithBoards(): Long?

    /** Le plus petit utilisateur, autre que [profileId], qui a des grilles. */
    @Query("SELECT MIN(profile_id) FROM boards WHERE profile_id != :profileId")
    abstract suspend fun smallestOtherProfileWithBoards(profileId: Long): Long?

    @Query("SELECT profile_id FROM boards WHERE id = :boardId")
    abstract suspend fun profileOf(boardId: Long): Long?

    @Query("SELECT MIN(id) FROM boards WHERE profile_id = :profileId")
    abstract suspend fun smallestBoardIdOf(profileId: Long): Long?

    @Query("SELECT EXISTS(SELECT 1 FROM boards WHERE id = :boardId AND profile_id = :profileId AND screen_position IS NOT NULL)")
    abstract suspend fun isScreenOf(boardId: Long, profileId: Long): Boolean

    /** Son premier écran, dans l'ordre des onglets ; `null` s'il n'en a aucun (base abîmée). */
    @Query("SELECT id FROM boards WHERE profile_id = :profileId AND screen_position IS NOT NULL ORDER BY screen_position LIMIT 1")
    abstract suspend fun firstScreenOf(profileId: Long): Long?

    /** Les écrans de tous les utilisateurs. */
    @Query("SELECT id FROM boards WHERE screen_position IS NOT NULL")
    abstract suspend fun allScreenIds(): List<Long>

    @Query("SELECT * FROM boards WHERE profile_id = :profileId AND screen_position IS NOT NULL ORDER BY screen_position")
    abstract suspend fun screensOf(profileId: Long): List<BoardEntity>

    /** Les écrans de l'utilisateur à qui appartient [boardId], dans l'ordre ; vide si la grille n'existe pas. */
    @Query(
        "SELECT * FROM boards WHERE screen_position IS NOT NULL " +
            "AND profile_id = (SELECT profile_id FROM boards WHERE id = :boardId) ORDER BY screen_position"
    )
    abstract fun observeScreensOfOwner(boardId: Long): Flow<List<BoardEntity>>

    /** The boards of [boardIds] that exist, in no particular order. */
    @Query("SELECT * FROM boards WHERE id IN (:boardIds)")
    abstract fun observeBoards(boardIds: List<Long>): Flow<List<BoardEntity>>

    @Query("UPDATE boards SET screen_position = :position WHERE id = :boardId")
    abstract suspend fun setScreenPosition(boardId: Long, position: Int)

    /** Rend le nombre d'écrans renommés : 0 si [boardId] n'est pas (ou plus) un écran de [profileId]. */
    @Query("UPDATE boards SET name = :name WHERE id = :boardId AND profile_id = :profileId AND screen_position IS NOT NULL")
    abstract suspend fun renameScreen(profileId: Long, boardId: Long, name: String): Int

    @Query("UPDATE boards SET row_count = :rowCount, column_count = :columnCount WHERE id = :boardId")
    abstract suspend fun setBoardDimensions(boardId: Long, rowCount: Int, columnCount: Int)

    /** Without a list of ids: a restored screen can have more than 999 folders (SQLite's bound below API 31). */
    @Query("SELECT board_id AS boardId, grid_row AS `row`, grid_column AS `column` FROM cells WHERE board_id IN (SELECT id FROM boards WHERE profile_id = :profileId)")
    abstract suspend fun cellSlotsOfProfile(profileId: Long): List<CellSlot>

    /** For each size where the screen [boardId] of [profileId] would not fit, the name of the first board that prevents it. */
    @Transaction
    open suspend fun blockedScreenSizes(profileId: Long, boardId: Long): Map<BoardSize, String> {
        val boards = boardsWithScreen(profileId, boardId)
        val ownFolders = ownFoldersOf(boardId, boards, folderCellsOfProfile(profileId))
        val slots = cellSlotsOfProfile(profileId)
        val names = boards.associate { it.id to it.name }
        return BoardSize.entries.mapNotNull { size ->
            blockingBoardOf(screenResize(boardId, size, boards, ownFolders), boards, slots)?.let { size to names.getValue(it) }
        }.toMap()
    }

    /**
     * Renames the screen [boardId] of [profileId] and, if [size] is not `null`, moves it to that size with its
     * own folders ([screenResize]), all or nothing: refused ([ScreenDoesNotFitException]) if a cell would no
     * longer fit where it is. Everything is checked before the first write. Returns the number of boards resized.
     */
    @Transaction
    open suspend fun editScreen(profileId: Long, boardId: Long, name: String, size: BoardSize?): Int {
        val boards = boardsWithScreen(profileId, boardId)
        val changed = if (size == null) {
            emptyMap()
        } else {
            val resize = screenResize(boardId, size, boards, ownFoldersOf(boardId, boards, folderCellsOfProfile(profileId)))
            blockingBoardOf(resize, boards, cellSlotsOfProfile(profileId))?.let { throw ScreenDoesNotFitException(boardId, it) }
            val boardsById = boards.associateBy { it.id }
            resize.filter { (id, target) -> boardsById[id]?.let { BoardDimensions(it.rowCount, it.columnCount) != target } == true }
        }
        renameScreen(profileId, boardId, name)
        changed.forEach { (id, target) -> setBoardDimensions(id, target.rowCount, target.columnCount) }
        return changed.size
    }

    /** The boards of [profileId], the screen [boardId] among them ([ScreenNotFoundException] otherwise). */
    private suspend fun boardsWithScreen(profileId: Long, boardId: Long): List<BoardEntity> =
        boardsOfProfile(profileId).also { boards ->
            if (boards.none { it.id == boardId && it.screenPosition != null }) throw ScreenNotFoundException(boardId)
        }

    /**
     * A new user and their copy of the core vocabulary ([seed], the subtree of the home [homeCoreBoardId],
     * ids of `CoreVocabulary`), together or not at all; never beyond [MAX_PROFILES]. Returns their id.
     */
    @Transaction
    open suspend fun insertProfileWithCoreVocabulary(name: String, seed: VocabularySeed, homeCoreBoardId: Long): Long {
        // Au-delà, la sauvegarde refuserait la base : l'export doit rester possible (invariant 4).
        val firstBoardId = nextUserBoardId()
        if (countProfiles() >= MAX_PROFILES || isOverExportLimits(seed, firstBoardId)) throw TooManyProfilesException()
        val profileId = insertProfile(ProfileEntity(name = name, startBoardId = null))
        val copy = seed.forProfile(profileId, firstBoardId)
        insertAll(copy.boards.asScreen(rootCoreBoardId = homeCoreBoardId, position = FIRST_SCREEN_POSITION, name = null), copy.cells)
        return profileId
    }

    /**
     * Un nouvel écran vide de [profileId] : une grille aux dimensions d'accueil de [size], nommée [name], rangée
     * après le dernier écran ; elle retient l'accueil de sa taille dans `CoreVocabulary`, s'il en a un. Jamais
     * au-delà de [MAX_SCREENS] écrans ni de [MAX_BOARDS] grilles. Rend l'id de l'écran.
     */
    @Transaction
    open suspend fun insertScreen(profileId: Long, name: String, size: BoardSize): Long {
        if (profile(profileId) == null) throw ProfileNotFoundException(profileId)
        val screens = screensOf(profileId)
        val position = (screens.mapNotNull { it.screenPosition }.maxOrNull() ?: (FIRST_SCREEN_POSITION - 1)) + 1
        val root = BoardEntity(
            id = nextUserBoardId(),
            name = name,
            rowCount = size.homeRowCount,
            columnCount = size.homeColumnCount,
            profileId = profileId,
            coreBoardId = size.homeBoardId,
            screenPosition = position,
        )
        // Au-delà des grilles ou du rang, la sauvegarde refuserait la base : l'export doit rester possible
        // (invariant 4). Un rang maximal ne vient que d'une sauvegarde modifiée à la main : la récupération
        // d'une copie abîmée renumérote ses écrans à la suite.
        val isOverLimits = isOverExportLimits(VocabularySeed(boards = listOf(root), cells = emptyList()), root.id)
        if (screens.size >= MAX_SCREENS || isOverLimits || position > MAX_SCREEN_POSITION) throw TooManyScreensException()
        insertAll(listOf(root), emptyList())
        return root.id
    }

    /**
     * Supprime l'écran [boardId] de [profileId] et les grilles de ses dossiers que plus rien ne vise,
     * ensemble ou pas du tout ; jamais son dernier écran, jamais un écran qu'une case ouvre encore (il
     * ne partirait pas), jamais une grille qui n'est pas un écran de [profileId] (id périmé). Rend les
     * grilles supprimées et les photos de leurs cases, à effacer ensuite.
     */
    @Transaction
    open suspend fun deleteScreen(profileId: Long, boardId: Long): DeletedCells {
        val screens = screensOf(profileId)
        if (screens.none { it.id == boardId }) throw ScreenNotFoundException(boardId)
        if (screens.size == 1) throw LastScreenException(boardId)
        if (countLinksTo(boardId) > 0) throw ScreenStillLinkedException(boardId)
        return deleteOrphanSubtree(boardId, protectedBoardIds = allScreenIds().toSet() - boardId)
    }

    /**
     * Puts the screen [boardId] of [profileId] at [targetIndex] of the list (bounded), the others keeping their
     * order. The ranks already taken are dealt out again in the new order: the gaps a deletion leaves stay.
     * True if the order changed.
     */
    @Transaction
    open suspend fun moveScreen(profileId: Long, boardId: Long, targetIndex: Int): Boolean {
        val screens = screensOf(profileId)
        val index = screens.indexOfFirst { it.id == boardId }
        if (index < 0) throw ScreenNotFoundException(boardId)
        val target = targetIndex.coerceIn(screens.indices)
        if (target == index) return false
        val positions = screens.map { checkNotNull(it.screenPosition) }
        val reordered = screens.toMutableList().apply { add(target, removeAt(index)) }
        val changed = reordered.indices.filter { reordered[it].id != screens[it].id }
        // The unique index (profile_id, screen_position) refuses two screens on one rank, even for a moment:
        // every moved screen first goes to its own negative rank.
        changed.forEach { setScreenPosition(reordered[it].id, FIRST_TEMPORARY_SCREEN_POSITION - it) }
        changed.forEach { setScreenPosition(reordered[it].id, positions[it]) }
        return true
    }

    @Query("SELECT photo_file FROM cells WHERE photo_file IS NOT NULL AND board_id IN (SELECT id FROM boards WHERE profile_id = :profileId)")
    abstract suspend fun photoFilesOfProfile(profileId: Long): List<String>

    @Query("DELETE FROM cells WHERE board_id IN (SELECT id FROM boards WHERE profile_id = :profileId)")
    abstract suspend fun deleteCellsOfProfile(profileId: Long): Int

    @Query("DELETE FROM boards WHERE profile_id = :profileId")
    abstract suspend fun deleteBoardsOfProfile(profileId: Long): Int

    /**
     * Un utilisateur et toutes ses grilles, ensemble ou pas du tout ; jamais le dernier qui a des
     * grilles (la base se viderait, et passerait pour perdue au lancement suivant). Ses cases
     * d'abord : un dossier vise sa grille en RESTRICT, et aucun dossier ne vise la grille d'un autre
     * utilisateur. Rend les grilles supprimées et les photos de ses cases, à effacer ensuite.
     */
    @Transaction
    open suspend fun deleteProfile(profileId: Long): DeletedCells {
        if (smallestOtherProfileWithBoards(profileId) == null) throw LastProfileException(profileId)
        val photoFiles = photoFilesOfProfile(profileId)
        deleteCellsOfProfile(profileId)
        val boardCount = deleteBoardsOfProfile(profileId)
        deleteProfileRow(profileId)
        return DeletedCells(boardCount = boardCount, photoFiles = photoFiles)
    }

    @Query("SELECT * FROM boards ORDER BY id")
    abstract suspend fun allBoards(): List<BoardEntity>

    @Query("SELECT * FROM cells ORDER BY board_id, grid_row, grid_column")
    abstract suspend fun allCells(): List<CellEntity>

    @Query("SELECT * FROM profile_apps ORDER BY profile_id, position")
    abstract suspend fun allApps(): List<ProfileAppEntity>

    /** Tous les utilisateurs, leurs grilles, leurs cases et leurs applis, lus ensemble. */
    @Transaction
    open suspend fun snapshot(): DatabaseSnapshot = DatabaseSnapshot(allProfiles(), allBoards(), allCells(), allApps())

    @Query("DELETE FROM cells")
    abstract suspend fun deleteAllCells()

    @Query("DELETE FROM boards")
    abstract suspend fun deleteAllBoards()

    @Query("DELETE FROM profiles")
    abstract suspend fun deleteAllProfiles()

    /**
     * Remplace toute la base, ensemble ou pas du tout : une restauration qui échoue laisse les grilles
     * d'avant. Les cases d'abord (un dossier vise sa grille en RESTRICT), puis les grilles (elles
     * visent leur utilisateur en RESTRICT), puis les utilisateurs, qui emportent leurs applis et leur
     * historique de phrases (CASCADE) ; à l'insertion, l'ordre inverse.
     */
    @Transaction
    open suspend fun replaceAll(profiles: List<ProfileEntity>, boards: List<BoardEntity>, cells: List<CellEntity>, apps: List<ProfileAppEntity>) {
        deleteAllCells()
        deleteAllBoards()
        deleteAllProfiles()
        insertProfiles(profiles)
        insertApps(apps)
        insertAll(boards, cells)
    }

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertApps(apps: List<ProfileAppEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertApp(app: ProfileAppEntity): Long

    @Query("SELECT * FROM profile_apps WHERE profile_id = :profileId ORDER BY position")
    abstract fun observeApps(profileId: Long): Flow<List<ProfileAppEntity>>

    @Query("SELECT * FROM profile_apps WHERE profile_id = :profileId ORDER BY position")
    abstract suspend fun appsOf(profileId: Long): List<ProfileAppEntity>

    /**
     * Ajoute [packageName] en fin de liste de [profileId], pour [minutes]. Déjà là : rien. Refusé pour
     * une appli invalide, un utilisateur disparu, ou au-delà de [MAX_APPS_PER_PROFILE].
     */
    @Transaction
    open suspend fun addApp(profileId: Long, packageName: String, minutes: Int) {
        if (!isValidApp(packageName, minutes)) throw InvalidAppException(packageName)
        if (profile(profileId) == null) throw ProfileNotFoundException(profileId)
        val apps = appsOf(profileId)
        if (apps.any { it.packageName == packageName }) return
        if (apps.size >= MAX_APPS_PER_PROFILE) throw TooManyAppsException()
        val position = (apps.maxOfOrNull { it.position } ?: -1) + 1
        insertApp(ProfileAppEntity(profileId = profileId, packageName = packageName, minutes = minutes, position = position))
    }

    @Query("UPDATE profile_apps SET minutes = :minutes WHERE profile_id = :profileId AND package_name = :packageName")
    abstract suspend fun updateAppMinutes(profileId: Long, packageName: String, minutes: Int): Int

    /** Un temps hors bornes est refusé ; une appli retirée entre-temps : rien. */
    open suspend fun setAppMinutes(profileId: Long, packageName: String, minutes: Int) {
        if (!isValidApp(packageName, minutes)) throw InvalidAppException(packageName)
        updateAppMinutes(profileId, packageName, minutes)
    }

    /** Les autres gardent leur `position` : le menu garde leur ordre, les suivantes remontent d'une ligne. */
    @Query("DELETE FROM profile_apps WHERE profile_id = :profileId AND package_name = :packageName")
    abstract suspend fun removeApp(profileId: Long, packageName: String): Int

    @Transaction
    @Query("SELECT * FROM boards WHERE id = :boardId")
    abstract fun observeBoard(boardId: Long): Flow<BoardWithCells?>

    /** Sans plafond ni borne : une case de l'adulte passe par [insertWord], [insertFolder] ou [insertFolderLink]. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertCell(cell: CellEntity): Long

    /** Un mot de l'adulte, dans sa grille ([requireSlotInside]), jamais au-delà de [MAX_CELLS] cases. */
    @Transaction
    open suspend fun insertWord(cell: CellEntity): Long {
        requireSlotInside(cell)
        if (isOverCellLimit(addedCells = 1)) throw TooManyCellsException()
        return insertCell(cell)
    }

    /**
     * The board of [cell], read again inside the inserting transaction: refused if it is gone
     * ([BoardNotFoundException]) or if the cell would land outside it, hidden ([SlotGoneException]).
     */
    private suspend fun requireSlotInside(cell: CellEntity): BoardEntity {
        val board = board(cell.boardId) ?: throw BoardNotFoundException(cell.boardId)
        if (!isInsideGrid(cell.row, cell.column, board.rowCount, board.columnCount)) throw SlotGoneException(cell.boardId, cell.row, cell.column)
        return board
    }

    /** Sans plafond : une grille de l'adulte passe par [insertFolder], [insertScreen] ou [insertProfileWithCoreVocabulary]. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertBoard(board: BoardEntity): Long

    /** Le contenu seulement, jamais la position (invariant 3). Rend le nombre de cases modifiées. */
    @Query(
        "UPDATE cells SET label = :label, pictogram_id = :pictogramId, word_category = :category, " +
            "photo_file = :photoFile, spoken_text = :spokenText WHERE id = :cellId"
    )
    abstract suspend fun updateCellContent(
        cellId: Long,
        label: String,
        pictogramId: Long?,
        category: String?,
        photoFile: String?,
        spokenText: String?,
    ): Int

    @Query("UPDATE boards SET name = :name WHERE id = :boardId")
    abstract suspend fun renameBoard(boardId: Long, name: String): Int

    @Query("SELECT * FROM boards WHERE id = :boardId")
    abstract suspend fun board(boardId: Long): BoardEntity?

    @Query("SELECT * FROM cells WHERE board_id = :boardId AND grid_row = :row AND grid_column = :column")
    abstract suspend fun cellAt(boardId: Long, row: Int, column: Int): CellEntity?

    /** La seule écriture de position : réservée à [moveCell], le geste explicite de l'adulte. */
    @Query("UPDATE cells SET grid_row = :row, grid_column = :column WHERE id = :cellId")
    abstract suspend fun setCellPosition(cellId: Long, row: Int, column: Int)

    /**
     * L'adulte, en édition, pose la case [cellId] de la grille [boardId] ailleurs dans cette grille
     * (invariant 3 : jamais d'elle-même). Une case déjà à l'arrivée prend la place laissée : les deux
     * s'échangent, ensemble ou pas du tout. Refusé si la case a disparu ([CellNotFoundException]), n'est
     * plus à ([fromRow], [fromColumn]) ou dans cette grille, ou si l'arrivée est hors de la grille
     * ([CellChangedException]) : rien n'est écrit. Vrai si la case a bougé (faux : lâchée à sa place).
     */
    @Transaction
    open suspend fun moveCell(cellId: Long, boardId: Long, fromRow: Int, fromColumn: Int, toRow: Int, toColumn: Int): Boolean {
        val moved = cell(cellId) ?: throw CellNotFoundException(cellId)
        if (moved.boardId != boardId || moved.row != fromRow || moved.column != fromColumn) throw CellChangedException(cellId)
        val board = board(boardId) ?: throw CellChangedException(cellId)
        if (!isInsideGrid(toRow, toColumn, board.rowCount, board.columnCount)) throw CellChangedException(cellId)
        if (toRow == fromRow && toColumn == fromColumn) return false
        val occupant = cellAt(boardId, toRow, toColumn)
        if (occupant == null) {
            setCellPosition(cellId, toRow, toColumn)
            return true
        }
        // Hors de la grille le temps de l'échange : l'index unique refuse deux cases au même endroit.
        setCellPosition(cellId, SWAP_CELL_ROW, SWAP_CELL_COLUMN)
        setCellPosition(occupant.id, fromRow, fromColumn)
        setCellPosition(cellId, toRow, toColumn)
        return true
    }

    @Query("SELECT * FROM cells WHERE id = :cellId")
    abstract suspend fun cell(cellId: Long): CellEntity?

    @Query("DELETE FROM cells WHERE id = :cellId")
    abstract suspend fun deleteCell(cellId: Long): Int

    @Query("SELECT linked_board_id FROM cells WHERE board_id = :boardId AND linked_board_id IS NOT NULL")
    abstract suspend fun linkedBoardIds(boardId: Long): List<Long>

    @Query("SELECT photo_file FROM cells WHERE board_id = :boardId AND photo_file IS NOT NULL")
    abstract suspend fun photoFilesOf(boardId: Long): List<String>

    // The sentence history too: its pictures outlive their cells.
    @Query("SELECT pictogram_id FROM cells WHERE pictogram_id IS NOT NULL UNION SELECT pictogram_id FROM sentence_history_words WHERE pictogram_id IS NOT NULL")
    abstract suspend fun referencedPictogramIds(): List<Long>

    @Query("SELECT photo_file FROM cells WHERE photo_file IS NOT NULL UNION SELECT photo_file FROM sentence_history_words WHERE photo_file IS NOT NULL")
    abstract suspend fun referencedPhotoFiles(): List<String>

    @Query("SELECT DISTINCT photo_file FROM sentence_history_words WHERE photo_file IS NOT NULL")
    abstract suspend fun historyPhotoFiles(): List<String>

    @Transaction
    @Query("SELECT * FROM sentence_history WHERE profile_id = :profileId ORDER BY id DESC")
    abstract fun observeSentenceHistory(profileId: Long): Flow<List<SentenceWithWords>>

    @Transaction
    @Query("SELECT * FROM sentence_history WHERE profile_id = :profileId")
    abstract suspend fun sentenceHistory(profileId: Long): List<SentenceWithWords>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertHistorySentence(sentence: SentenceHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertHistoryWords(words: List<SentenceHistoryWordEntity>)

    @Query("DELETE FROM sentence_history WHERE profile_id = :profileId AND id = :sentenceId")
    abstract suspend fun removeHistorySentence(profileId: Long, sentenceId: Long): Int

    @Query("DELETE FROM sentence_history WHERE profile_id = :profileId AND id NOT IN (SELECT id FROM sentence_history WHERE profile_id = :profileId ORDER BY id DESC LIMIT :kept)")
    abstract suspend fun keepNewestSentences(profileId: Long, kept: Int): Int

    /** [words] at the head of [profileId]'s history: an equal sentence moves up instead of repeating, the oldest past the limit drops. */
    @Transaction
    open suspend fun recordSentence(profileId: Long, words: List<SentenceWord>) {
        sentenceHistory(profileId).filter { it.toWords() == words }.forEach { removeHistorySentence(profileId, it.sentence.id) }
        val sentenceId = insertHistorySentence(SentenceHistoryEntity(profileId = profileId))
        insertHistoryWords(words.mapIndexed { position, word -> SentenceHistoryWordEntity.of(sentenceId, position, word) })
        keepNewestSentences(profileId, MAX_HISTORY_SENTENCES)
    }

    /** Une seule lecture cohérente : une base vidée entre deux requêtes ne passe pas pour une base sans image. */
    @Transaction
    open suspend fun referencedImages(): ReferencedImages =
        ReferencedImages(countBoards(), referencedPictogramIds().toSet(), referencedPhotoFiles().toSet())

    @Query("SELECT COUNT(*) FROM cells WHERE linked_board_id = :boardId")
    abstract suspend fun countLinksTo(boardId: Long): Int

    /** Ses cases partent avec elle (CASCADE) ; échoue si une case la vise encore (RESTRICT). */
    @Query("DELETE FROM boards WHERE id = :boardId")
    abstract suspend fun deleteBoard(boardId: Long): Int

    /**
     * Contenu de la case et, pour un dossier, nom de sa grille et libellé de toutes les cases qui
     * l'ouvrent, ensemble ou pas du tout. Rend la photo d'avant. Refusé si la case ne porte plus [expectedPhoto], la photo lue par l'éditeur.
     */
    @Transaction
    open suspend fun updateCellContentAndFolderName(
        cellId: Long,
        expectedPhoto: String?,
        linkedBoardId: Long?,
        label: String,
        pictogramId: Long?,
        category: String?,
        photoFile: String?,
        spokenText: String?,
    ): String? {
        val current = cell(cellId)
        val previousPhoto = current?.photoFile
        if (current != null && previousPhoto != expectedPhoto) throw CellChangedException(cellId)
        // Supprimée entre-temps : un échec d'écriture comme un autre, que l'éditeur affiche.
        val isUpdated = updateCellContent(cellId, label, pictogramId, category, photoFile, spokenText) == 1
        if (!isUpdated) throw CellNotFoundException(cellId)
        if (linkedBoardId != null) renameFolder(linkedBoardId, label)
        return previousPhoto
    }

    @Query("UPDATE cells SET label = :name WHERE linked_board_id = :boardId")
    abstract suspend fun renameFolderCells(boardId: Long, name: String): Int

    /** Un nom par dossier : sa grille et toutes les cases qui l'ouvrent (à appeler dans une transaction). */
    protected suspend fun renameFolder(boardId: Long, name: String) {
        renameBoard(boardId, name)
        renameFolderCells(boardId, name)
    }

    @Query("SELECT * FROM boards WHERE profile_id = :profileId")
    abstract suspend fun boardsOfProfile(profileId: Long): List<BoardEntity>

    @Query("SELECT * FROM cells WHERE linked_board_id IS NOT NULL AND board_id IN (SELECT id FROM boards WHERE profile_id = :profileId)")
    abstract suspend fun folderCellsOfProfile(profileId: Long): List<CellEntity>

    /** Les dossiers existants qu'une case de [boardId] peut ouvrir, selon [folderChoices] ; vide si la grille a disparu. */
    @Transaction
    open suspend fun folderChoicesFor(boardId: Long, size: BoardSize): List<FolderChoice> {
        val profileId = profileOf(boardId) ?: return emptyList()
        return folderChoices(boardsOfProfile(profileId), folderCellsOfProfile(profileId), boardId, size)
    }

    /**
     * Une case qui ouvre un dossier existant ([CellEntity.linkedBoardId]) : le même, pas une copie.
     * Dans sa grille ([requireSlotInside]), jamais au-delà de [MAX_CELLS] cases ; refusé
     * ([FolderNotLinkableException]) si le dossier a disparu, est un écran (il ne se supprimerait
     * plus), appartient à un autre utilisateur (la sauvegarde le refuserait), est déjà ouvert depuis
     * cette grille (on y retrouve la case d'un dossier par sa grille), ou si la grille qui porte la
     * case s'atteint depuis lui (boucle).
     * Le libellé devient le nom du dossier partout. Rend l'id de la case.
     */
    @Transaction
    open suspend fun insertFolderLink(cell: CellEntity): Long {
        val folderBoardId = requireNotNull(cell.linkedBoardId) { "A folder link opens a board" }
        val profileId = requireSlotInside(cell).profileId
        if (isOverCellLimit(addedCells = 1)) throw TooManyCellsException()
        val folder = board(folderBoardId) ?: throw FolderNotLinkableException(folderBoardId, "missing")
        if (folder.profileId != profileId) throw FolderNotLinkableException(folderBoardId, "other profile")
        if (folder.screenPosition != null) throw FolderNotLinkableException(folderBoardId, "screen")
        val cells = folderCellsOfProfile(profileId)
        if (cells.any { it.boardId == cell.boardId && it.linkedBoardId == folderBoardId }) throw FolderNotLinkableException(folderBoardId, "already here")
        if (wouldLoop(folderBoardId, cell.boardId, cells)) throw FolderNotLinkableException(folderBoardId, "loop")
        val cellId = insertCell(cell)
        renameFolder(folderBoardId, cell.label)
        return cellId
    }

    /** Le prochain id d'une grille de l'adulte : après la plus grande, jamais sous les ids réservés au vocabulaire de base. */
    private suspend fun nextUserBoardId(): Long = maxOf((largestBoardId() ?: 0L) + 1, FIRST_USER_BOARD_ID)

    /** [seed] copiée à partir de [firstBoardId] ferait refuser la base par la sauvegarde (invariant 4). */
    private suspend fun isOverExportLimits(seed: VocabularySeed, firstBoardId: Long): Boolean =
        isOverBoardLimits(addedBoards = seed.boards.size, lastBoardId = firstBoardId + seed.boards.size - 1) ||
            isOverCellLimit(addedCells = seed.cells.size)

    private suspend fun isOverBoardLimits(addedBoards: Int, lastBoardId: Long): Boolean =
        countBoards() + addedBoards > MAX_BOARDS || lastBoardId > MAX_BOARD_ID

    private suspend fun isOverCellLimit(addedCells: Int): Boolean = countCells() + addedCells > MAX_CELLS

    /**
     * Une nouvelle grille et la case-dossier qui l'ouvre, ensemble ou pas du tout. La case tombe dans
     * sa grille ([requireSlotInside]). Jamais au-delà de [MAX_BOARDS] grilles, de [MAX_BOARD_ID] ni
     * de [MAX_CELLS] cases. Rend l'id de la grille, jamais sous [FIRST_USER_BOARD_ID]. La grille appartient à l'utilisateur de la grille qui
     * porte la case, lu ici, jamais à l'utilisateur ouvert : un dossier ne relie jamais deux
     * utilisateurs (la sauvegarde le refuserait), même écrit pendant un changement d'utilisateur.
     */
    @Transaction
    open suspend fun insertFolder(board: BoardEntity, folderCell: CellEntity): Long {
        val profileId = requireSlotInside(folderCell).profileId
        val newId = nextUserBoardId()
        // Comme les écrans et les utilisateurs : l'export doit rester possible (invariant 4).
        if (isOverBoardLimits(addedBoards = 1, lastBoardId = newId)) throw TooManyBoardsException()
        if (isOverCellLimit(addedCells = 1)) throw TooManyCellsException()
        val boardId = insertBoard(board.copy(id = newId, profileId = profileId, coreBoardId = null))
        insertCell(folderCell.copy(linkedBoardId = boardId))
        return boardId
    }

    /**
     * Supprime une case et, si c'est un dossier, les grilles de son sous-arbre que plus rien ne vise.
     * Les écrans, lus ici, et [protectedBoardIds] ne partent jamais. Rend les grilles supprimées et les
     * photos des cases parties avec elles, à effacer ensuite.
     */
    @Transaction
    open suspend fun deleteCellAndOrphanBoards(cellId: Long, protectedBoardIds: Set<Long>): DeletedCells {
        val deletedCell = cell(cellId)
        val photoFiles = listOfNotNull(deletedCell?.photoFile)
        val folderBoardId = deletedCell?.linkedBoardId
        deleteCell(cellId)
        if (folderBoardId == null) return DeletedCells(boardCount = 0, photoFiles = photoFiles)
        val subtree = deleteOrphanSubtree(folderBoardId, protectedBoardIds + allScreenIds())
        return subtree.copy(photoFiles = photoFiles + subtree.photoFiles)
    }

    /**
     * Supprime [rootBoardId] et les grilles qu'elle ouvre, de proche en proche, dès que plus rien ne
     * les vise (à appeler dans une transaction). RESTRICT se vérifie ligne à ligne : une grille n'est
     * supprimée que quand aucune case ne la vise, et la cascade retire ses cases, donc ses liens vers
     * les grilles suivantes. Une grille encore visée ailleurs, ou dans [protectedBoardIds], reste ; un
     * cycle ne boucle pas.
     */
    protected suspend fun deleteOrphanSubtree(rootBoardId: Long, protectedBoardIds: Set<Long>): DeletedCells {
        val candidates = LinkedHashSet<Long>()
        val toVisit = ArrayDeque(listOf(rootBoardId))
        while (toVisit.isNotEmpty()) {
            val boardId = toVisit.removeFirst()
            if (candidates.add(boardId)) toVisit.addAll(linkedBoardIds(boardId))
        }
        candidates.removeAll(protectedBoardIds)
        val photoFiles = ArrayList<String>()
        var deletedCount = 0
        while (true) {
            val orphans = candidates.filter { countLinksTo(it) == 0 }
            if (orphans.isEmpty()) return DeletedCells(boardCount = deletedCount, photoFiles = photoFiles)
            for (orphan in orphans) {
                photoFiles += photoFilesOf(orphan)
                deleteBoard(orphan)
                candidates.remove(orphan)
                deletedCount++
            }
        }
    }
}
