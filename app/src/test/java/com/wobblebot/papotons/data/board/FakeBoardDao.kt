package com.wobblebot.papotons.data.board

import android.database.sqlite.SQLiteConstraintException
import com.wobblebot.papotons.data.history.SentenceHistoryEntity
import com.wobblebot.papotons.data.history.SentenceHistoryWordEntity
import com.wobblebot.papotons.data.history.SentenceWithWords
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.NO_PROFILE
import com.wobblebot.papotons.data.profile.ProfileAppEntity
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.data.profile.legacyCoreBoardId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** SQLite's default bound before 3.32, still the one of API < 31: Room binds one parameter per list element. */
private const val SQLITE_MAX_BOUND_PARAMETERS = 999

/**
 * Hérite des corps des transactions (`seedIfEmpty`, `insertWord`, `insertFolder`, `insertFolderLink`, `deleteCellAndOrphanBoards`, `moveCell`,
 * `insertProfileWithCoreVocabulary`, `deleteProfile`, `addApp`, `setAppMinutes`, `recordSentence`), sans leur annulation en cas d'échec.
 * Imite l'index unique des positions, la CASCADE et le RESTRICT des cases, la clé étrangère des
 * grilles vers leur utilisateur, celles des applis et de l'historique des phrases (CASCADE), uniquement sur les nouvelles écritures ; la vraie Room se teste
 * dans BoardDaoTest.
 *
 * Commodité de départ : une grille de [boards] sans utilisateur est rangée chez l'utilisateur 1 (créé
 * s'il n'y a aucun [profiles]), avec l'id d'origine de la migration 3 → 4 ; si aucune grille n'est un
 * écran, chaque utilisateur reçoit son premier écran comme dans la migration 4 → 5. Les écritures, elles,
 * ne reçoivent aucune commodité. L'index unique des rangs d'écran est imité.
 */
class FakeBoardDao(
    boards: List<BoardEntity> = emptyList(),
    cells: List<CellEntity> = emptyList(),
    profiles: List<ProfileEntity> = if (boards.isEmpty()) emptyList() else listOf(ProfileEntity(FIRST_PROFILE_ID, "Utilisateur", startBoardId = null)),
    apps: List<ProfileAppEntity> = emptyList(),
) : BoardDao() {
    val profiles = MutableStateFlow(profiles)
    val apps = MutableStateFlow(apps)
    val boards = MutableStateFlow(
        boards.map { board ->
            if (board.profileId != NO_PROFILE) {
                board
            } else {
                val isLinked = cells.any { it.linkedBoardId == board.id }
                board.copy(profileId = FIRST_PROFILE_ID, coreBoardId = legacyCoreBoardId(board.id, isLinked))
            }
        }.let { profiled -> if (profiled.any { it.screenPosition != null }) profiled else withFirstScreens(profiles, profiled, cells) }
    )

    /** Comme l'index unique `(profile_id, screen_position)`. */
    private fun checkScreenPositions(allBoards: List<BoardEntity>) {
        val places = allBoards.mapNotNull { board -> board.screenPosition?.let { board.profileId to it } }
        if (places.size != places.toSet().size) throw SQLiteConstraintException("UNIQUE constraint failed: boards.profile_id, boards.screen_position")
    }
    val cells = MutableStateFlow(cells)

    /** Comme la clé étrangère `boards.profile_id` : une grille vise un utilisateur qui existe. */
    private fun checkProfiles(newBoards: List<BoardEntity>) {
        val profileIds = profiles.value.map { it.id }.toSet()
        newBoards.firstOrNull { it.profileId !in profileIds }?.let {
            throw SQLiteConstraintException("FOREIGN KEY constraint failed (board ${it.id}, profile ${it.profileId})")
        }
    }
    var insertCount = 0
        private set

    /** Retient l'insertion tant qu'il n'est pas complété (premier lancement lent). */
    var insertGate: CompletableDeferred<Unit>? = null

    /** Retient les lectures tant qu'il vaut vrai : Room lit sur son propre exécuteur, en différé. */
    val areReadsHeld = MutableStateFlow(false)

    /** Appelé à chaque `countBoards` : la vraie première requête ouvre la base (et copie une base corrompue). */
    var onCountBoards: () -> Unit = {}

    override suspend fun countBoards(): Int {
        onCountBoards()
        return boards.value.size
    }

    override suspend fun largestBoardId(): Long? = boards.value.maxOfOrNull { it.id }

    /** Ajouté au compte des cases : une base pleine sans les créer. */
    var extraCellCount = 0

    override suspend fun countCells(): Int = cells.value.size + extraCellCount

    /** Levée par l'insertion (disque plein, contrainte violée). */
    var insertFailure: RuntimeException? = null

    override suspend fun insertAll(boards: List<BoardEntity>, cells: List<CellEntity>) {
        insertGate?.await()
        insertFailure?.let { throw it }
        checkProfiles(boards)
        checkScreenPositions(this.boards.value + boards)
        insertCount++
        val firstCellId = this.cells.value.size + 1L
        this.boards.value += boards
        this.cells.value += cells.mapIndexed { index, cell -> cell.copy(id = firstCellId + index) }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeBoard(boardId: Long): Flow<BoardWithCells?> = areReadsHeld.flatMapLatest { isHeld ->
        if (isHeld) {
            emptyFlow()
        } else {
            combine(boards, cells) { allBoards, allCells ->
                allBoards.firstOrNull { it.id == boardId }?.let { board ->
                    BoardWithCells(board, allCells.filter { it.boardId == boardId })
                }
            }
        }
    }

    override suspend fun insertCell(cell: CellEntity): Long {
        insertGate?.await()
        if (cells.value.any { it.boardId == cell.boardId && it.row == cell.row && it.column == cell.column }) {
            throw SQLiteConstraintException("UNIQUE constraint failed")
        }
        val id = (cells.value.maxOfOrNull { it.id } ?: 0) + 1
        cells.value += cell.copy(id = id)
        return id
    }

    override suspend fun insertBoard(board: BoardEntity): Long {
        // Un id donné est gardé (un doublon lève, comme ABORT) ; 0 prend max + 1, là où AUTOINCREMENT ne
        // réutiliserait jamais l'id d'une grille supprimée (plus aucun chemin n'insère avec 0).
        val id = if (board.id != 0L) board.id else (boards.value.maxOfOrNull { it.id } ?: 0) + 1
        if (boards.value.any { it.id == id }) throw SQLiteConstraintException("UNIQUE constraint failed: boards.id")
        checkProfiles(listOf(board))
        checkScreenPositions(boards.value + board)
        boards.value += board.copy(id = id)
        return id
    }

    override suspend fun updateCellContent(
        cellId: Long,
        label: String,
        pictogramId: Long?,
        category: String?,
        photoFile: String?,
        spokenText: String?,
    ): Int {
        val before = cells.value
        cells.value = before.map {
            if (it.id == cellId) {
                it.copy(
                    label = label,
                    pictogramId = pictogramId,
                    category = category,
                    photoFile = photoFile,
                    spokenText = spokenText,
                )
            } else {
                it
            }
        }
        return before.count { it.id == cellId }
    }

    override suspend fun renameBoard(boardId: Long, name: String): Int {
        val before = boards.value
        boards.value = before.map { if (it.id == boardId) it.copy(name = name) else it }
        return before.count { it.id == boardId }
    }

    override suspend fun renameFolderCells(boardId: Long, name: String): Int {
        val before = cells.value
        cells.value = before.map { if (it.linkedBoardId == boardId) it.copy(label = name) else it }
        return before.count { it.linkedBoardId == boardId }
    }

    /** Retient la lecture des dossiers proposables tant qu'il n'est pas complété (lecture tardive). */
    var folderChoicesGate: CompletableDeferred<Unit>? = null

    override suspend fun boardsOfProfile(profileId: Long): List<BoardEntity> {
        folderChoicesGate?.await()
        return boards.value.filter { it.profileId == profileId }
    }

    override suspend fun folderCellsOfProfile(profileId: Long): List<CellEntity> {
        val boardIds = boards.value.filter { it.profileId == profileId }.map { it.id }.toSet()
        return cells.value.filter { it.linkedBoardId != null && it.boardId in boardIds }
    }

    override suspend fun cell(cellId: Long): CellEntity? = cells.value.firstOrNull { it.id == cellId }

    override suspend fun board(boardId: Long): BoardEntity? = boards.value.firstOrNull { it.id == boardId }

    override suspend fun cellAt(boardId: Long, row: Int, column: Int): CellEntity? =
        cells.value.firstOrNull { it.boardId == boardId && it.row == row && it.column == column }

    /** Levée par `setCellPosition` (disque plein pendant un déplacement). */
    var cellPositionFailure: RuntimeException? = null

    /** Retient la prochaine écriture de position de case tant qu'il n'est pas complété (déplacement lent), une seule fois. */
    var cellPositionGate: CompletableDeferred<Unit>? = null

    override suspend fun setCellPosition(cellId: Long, row: Int, column: Int) {
        cellPositionGate?.let { gate ->
            cellPositionGate = null
            gate.await()
        }
        cellPositionFailure?.let { throw it }
        val moved = cells.value.single { it.id == cellId }
        if (cells.value.any { it.id != cellId && it.boardId == moved.boardId && it.row == row && it.column == column }) {
            throw SQLiteConstraintException("UNIQUE constraint failed: cells.board_id, cells.grid_row, cells.grid_column")
        }
        cells.value = cells.value.map { if (it.id == cellId) it.copy(row = row, column = column) else it }
    }

    override suspend fun deleteCell(cellId: Long): Int {
        val before = cells.value.size
        cells.value = cells.value.filterNot { it.id == cellId }
        return before - cells.value.size
    }

    override suspend fun linkedBoardIds(boardId: Long): List<Long> =
        cells.value.filter { it.boardId == boardId }.mapNotNull { it.linkedBoardId }

    override suspend fun allBoards(): List<BoardEntity> = boards.value.sortedBy { it.id }

    override suspend fun allCells(): List<CellEntity> = cells.value.sortedWith(compareBy({ it.boardId }, { it.row }, { it.column }))

    override suspend fun deleteAllCells() {
        cells.value = emptyList()
    }

    override suspend fun deleteAllBoards() {
        boards.value = emptyList()
    }

    override suspend fun deleteAllProfiles() {
        profiles.value = emptyList()
        removeRowsOfMissingProfiles()
    }

    /** Comme Room, qui n'émet qu'après la transaction : jamais une base vide entre les deux. */
    override suspend fun replaceAll(profiles: List<ProfileEntity>, boards: List<BoardEntity>, cells: List<CellEntity>, apps: List<ProfileAppEntity>) {
        val wereReadsHeld = areReadsHeld.value
        areReadsHeld.value = true
        try {
            super.replaceAll(profiles, boards, cells, apps)
        } finally {
            areReadsHeld.value = wereReadsHeld
        }
    }

    override suspend fun referencedPictogramIds(): List<Long> = (cells.value.mapNotNull { it.pictogramId } + historyWords.value.mapNotNull { it.pictogramId }).distinct()

    override suspend fun referencedPhotoFiles(): List<String> = (cells.value.mapNotNull { it.photoFile } + historyPhotoFiles()).distinct()

    val historySentences = MutableStateFlow<List<SentenceHistoryEntity>>(emptyList())
    val historyWords = MutableStateFlow<List<SentenceHistoryWordEntity>>(emptyList())

    /** Thrown by every write of the history while set: a lost or full database. */
    var historyWriteFailure: RuntimeException? = null

    /** Thrown by the reading of the history's photos, as by a database lost mid-session. */
    var historyReadFailure: RuntimeException? = null

    override suspend fun historyPhotoFiles(): List<String> {
        historyReadFailure?.let { throw it }
        return historyWords.value.mapNotNull { it.photoFile }.distinct()
    }

    override fun observeSentenceHistory(profileId: Long): Flow<List<SentenceWithWords>> =
        combine(historySentences, historyWords) { sentences, words -> historyOf(sentences, words, profileId) }

    override suspend fun sentenceHistory(profileId: Long): List<SentenceWithWords> = historyOf(historySentences.value, historyWords.value, profileId)

    private fun historyOf(sentences: List<SentenceHistoryEntity>, words: List<SentenceHistoryWordEntity>, profileId: Long) =
        sentences.filter { it.profileId == profileId }.sortedByDescending { it.id }.map { sentence -> SentenceWithWords(sentence, words.filter { it.sentenceId == sentence.id }) }

    /** AUTOINCREMENT: an id removed is never given again. */
    private var lastHistorySentenceId = 0L

    /** Checks the foreign key to the user, as the database does. */

    override suspend fun insertHistorySentence(sentence: SentenceHistoryEntity): Long {
        historyWriteFailure?.let { throw it }
        if (profiles.value.none { it.id == sentence.profileId }) throw SQLiteConstraintException("FOREIGN KEY constraint failed (sentence of profile ${sentence.profileId})")
        val id = ++lastHistorySentenceId
        historySentences.value += sentence.copy(id = id)
        return id
    }

    override suspend fun insertHistoryWords(words: List<SentenceHistoryWordEntity>) {
        historyWords.value += words
    }

    override suspend fun removeHistorySentence(profileId: Long, sentenceId: Long): Int {
        historyWriteFailure?.let { throw it }
        return removeSentences { it.profileId == profileId && it.id == sentenceId }
    }

    override suspend fun keepNewestSentences(profileId: Long, kept: Int): Int {
        val newest = historySentences.value.filter { it.profileId == profileId }.sortedByDescending { it.id }.take(kept).map { it.id }.toSet()
        return removeSentences { it.profileId == profileId && it.id !in newest }
    }

    /** Comme la CASCADE de `sentence_history_words.sentence_id`. */
    private fun removeSentences(predicate: (SentenceHistoryEntity) -> Boolean): Int {
        val removed = historySentences.value.filter(predicate).map { it.id }.toSet()
        historySentences.value = historySentences.value.filterNot { it.id in removed }
        historyWords.value = historyWords.value.filterNot { it.sentenceId in removed }
        return removed.size
    }

    override suspend fun countLinksTo(boardId: Long): Int = cells.value.count { it.linkedBoardId == boardId }

    override suspend fun photoFilesOf(boardId: Long): List<String> = cells.value.filter { it.boardId == boardId }.mapNotNull { it.photoFile }

    override suspend fun deleteBoard(boardId: Long): Int {
        if (countLinksTo(boardId) != 0) throw SQLiteConstraintException("FOREIGN KEY constraint failed (RESTRICT)")
        val before = boards.value.size
        boards.value = boards.value.filterNot { it.id == boardId }
        cells.value = cells.value.filterNot { it.boardId == boardId }
        return before - boards.value.size
    }

    override suspend fun insertProfile(profile: ProfileEntity): Long {
        val id = if (profile.id != 0L) profile.id else (profiles.value.maxOfOrNull { it.id } ?: 0) + 1
        if (profiles.value.any { it.id == id }) throw SQLiteConstraintException("UNIQUE constraint failed: profiles.id")
        profiles.value += profile.copy(id = id)
        return id
    }

    override suspend fun insertProfiles(profiles: List<ProfileEntity>) {
        profiles.forEach { insertProfile(it) }
    }

    override suspend fun allProfiles(): List<ProfileEntity> = profiles.value.sortedBy { it.id }

    override fun observeProfiles(): Flow<List<ProfileEntity>> = profiles.map { all -> all.sortedBy { it.id } }

    /** Retient la prochaine lecture d'un utilisateur (ouverture lente, une fois l'utilisateur choisi), une seule fois. */
    var nextProfileReadGate: CompletableDeferred<Unit>? = null

    override suspend fun profile(profileId: Long): ProfileEntity? {
        nextProfileReadGate?.let { gate ->
            nextProfileReadGate = null
            gate.await()
        }
        return profiles.value.firstOrNull { it.id == profileId }
    }

    override suspend fun countProfiles(): Int = profiles.value.size

    override suspend fun smallestProfileId(): Long? = profiles.value.minOfOrNull { it.id }

    override suspend fun renameProfile(profileId: Long, name: String): Int = updateProfile(profileId) { it.copy(name = name) }

    override suspend fun setExitLocked(profileId: Long, isLocked: Boolean): Int = updateProfile(profileId) { it.copy(isExitLocked = isLocked) }

    override suspend fun setVoice(profileId: Long, voiceName: String?): Int = updateProfile(profileId) { it.copy(voiceName = voiceName) }

    override suspend fun setSpeechRate(profileId: Long, percent: Int): Int = updateProfile(profileId) { it.copy(speechRatePercent = percent) }

    override suspend fun setTheme(profileId: Long, theme: String): Int = updateProfile(profileId) { it.copy(theme = theme) }

    private fun updateProfile(profileId: Long, change: (ProfileEntity) -> ProfileEntity): Int {
        val before = profiles.value
        profiles.value = before.map { if (it.id == profileId) change(it) else it }
        return before.count { it.id == profileId }
    }

    override suspend fun setClearsSentenceAfterSpeaking(profileId: Long, isOn: Boolean): Int = updateProfile(profileId) { it.copy(clearsSentenceAfterSpeaking = isOn) }

    override suspend fun setReturnsHomeAfterFolderWord(profileId: Long, isOn: Boolean): Int = updateProfile(profileId) { it.copy(returnsHomeAfterFolderWord = isOn) }

    override suspend fun setAgreesVerbsWithSubject(profileId: Long, isOn: Boolean): Int = updateProfile(profileId) { it.copy(agreesVerbsWithSubject = isOn) }

    override suspend fun deleteProfileRow(profileId: Long): Int {
        if (boards.value.any { it.profileId == profileId }) throw SQLiteConstraintException("FOREIGN KEY constraint failed (RESTRICT)")
        val before = profiles.value.size
        profiles.value = profiles.value.filterNot { it.id == profileId }
        removeRowsOfMissingProfiles()
        return before - profiles.value.size
    }

    override suspend fun hasBoards(profileId: Long): Boolean = boards.value.any { it.profileId == profileId }

    override suspend fun smallestProfileWithBoards(): Long? = boards.value.minOfOrNull { it.profileId }

    override suspend fun smallestOtherProfileWithBoards(profileId: Long): Long? =
        boards.value.filter { it.profileId != profileId }.minOfOrNull { it.profileId }

    override suspend fun profileOf(boardId: Long): Long? = boards.value.firstOrNull { it.id == boardId }?.profileId

    override suspend fun smallestBoardIdOf(profileId: Long): Long? = boards.value.filter { it.profileId == profileId }.minOfOrNull { it.id }

    override suspend fun isScreenOf(boardId: Long, profileId: Long): Boolean =
        boards.value.any { it.id == boardId && it.profileId == profileId && it.screenPosition != null }

    override suspend fun firstScreenOf(profileId: Long): Long? {
        return screensOfNow(profileId).firstOrNull()?.id
    }

    override suspend fun allScreenIds(): List<Long> = boards.value.filter { it.screenPosition != null }.map { it.id }

    override suspend fun screensOf(profileId: Long): List<BoardEntity> = screensOfNow(profileId)

    private fun screensOfNow(profileId: Long) = boards.value.filter { it.profileId == profileId && it.screenPosition != null }.sortedBy { it.screenPosition }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeScreensOfOwner(boardId: Long): Flow<List<BoardEntity>> = areReadsHeld.flatMapLatest { isHeld ->
        if (isHeld) {
            emptyFlow()
        } else {
            boards.map { all ->
                val profileId = all.firstOrNull { it.id == boardId }?.profileId
                all.filter { it.profileId == profileId && it.screenPosition != null }.sortedBy { it.screenPosition }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeBoards(boardIds: List<Long>): Flow<List<BoardEntity>> = areReadsHeld.flatMapLatest { isHeld ->
        require(boardIds.size <= SQLITE_MAX_BOUND_PARAMETERS) { "too many SQL variables: ${boardIds.size}" }
        if (isHeld) emptyFlow() else boards.map { all -> all.filter { it.id in boardIds } }
    }

    /** Retient la prochaine écriture de rang d'écran tant qu'il n'est pas complété, une seule fois. */
    var screenPositionGate: CompletableDeferred<Unit>? = null

    /** Écritures de rang d'écran : un échange en fait trois. */
    var screenPositionWrites = 0
        private set

    override suspend fun setScreenPosition(boardId: Long, position: Int) {
        screenPositionWrites++
        screenPositionGate?.let { gate ->
            screenPositionGate = null
            gate.await()
        }
        val changed = boards.value.map { if (it.id == boardId) it.copy(screenPosition = position) else it }
        checkScreenPositions(changed)
        boards.value = changed
    }

    override suspend fun renameScreen(profileId: Long, boardId: Long, name: String): Int {
        if (boards.value.none { it.id == boardId && it.profileId == profileId && it.screenPosition != null }) return 0
        return renameBoard(boardId, name)
    }

    override suspend fun setBoardDimensions(boardId: Long, rowCount: Int, columnCount: Int) {
        boards.value = boards.value.map { if (it.id == boardId) it.copy(rowCount = rowCount, columnCount = columnCount) else it }
    }

    override suspend fun cellSlotsOfProfile(profileId: Long): List<CellSlot> {
        val boardIds = boards.value.filter { it.profileId == profileId }.map { it.id }.toSet()
        return cells.value.filter { it.boardId in boardIds }.map { CellSlot(it.boardId, it.row, it.column) }
    }

    override suspend fun photoFilesOfProfile(profileId: Long): List<String> {
        val boardIds = boards.value.filter { it.profileId == profileId }.map { it.id }.toSet()
        return cells.value.filter { it.boardId in boardIds }.mapNotNull { it.photoFile }
    }

    override suspend fun deleteCellsOfProfile(profileId: Long): Int {
        val boardIds = boards.value.filter { it.profileId == profileId }.map { it.id }.toSet()
        val before = cells.value.size
        cells.value = cells.value.filterNot { it.boardId in boardIds }
        return before - cells.value.size
    }

    override suspend fun deleteBoardsOfProfile(profileId: Long): Int {
        val doomed = boards.value.filter { it.profileId == profileId }.map { it.id }.toSet()
        if (cells.value.any { it.linkedBoardId in doomed }) throw SQLiteConstraintException("FOREIGN KEY constraint failed (RESTRICT)")
        boards.value = boards.value.filterNot { it.id in doomed }
        cells.value = cells.value.filterNot { it.boardId in doomed }
        return doomed.size
    }

    override suspend fun deleteProfilesWithoutBoards(): Int {
        val withBoards = boards.value.map { it.profileId }.toSet()
        val before = profiles.value.size
        profiles.value = profiles.value.filter { it.id in withBoards }
        removeRowsOfMissingProfiles()
        return before - profiles.value.size
    }

    /** Comme les CASCADE de `profile_apps.profile_id` et de `sentence_history.profile_id`. */
    private fun removeRowsOfMissingProfiles() {
        val profileIds = profiles.value.map { it.id }.toSet()
        apps.value = apps.value.filter { it.profileId in profileIds }
        removeSentences { it.profileId !in profileIds }
    }

    override suspend fun allApps(): List<ProfileAppEntity> = apps.value.sortedWith(compareBy({ it.profileId }, { it.position }))

    override suspend fun insertApps(apps: List<ProfileAppEntity>) {
        apps.forEach { insertApp(it) }
    }

    /** Imite la clé étrangère vers l'utilisateur et l'index unique `(profile_id, package_name)`. */
    override suspend fun insertApp(app: ProfileAppEntity): Long {
        if (profiles.value.none { it.id == app.profileId }) throw SQLiteConstraintException("FOREIGN KEY constraint failed (app of profile ${app.profileId})")
        if (apps.value.any { it.profileId == app.profileId && it.packageName == app.packageName }) {
            throw SQLiteConstraintException("UNIQUE constraint failed: profile_apps.profile_id, profile_apps.package_name")
        }
        val id = if (app.id != 0L) app.id else (apps.value.maxOfOrNull { it.id } ?: 0) + 1
        apps.value += app.copy(id = id)
        return id
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeApps(profileId: Long): Flow<List<ProfileAppEntity>> = areReadsHeld.flatMapLatest { isHeld ->
        if (isHeld) emptyFlow() else apps.map { all -> appsOf(all, profileId) }
    }

    override suspend fun appsOf(profileId: Long): List<ProfileAppEntity> = appsOf(apps.value, profileId)

    private fun appsOf(all: List<ProfileAppEntity>, profileId: Long) = all.filter { it.profileId == profileId }.sortedBy { it.position }

    override suspend fun updateAppMinutes(profileId: Long, packageName: String, minutes: Int): Int {
        val before = apps.value
        apps.value = before.map { if (it.profileId == profileId && it.packageName == packageName) it.copy(minutes = minutes) else it }
        return before.count { it.profileId == profileId && it.packageName == packageName }
    }

    override suspend fun removeApp(profileId: Long, packageName: String): Int {
        val before = apps.value.size
        apps.value = apps.value.filterNot { it.profileId == profileId && it.packageName == packageName }
        return before - apps.value.size
    }
}
