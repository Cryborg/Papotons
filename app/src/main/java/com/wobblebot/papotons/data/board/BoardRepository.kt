package com.wobblebot.papotons.data.board

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.wobblebot.papotons.apps.AppLink
import com.wobblebot.papotons.backup.BackupContent
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.CorruptedDatabaseCopies
import com.wobblebot.papotons.data.PREFERENCES_READ_RETRY_DELAY_MS
import com.wobblebot.papotons.data.PapotonsDatabases
import com.wobblebot.papotons.data.history.HistorySentence
import com.wobblebot.papotons.data.photo.CELL_PHOTOS_DIRECTORY
import com.wobblebot.papotons.data.photo.CELL_PHOTO_NAME
import com.wobblebot.papotons.data.pictogram.DOWNLOADED_PICTOGRAMS_DIRECTORY
import com.wobblebot.papotons.data.pictogram.pictogramIdOf
import com.wobblebot.papotons.data.profile.isValidProfileName
import com.wobblebot.papotons.domain.Board
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.FolderChoice
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.domain.Profile
import com.wobblebot.papotons.domain.Screen
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import com.wobblebot.papotons.domain.storableVoiceName
import com.wobblebot.papotons.grammar.SentenceWord
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "BoardRepository"

/**
 * Marge du ménage des images : un fichier modifié moins de 2 s avant la création du dépôt n'est pas
 * candidat (dates arrondies à la seconde, horloge qui recule un peu).
 */
private const val SWEEP_MODIFICATION_MARGIN_MS = 2_000L

private fun CellContent.toEntity(boardId: Long, row: Int, column: Int, linkedBoardId: Long?) = CellEntity(
    boardId = boardId,
    row = row,
    column = column,
    label = label,
    linkedBoardId = linkedBoardId,
    pictogramId = pictogramId,
    category = category?.name,
    photoFile = photoFile,
    spokenText = spokenText,
)

/**
 * Posé une fois le vocabulaire de base inséré. Pas un réglage : ne jamais l'effacer, sinon une base
 * perdue repasserait pour un premier lancement, sans alerte.
 */
private val CORE_VOCABULARY_SEEDED = booleanPreferencesKey("core_vocabulary_seeded")

/**
 * Des modifications n'ont pas été sauvegardées dans un fichier. Absente : vrai (une installation qui
 * avait des grilles avant que la clé existe n'a peut-être jamais été sauvegardée) ; seule une
 * installation neuve l'écrit à faux.
 */
private val HAS_UNSAVED_CHANGES = booleanPreferencesKey("has_unsaved_changes")

/** Quand (ms) la base a été trouvée vide alors qu'elle avait déjà été remplie. Retirée par l'adulte. */
private val BOARDS_LOST_AT = longPreferencesKey("boards_lost_at")

/**
 * L'utilisateur ouvert au dernier lancement. Pas dans la sauvegarde `.obz` : en changer n'est pas une
 * modification des grilles. Absent ou disparu : le plus petit utilisateur qui a des grilles.
 */
private val CURRENT_PROFILE_ID = longPreferencesKey("current_profile_id")

@Singleton
class BoardRepository @Inject constructor(
    private val databases: PapotonsDatabases,
    private val preferences: DataStore<Preferences>,
    @ApplicationContext private val context: Context,
) {
    /** Celui de l'instance courante : une base perdue en cours d'usage est remplacée par une neuve. */
    private val boardDao: BoardDao get() = databases.boardDao

    /** Monte à chaque base perdue en cours d'usage puis remplacée : l'écran repart du premier écran, comme après [replacements]. */
    val databaseReplacements: StateFlow<Int> = databases.replacements

    /** Un échec vu depuis que [databaseReplacements] valait [replacementsBefore] vient d'une base perdue. */
    fun isDatabaseLostSince(replacementsBefore: Int): Boolean = databases.isLostSince(replacementsBefore)

    /** Rend une fois la base perdue remplacée par une neuve. */
    suspend fun awaitDatabaseReplacement(replacementsBefore: Int) = databases.awaitReplacement(replacementsBefore)

    /** Le compte de [databaseReplacements] au début du dernier [ensureHomeBoard] qui a pu lever l'alerte. */
    private val databaseReplacementsSeen = AtomicInteger(databases.replacements.value)

    /** Une perte constatée dont l'écriture a échoué : connue de ce processus seulement. */
    private val unsavedLostBoards = MutableStateFlow(false)

    /** Nombre d'écritures dans ce processus : un export ne se dit à jour que si aucune n'a eu lieu depuis son instantané. */
    private val writeCount = AtomicLong(0)

    private val replacementCount = MutableStateFlow(0)

    /** Monte à chaque restauration : l'écran repart du premier écran, la grille ouverte n'existe peut-être plus. */
    val replacements: StateFlow<Int> = replacementCount.asStateFlow()

    private val profileSwitchCount = MutableStateFlow(0)

    /** Monte à chaque changement d'utilisateur : l'écran repart du premier écran du nouveau. */
    val profileSwitches: StateFlow<Int> = profileSwitchCount.asStateFlow()

    private val openProfile = MutableStateFlow<Long?>(null)

    /** L'utilisateur ouvert : posé par [switchProfile], confirmé (ou replié) par [ensureHomeBoard] ; `null` avant. */
    val openProfileId: StateFlow<Long?> = openProfile.asStateFlow()

    /** Avant toute édition possible : seules les images plus anciennes sont candidates au ménage. */
    private val createdAtMs = System.currentTimeMillis()

    /** La base a été trouvée vide dans ce processus : perte possible, même si les préférences l'ignorent. */
    @Volatile
    private var wasFoundEmpty = false

    private val hasSweptImages = AtomicBoolean(false)

    /**
     * Les images des mots de la phrase en cours, publiées par l'écran de la grille : jamais effacées,
     * ni par une modification ni par le ménage, tant qu'un mot les montre (la phrase survit à la mort
     * du processus ; ses cases ont pu changer ou disparaître).
     */
    @Volatile
    private var sentencePictures: Set<Picture> = emptySet()

    /** [ensureHomeBoard] a fait sa détection de perte dans ce processus (et réinséré le vocabulaire si besoin). */
    @Volatile
    private var hasOpenedHome = false

    /** Où le ménage lit et efface ses fichiers ; remplacé dans les tests du ViewModel. */
    internal var fileDispatcher: CoroutineDispatcher = Dispatchers.IO

    /**
     * Insère le vocabulaire de base dans une base vide, puis rend l'id de la grille à ouvrir : le
     * premier écran de l'utilisateur ouvert (le dernier, sinon le plus petit qui a des grilles). Une
     * base vide qui avait déjà été remplie (corrompue, effacée) reçoit aussi le vocabulaire de base,
     * pour qu'on puisse parler, et lève l'alerte de [observeLostBoards], comme une base remplacée en
     * cours d'usage depuis le passage précédent, même déjà réécrite. Un utilisateur sans écran
     * ouvre sa plus petite grille : ni plantage en boucle ni chargement sans fin, et rien
     * n'est effacé (invariant 4).
     */
    suspend fun ensureHomeBoard(): Long {
        // L'alerte AVANT la réinsertion : un arrêt entre les deux ne doit pas la faire oublier.
        // `countBoards` d'abord : première requête de ce passage, la base est ouverte (et une base
        // corrompue copiée) au plus tard là, avant qu'on ne cherche les copies.
        // Le compte du DÉBUT de ce passage : un remplacement pendant lui (grilles comptées dans
        // l'ancienne base, vocabulaire réinséré dans la neuve) sera vu par le suivant. Retenu
        // seulement une fois l'alerte levée : une lecture qui échoue avant ne le fait pas oublier.
        val databaseReplacementCount = databases.replacements.value
        val isDatabaseReplaced = databaseReplacementsSeen.get() != databaseReplacementCount
        val isDatabaseEmpty = boardDao.countBoards() == 0
        if (isDatabaseEmpty || isDatabaseReplaced) wasFoundEmpty = true
        raiseLostBoardsIfNeeded(isDatabaseEmpty, isDatabaseReplaced)
        databaseReplacementsSeen.set(databaseReplacementCount)
        val seed = homeVocabulary()
        val isSeeded = boardDao.seedIfEmpty(seed, context.getString(R.string.profile_default_name))
        if (isSeeded) {
            wasFoundEmpty = true
            Log.i(TAG, "Core vocabulary inserted: ${seed.boards.size} boards, ${seed.cells.size} cells")
        }
        // Le marqueur APRÈS : un arrêt entre les deux laisse une base remplie sans marqueur, que le
        // lancement suivant marque sans alerte.
        markSeeded(isFreshSeed = isSeeded && !copies().hasCopies())
        hasOpenedHome = true
        val profileId = openableProfile(readCurrentProfileId())
        openProfile.value = profileId
        return openableStartBoard(profileId)
    }

    /** Le vocabulaire de [size] seul : celui d'un nouvel écran qui le demande ; sa racine sert aussi d'écran vide. */
    private fun vocabularyOf(size: BoardSize) = CoreVocabulary.build(context::getString).subtree(size.homeBoardId)

    /** Le vocabulaire du premier écran d'un utilisateur : l'accueil standard. */
    private fun homeVocabulary() = vocabularyOf(BoardSize.STANDARD)

    /** [savedProfileId] s'il a des grilles, sinon le plus petit utilisateur qui en a, retenu pour la suite. */
    private suspend fun openableProfile(savedProfileId: Long?): Long {
        if (savedProfileId != null && boardDao.hasBoards(savedProfileId)) return savedProfileId
        // Jamais nul : la base n'est pas vide après seedIfEmpty.
        val fallbackProfileId = checkNotNull(boardDao.smallestProfileWithBoards()) { "No board after seeding" }
        if (savedProfileId != null) Log.w(TAG, "Profile $savedProfileId missing or without boards, opening profile $fallbackProfileId")
        try {
            // Seulement si personne n'a changé d'utilisateur depuis la lecture.
            preferences.edit { settings -> if (settings[CURRENT_PROFILE_ID] == savedProfileId) settings[CURRENT_PROFILE_ID] = fallbackProfileId }
        } catch (exception: IOException) {
            Log.e(TAG, "Open profile could not be saved", exception)
        }
        return fallbackProfileId
    }

    /** Le premier écran de [profileId], sinon (base abîmée, aucun écran) sa plus petite grille. */
    private suspend fun openableStartBoard(profileId: Long): Long {
        boardDao.firstScreenOf(profileId)?.let { return it }
        // Jamais nul : openableProfile ne rend qu'un utilisateur qui a des grilles.
        val fallbackBoardId = checkNotNull(boardDao.smallestBoardIdOf(profileId)) { "No board for profile $profileId" }
        Log.e(TAG, "Profile $profileId has no screen, opening board $fallbackBoardId instead")
        return fallbackBoardId
    }

    /** Un écran de l'utilisateur [profileId] : une pile sauvée qui part de lui se garde. */
    suspend fun isScreenOf(boardId: Long, profileId: Long): Boolean = boardDao.isScreenOf(boardId, profileId)

    /** Une lecture ratée ne doit jamais empêcher de parler : le repli de [openableProfile]. */
    private suspend fun readCurrentProfileId(): Long? = try {
        preferences.data.first()[CURRENT_PROFILE_ID]
    } catch (exception: IOException) {
        Log.e(TAG, "Open profile could not be read", exception)
        null
    }

    fun observeProfiles(): Flow<List<Profile>> = databases.observe { it.observeProfiles() }.map { profiles ->
        profiles.map {
            Profile(
                id = it.id,
                name = it.name,
                isExitLocked = it.isExitLocked,
                voiceName = it.voiceName,
                speechRate = SpeechRate.fromPercent(it.speechRatePercent),
                theme = ThemeChoice.fromStored(it.theme),
                clearsSentenceAfterSpeaking = it.clearsSentenceAfterSpeaking,
                returnsHomeAfterFolderWord = it.returnsHomeAfterFolderWord,
                agreesVerbsWithSubject = it.agreesVerbsWithSubject,
            )
        }
    }

    /** Un nouvel utilisateur avec un vocabulaire de base neuf, en taille standard ; il ne devient pas l'utilisateur ouvert. */
    suspend fun createProfile(name: String): Long {
        require(isValidProfileName(name)) { "Invalid profile name" }
        val seed = homeVocabulary()
        val profileId = write { boardDao.insertProfileWithCoreVocabulary(name, seed) }
        Log.i(TAG, "Profile $profileId created with ${seed.boards.size} boards")
        return profileId
    }

    /** A board write: the option goes into the backup. */
    suspend fun setExitLocked(profileId: Long, isLocked: Boolean) {
        val count = write { boardDao.setExitLocked(profileId, isLocked) }
        if (count == 0) throw ProfileNotFoundException(profileId)
    }

    /** Une écriture de grilles : la voix part dans la sauvegarde. `null` : la voix automatique. */
    suspend fun setVoice(profileId: Long, voiceName: String?) {
        require(voiceName == storableVoiceName(voiceName)) { "Voice name not storable" }
        val count = write { boardDao.setVoice(profileId, voiceName) }
        if (count == 0) throw ProfileNotFoundException(profileId)
    }

    /** Les applis que l'enfant de [profileId] ouvre depuis la barre du bas, dans l'ordre de la page. */
    fun observeApps(profileId: Long): Flow<List<AppLink>> =
        databases.observe { it.observeApps(profileId) }.map { apps -> apps.map { AppLink(it.packageName, it.minutes) } }

    /** Une écriture de grilles : la liste part dans la sauvegarde. */
    suspend fun addApp(profileId: Long, app: AppLink) {
        write { boardDao.addApp(profileId, app.packageName, app.minutes) }
    }

    suspend fun setAppMinutes(profileId: Long, app: AppLink) {
        write { boardDao.setAppMinutes(profileId, app.packageName, app.minutes) }
    }

    suspend fun removeApp(profileId: Long, packageName: String) {
        write { boardDao.removeApp(profileId, packageName) }
    }

    /** Une écriture de grilles : la vitesse part dans la sauvegarde. */
    suspend fun setSpeechRate(profileId: Long, rate: SpeechRate) {
        val count = write { boardDao.setSpeechRate(profileId, rate.percent) }
        if (count == 0) throw ProfileNotFoundException(profileId)
    }

    /** A board write: the option goes into the backup. */
    suspend fun setClearsSentenceAfterSpeaking(profileId: Long, isOn: Boolean) {
        val count = write { boardDao.setClearsSentenceAfterSpeaking(profileId, isOn) }
        if (count == 0) throw ProfileNotFoundException(profileId)
    }

    /** A board write: the option goes into the backup. */
    suspend fun setReturnsHomeAfterFolderWord(profileId: Long, isOn: Boolean) {
        val count = write { boardDao.setReturnsHomeAfterFolderWord(profileId, isOn) }
        if (count == 0) throw ProfileNotFoundException(profileId)
    }

    /** A board write: the option goes into the backup. */
    suspend fun setAgreesVerbsWithSubject(profileId: Long, isOn: Boolean) {
        val count = write { boardDao.setAgreesVerbsWithSubject(profileId, isOn) }
        if (count == 0) throw ProfileNotFoundException(profileId)
    }

    /** Une écriture de grilles : le thème part dans la sauvegarde. */
    suspend fun setTheme(profileId: Long, theme: ThemeChoice) {
        val count = write { boardDao.setTheme(profileId, theme.storedValue) }
        if (count == 0) throw ProfileNotFoundException(profileId)
    }

    suspend fun renameProfile(profileId: Long, name: String) {
        require(isValidProfileName(name)) { "Invalid profile name" }
        val count = write { boardDao.renameProfile(profileId, name) }
        if (count == 0) throw ProfileNotFoundException(profileId)
    }

    /**
     * Ouvre [profileId] : écrit hors de [write] (l'utilisateur ouvert n'est pas dans la sauvegarde),
     * puis l'écran repart de son premier écran ([profileSwitches]). Un échec d'écriture remonte,
     * rien ne change.
     */
    suspend fun switchProfile(profileId: Long) {
        preferences.edit { settings -> settings[CURRENT_PROFILE_ID] = profileId }
        // Tout de suite, sans attendre la réouverture : une suppression ou un écran créé ensuite
        // vise le nouvel utilisateur.
        openProfile.value = profileId
        Log.i(TAG, "Switched to profile $profileId")
        profileSwitchCount.update { it + 1 }
    }

    /** Publie les images de la phrase en cours ; [pictures] : une copie, jamais une collection modifiée ensuite. */
    fun keepSentencePictures(pictures: Set<Picture>) {
        sentencePictures = pictures
    }

    /**
     * [photos] without those a sentence of the history shows, nor, if [sparesSentence], a word of the
     * sentence. A photo spared here is in no cell any more: the sweep of a later launch takes it back
     * once nothing shows it. History unreadable: none is deleted, the sweep will sort them out.
     */
    private suspend fun photosToDelete(photos: List<String>, sparesSentence: Boolean = true): List<String> {
        if (photos.isEmpty()) return photos
        val inHistory = try {
            boardDao.historyPhotoFiles().toSet()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: RuntimeException) {
            Log.e(TAG, "History photos could not be read, ${photos.size} photos kept for the sweep", exception)
            return emptyList()
        }
        return photos.filterNot { it in inHistory || (sparesSentence && Picture.Photo(it) in sentencePictures) }
    }

    /** The sentences [profileId] said, newest first. */
    fun observeSentenceHistory(profileId: Long): Flow<List<HistorySentence>> =
        databases.observe { it.observeSentenceHistory(profileId) }.map { sentences -> sentences.map { HistorySentence(it.sentence.id, it.toWords()) } }

    /** [words], just said by [profileId], at the head of their history. Not in the backup: no [write]. */
    suspend fun recordSentence(profileId: Long, words: List<SentenceWord>) {
        writeHistory("added to") { boardDao.recordSentence(profileId, words) }
    }

    suspend fun removeHistorySentence(profileId: Long, sentenceId: Long) {
        writeHistory("removed from") { boardDao.removeHistorySentence(profileId, sentenceId) }
    }

    /** The history is an extra: a failure is logged, never shown, never a crash after the child spoke. */
    private suspend fun writeHistory(change: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: RuntimeException) {
            Log.e(TAG, "Sentence could not be $change the history", exception)
        }
    }

    /**
     * Supprime [profileId] et toutes ses grilles ; jamais le dernier qui a des grilles
     * ([LastProfileException]). L'utilisateur ouvert passe d'abord au plus ancien des autres qui en a,
     * puis est supprimé : si la suppression échoue ensuite, l'autre reste ouvert. Rend les photos de
     * ses cases à effacer, même celles de la phrase s'il était ouvert (la bascule vide la phrase), jamais
     * celles qu'une phrase de l'historique montre.
     */
    suspend fun deleteProfile(profileId: Long): List<String> {
        val wasOpen = profileId == openProfile.value
        if (wasOpen) {
            val other = boardDao.smallestOtherProfileWithBoards(profileId) ?: throw LastProfileException(profileId)
            switchProfile(other)
        }
        val deleted = write { boardDao.deleteProfile(profileId) }
        Log.i(TAG, "Profile $profileId deleted with ${deleted.boardCount} boards")
        return photosToDelete(deleted.photoFiles, sparesSentence = !wasOpen)
    }

    /** Les écrans de l'utilisateur à qui appartient [boardId], dans l'ordre des onglets. */
    fun observeScreensOfOwner(boardId: Long): Flow<List<Screen>> = databases.observe { it.observeScreensOfOwner(boardId) }.map { screens ->
        screens.map { Screen(it.id, it.name, BoardSize.ofHome(it.rowCount, it.columnCount)) }
    }

    /** The name of each board of [boardIds] that exists, by id. */
    fun observeBoardNames(boardIds: List<Long>): Flow<Map<Long, String>> =
        databases.observe { it.observeBoards(boardIds) }.map { boards -> boards.associate { it.id to it.name } }

    /**
     * Un nouvel écran de l'utilisateur ouvert, rangé en dernier ; il ne s'ouvre pas. Vide, sauf
     * [withCoreVocabulary] : le vocabulaire de base de [size]. Rend son id.
     */
    suspend fun createScreen(name: String, size: BoardSize, withCoreVocabulary: Boolean): Long {
        require(isValidProfileName(name)) { "Invalid screen name" }
        val profileId = checkNotNull(openProfile.value) { "No open profile before the home board" }
        val vocabulary = vocabularyOf(size)
        val seed = if (withCoreVocabulary) vocabulary else vocabulary.emptyRoot(size.homeBoardId)
        val boardId = write { boardDao.insertScreen(profileId, name, seed, size.homeBoardId) }
        Log.i(TAG, "Screen $boardId created for profile $profileId with ${seed.boards.size} boards")
        return boardId
    }

    /** The name, and the size if [size] is not `null`, together (see [BoardDao.editScreen]). */
    suspend fun editScreen(boardId: Long, name: String, size: BoardSize?) {
        require(isValidProfileName(name)) { "Invalid screen name" }
        val profileId = checkNotNull(openProfile.value) { "No open profile before the home board" }
        val resizedCount = write { boardDao.editScreen(profileId, boardId, name, size) }
        if (size != null) Log.i(TAG, "Screen $boardId of profile $profileId resized to $size with $resizedCount boards")
    }

    /** The sizes where the screen [boardId] would not fit, with the name of the board that prevents it. */
    suspend fun blockedScreenSizes(boardId: Long): Map<BoardSize, String> {
        val profileId = checkNotNull(openProfile.value) { "No open profile before the home board" }
        return boardDao.blockedScreenSizes(profileId, boardId)
    }

    /**
     * Supprime l'écran [boardId] de l'utilisateur ouvert et ses dossiers, sauf ceux qu'une autre grille
     * ouvre encore ; jamais son dernier écran
     * ([LastScreenException]). Rend les photos de leurs cases à effacer.
     */
    suspend fun deleteScreen(boardId: Long): List<String> {
        val profileId = checkNotNull(openProfile.value) { "No open profile before the home board" }
        val deleted = write { boardDao.deleteScreen(profileId, boardId) }
        Log.i(TAG, "Screen $boardId of profile $profileId deleted with ${deleted.boardCount} boards")
        return photosToDelete(deleted.photoFiles)
    }

    /**
     * At [targetIndex] of the tabs. Already there (a shown list behind the database), nothing moves and
     * [ScreenNotMovedException] says so: the screens page waits for "moved or failed" to give its handles back.
     */
    suspend fun moveScreen(boardId: Long, targetIndex: Int) {
        val profileId = checkNotNull(openProfile.value) { "No open profile before the home board" }
        val isMoved = write { boardDao.moveScreen(profileId, boardId, targetIndex) }
        if (!isMoved) throw ScreenNotMovedException(boardId, targetIndex)
        Log.i(TAG, "Screen $boardId of profile $profileId moved to index $targetIndex")
    }

    /**
     * Vrai tant qu'une perte des grilles constatée par [ensureHomeBoard] (au lancement, ou quand
     * l'accueil devient introuvable) n'a pas été acquittée, même si son écriture a échoué.
     */
    fun observeLostBoards(): Flow<Boolean> = preferences.data
        .map { it[BOARDS_LOST_AT] != null }
        .combine(unsavedLostBoards) { isSaved, isUnsaved -> isSaved || isUnsaved }
        // Une lecture ratée ne termine pas le flux : terminé, il figerait l'alerte dans le `combine`
        // de l'écran (cachée pour de bon, ou jamais montrée pour une perte constatée ensuite).
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            // Once: the failure may last, and the read is tried again every [PREFERENCES_READ_RETRY_DELAY_MS].
            if (attempt == 0L) Log.e(TAG, "Preferences could not be read, retrying", cause)
            delay(PREFERENCES_READ_RETRY_DELAY_MS)
            true
        }
        .distinctUntilChanged()

    /**
     * Un mot à un emplacement libre ; échoue si l'emplacement est pris (index unique), hors de sa grille
     * ([SlotGoneException]), si la grille a disparu ([BoardNotFoundException]) ou si la base est pleine.
     */
    suspend fun addWord(boardId: Long, row: Int, column: Int, content: CellContent) {
        write { boardDao.insertWord(content.toEntity(boardId, row, column, linkedBoardId = null)) }
    }

    /**
     * Un dossier : une grille vide, nommée comme lui, à la taille des dossiers de [size], et la case qui
     * l'ouvre. La grille appartient à l'utilisateur de la grille [boardId] (posé par le DAO). Échoue
     * comme [addWord], ou si la base a atteint son plafond de grilles.
     */
    suspend fun addFolder(boardId: Long, row: Int, column: Int, content: CellContent, size: BoardSize) {
        val board = BoardEntity(name = content.label, rowCount = size.folderRowCount, columnCount = size.folderColumnCount)
        write { boardDao.insertFolder(board, content.toEntity(boardId, row, column, linkedBoardId = null)) }
    }

    /**
     * Une case qui ouvre le dossier existant [folderBoardId] : le même partout, pas une copie. Son
     * libellé devient le nom du dossier, sur toutes les cases qui l'ouvrent. Échoue comme [addWord], ou
     * si le dossier ne peut pas s'ouvrir d'ici ([FolderNotLinkableException]).
     */
    suspend fun addFolderLink(boardId: Long, row: Int, column: Int, content: CellContent, folderBoardId: Long) {
        write { boardDao.insertFolderLink(content.toEntity(boardId, row, column, linkedBoardId = folderBoardId)) }
        Log.i(TAG, "Folder $folderBoardId linked from board $boardId")
    }

    /** Les dossiers existants qu'une case de [boardId] peut ouvrir ; [size] : celle de l'écran affiché. */
    suspend fun folderChoices(boardId: Long, size: BoardSize): List<FolderChoice> = boardDao.folderChoicesFor(boardId, size)

    /** Vrai si au moins deux cases ouvrent [folderBoardId]. */
    suspend fun isSharedFolder(folderBoardId: Long): Boolean = boardDao.countLinksTo(folderBoardId) > 1

    /** [cell], de la grille [boardId], à ([toRow], [toColumn]) ; une case déjà là prend sa place. */
    suspend fun moveCell(boardId: Long, cell: Cell, toRow: Int, toColumn: Int) {
        val isMoved = write { boardDao.moveCell(cell.id, boardId, cell.row, cell.column, toRow, toColumn) }
        if (isMoved) Log.i(TAG, "Cell ${cell.id} of board $boardId moved")
    }

    /**
     * Le contenu seulement ; un dossier renommé renomme sa grille (titre lu par TalkBack) et toutes les
     * cases qui l'ouvrent. Rend la photo d'avant quand la case en a changé, sauf si un mot de la phrase
     * ou une phrase de l'historique la montre.
     */
    suspend fun updateCell(cell: Cell, content: CellContent): String? {
        val previousPhoto = write {
            boardDao.updateCellContentAndFolderName(
                cell.id,
                cell.photoFile,
                cell.linkedBoardId,
                content.label,
                content.pictogramId,
                content.category?.name,
                content.photoFile,
                content.spokenText,
            )
        }
        return previousPhoto?.takeIf { it != content.photoFile }?.let { photosToDelete(listOf(it)).firstOrNull() }
    }

    /**
     * Supprime la case et, pour un dossier, les grilles de son sous-arbre que plus rien ne vise.
     * Les écrans (de tous les utilisateurs), la grille qui porte la case et [openRootBoardId] ne sont
     * jamais supprimés : une base vidée par l'édition passerait pour une perte des grilles. Rend les
     * photos des cases supprimées à effacer.
     */
    suspend fun deleteCell(cell: Cell, boardId: Long, openRootBoardId: Long): List<String> {
        val deleted = write { boardDao.deleteCellAndOrphanBoards(cell.id, setOf(boardId, openRootBoardId)) }
        Log.i(TAG, "Cell ${cell.id} deleted with ${deleted.boardCount} boards")
        return photosToDelete(deleted.photoFiles)
    }

    /**
     * Autour de chaque écriture en base, AVANT elle : le marqueur des copies (son échec empêche l'écriture : une
     * modification ne se fait jamais sans protection), puis le drapeau des changements non
     * sauvegardés (son échec est seulement journalisé : un faux « sauvegardé » ne coûte qu'une
     * pastille, une édition refusée coûterait le travail).
     */
    private suspend fun <T> write(block: suspend () -> T): T {
        val databaseReplacementCount = databases.replacements.value
        copies().markEdited()
        writeCount.incrementAndGet()
        try {
            preferences.edit { it[HAS_UNSAVED_CHANGES] = true }
        } catch (exception: IOException) {
            // Gardé en mémoire : la pastille dit vrai au moins jusqu'à la fin du processus.
            unsavedInProcess.value = true
            Log.e(TAG, "Unsaved changes flag could not be written", exception)
        }
        try {
            return block()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: RuntimeException) {
            throw failureOnLostDatabase(exception, databaseReplacementCount)
        } finally {
            // Aussi après : un export dont l'instantané a été lu pendant cette écriture ne se dit pas à jour.
            writeCount.incrementAndGet()
        }
    }

    /** Le drapeau n'a pas pu s'écrire : connu de ce processus seulement. */
    private val unsavedInProcess = MutableStateFlow(false)

    /** Vrai tant que des modifications n'ont pas été sauvegardées ; vrai aussi si on ne sait pas. */
    fun observeUnsavedChanges(): Flow<Boolean> = preferences.data
        .map { it[HAS_UNSAVED_CHANGES] ?: true }
        // Comme pour l'alerte de perte : une lecture ratée dit « non sauvegardé » et réessaie, sans
        // terminer le flux (la pastille resterait allumée même après une sauvegarde réussie).
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            if (attempt == 0L) Log.e(TAG, "Unsaved changes flag could not be read, retrying", cause)
            emit(true)
            delay(PREFERENCES_READ_RETRY_DELAY_MS)
            true
        }
        .combine(unsavedInProcess) { isUnsaved, isUnsavedInProcess -> isUnsaved || isUnsavedInProcess }
        .distinctUntilChanged()

    /** Tous les utilisateurs, grilles et cases, et le compte d'écritures au moment de les lire (pour [markSaved]). */
    suspend fun snapshot(): Pair<BackupContent, Long> {
        val databaseReplacementCount = databases.replacements.value
        val count = writeCount.get()
        val (profiles, boards, cells, apps) = try {
            boardDao.snapshot()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: RuntimeException) {
            // Une sauvegarde lancée pendant la perte : « La sauvegarde a échoué », pas un plantage.
            throw failureOnLostDatabase(exception, databaseReplacementCount)
        }
        return BackupContent(profiles, boards, cells, apps) to count
    }

    /**
     * Une instance perdue en cours d'usage lève « connection is closed » (une `SQLException`) ou
     * « already-closed object », que les appelants, qui attendent une `SQLiteException` pour un échec
     * de la base, n'attraperaient pas. Hors perte, un bug remonte tel quel.
     */
    private fun failureOnLostDatabase(exception: RuntimeException, replacementsBefore: Int): RuntimeException =
        if (exception is SQLiteException || !databases.isLostSince(replacementsBefore)) {
            exception
        } else {
            SQLiteException("Database access failed on a lost database: ${exception.message}", exception)
        }

    /** Après un export réussi : sauvegardé, sauf si une écriture a eu lieu depuis l'instantané. */
    suspend fun markSaved(writeCountAtSnapshot: Long) {
        try {
            preferences.edit { settings ->
                if (writeCount.get() == writeCountAtSnapshot) {
                    settings[HAS_UNSAVED_CHANGES] = false
                    unsavedInProcess.value = false
                }
            }
        } catch (exception: IOException) {
            Log.e(TAG, "Saved state could not be written", exception)
        }
    }

    /**
     * Remplace tous les utilisateurs et leurs grilles par [content] (déjà validé), en une transaction :
     * un échec laisse la base d'avant. Puis l'alerte de perte est acquittée et l'écran repart de
     * premier écran (d'un autre utilisateur si l'ouvert n'existe plus). [isSaved] : [content] vient
     * d'une sauvegarde, les grilles sont donc sauvegardées ; récupérées d'une copie abîmée, rien ne
     * les porte hors de l'appareil.
     */
    suspend fun replaceAll(content: BackupContent, isSaved: Boolean) {
        write { boardDao.replaceAll(content.profiles, content.boards, content.cells.map { it.copy(id = 0) }, content.apps.map { it.copy(id = 0) }) }
        Log.i(
            TAG,
            "Boards replaced: ${content.profiles.size} profiles, ${content.boards.size} boards, ${content.cells.size} cells, " +
                "${content.apps.size} apps, saved: $isSaved",
        )
        acknowledgeLostBoards()
        if (isSaved) markSaved(writeCount.get())
        replacementCount.update { it + 1 }
    }

    /**
     * Le marqueur s'écrit AVANT chaque écriture en base : une écriture qui échoue ensuite l'aura
     * avancé pour rien (la protection passe à la copie suivante, compromis accepté), mais jamais
     * une modification n'est faite sans protection. Sur le thread
     * appelant : lister un dossier de quelques entrées et écrire quelques octets.
     */
    private fun copies() = CorruptedDatabaseCopies(context.filesDir)

    suspend fun acknowledgeLostBoards() {
        unsavedLostBoards.value = false
        try {
            preferences.edit { it.remove(BOARDS_LOST_AT) }
            Log.i(TAG, "Lost boards notice acknowledged")
        } catch (exception: IOException) {
            Log.e(TAG, "Lost boards notice could not be cleared", exception)
        }
    }

    /**
     * Perte constatée quand la base est vide alors que le vocabulaire avait déjà été inséré, ou
     * quand une base corrompue a été mise de côté sans que les préférences s'en souviennent
     * (préférences abîmées avec la base, ou remises à zéro avant que l'adulte n'ait vu l'alerte).
     * Le marqueur n'est qu'une alarme : une lecture ou une écriture ratée est journalisée, sans
     * alerte (une fausse alerte sur une installation neuve inquiéterait pour rien), et n'empêche
     * jamais d'ouvrir une grille.
     */
    private suspend fun raiseLostBoardsIfNeeded(isDatabaseEmpty: Boolean, isDatabaseReplaced: Boolean) {
        val hasCorruptedCopies = copies().hasCopies()
        // Une base remplacée en cours d'usage est perdue, quoi que disent le marqueur et les copies.
        var isLossFound = isDatabaseReplaced
        try {
            preferences.edit { settings ->
                val wasSeeded = settings[CORE_VOCABULARY_SEEDED] == true
                isLossFound = isDatabaseReplaced || (isDatabaseEmpty && wasSeeded) || (!wasSeeded && hasCorruptedCopies)
                if (isLossFound) {
                    Log.e(TAG, "Boards lost (database empty: $isDatabaseEmpty, replaced: $isDatabaseReplaced, corrupted copies: $hasCorruptedCopies)")
                    settings[BOARDS_LOST_AT] = System.currentTimeMillis()
                }
            }
        } catch (exception: IOException) {
            // Perte vue mais pas écrite (stockage qui flanche) : la base réinsérée la cacherait aux
            // lancements suivants, elle s'affiche au moins jusqu'à la fin du processus.
            // Lecture ratée aussi : une base vide à côté d'une copie prouve la perte sans les préférences.
            if (isLossFound || (isDatabaseEmpty && hasCorruptedCopies)) unsavedLostBoards.value = true
            Log.e(TAG, "Lost boards check could not be saved (loss found: $isLossFound)", exception)
        }
    }

    /** [isFreshSeed] : le vocabulaire vient d'être inséré, sans copie corrompue ; neuve si jamais remplie. */
    private suspend fun markSeeded(isFreshSeed: Boolean) {
        try {
            preferences.edit { settings ->
                // Rien à sauvegarder sur une installation neuve : le vocabulaire de base revient tout seul.
                if (isFreshSeed && settings[CORE_VOCABULARY_SEEDED] != true) settings[HAS_UNSAVED_CHANGES] = false
                settings[CORE_VOCABULARY_SEEDED] = true
            }
        } catch (exception: IOException) {
            Log.e(TAG, "Core vocabulary marker could not be written", exception)
        }
    }

    /**
     * Une fois par processus, après [ensureHomeBoard] : efface les pictos téléchargés et les photos que
     * plus aucune case, aucun mot de la phrase ni aucune phrase de l'historique ne vise. Lire, puis vérifier, puis effacer : une
     * corruption détectée pendant la lecture vide la base et lève l'alerte ou laisse une copie, et
     * c'est après qu'on le voit. Rien n'est effacé tant qu'une perte est possible : base trouvée vide,
     * alerte levée, copie corrompue (ses images doivent survivre pour la récupérer), préférences
     * illisibles.
     */
    suspend fun sweepOrphanImages() {
        if (!hasSweptImages.compareAndSet(false, true)) return
        // Accessoire : un échec imprévu (base fermée, fichiers inaccessibles) n'efface rien de plus
        // et ne fait jamais planter l'appli, qui doit parler.
        try {
            sweepOrphanImagesOnce()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.e(TAG, "Images sweep failed", exception)
        }
    }

    private suspend fun sweepOrphanImagesOnce() {
        val referenced = try {
            boardDao.referencedImages()
        } catch (exception: SQLiteException) {
            Log.e(TAG, "Images sweep skipped: references could not be read", exception)
            return
        }
        val skipReason = when {
            !hasOpenedHome -> "home board not opened yet"
            referenced.boardCount == 0 -> "no board"
            wasFoundEmpty -> "database found empty"
            // Remplacée après l'ouverture de l'accueil, pendant la lecture des références par exemple.
            databases.replacements.value != 0 -> "database replaced in use"
            // Couvert aujourd'hui par la base trouvée vide ou par les copies ; gardé : une perte
            // connue de ce processus seul ne doit jamais dépendre de ces deux-là.
            unsavedLostBoards.value -> "lost boards (unsaved)"
            copies().mayHoldCopies() -> "corrupted databases folder not empty or unreadable"
            isLossRecorded() != false -> "lost boards, or preferences unreadable"
            else -> null
        }
        if (skipReason != null) {
            Log.i(TAG, "Images sweep skipped: $skipReason")
            return
        }
        val cutoffMs = createdAtMs - SWEEP_MODIFICATION_MARGIN_MS
        val kept = sentencePictures
        val (pictograms, photos) = withContext(fileDispatcher) { deleteAllOrphans(referenced, kept, cutoffMs) }
        Log.i(TAG, "Images sweep: $pictograms pictograms and $photos photos deleted")
    }

    /** Rend le nombre de pictos et de photos effacés. */
    private fun deleteAllOrphans(referenced: ReferencedImages, kept: Set<Picture>, cutoffMs: Long): Pair<Int, Int> {
        val pictograms = deleteOrphans(File(context.filesDir, DOWNLOADED_PICTOGRAMS_DIRECTORY), cutoffMs) { name ->
            val id = pictogramIdOf(name)
            id != null && id !in referenced.pictogramIds && Picture.Pictogram(id) !in kept
        }
        val photos = deleteOrphans(File(context.filesDir, CELL_PHOTOS_DIRECTORY), cutoffMs) { name ->
            CELL_PHOTO_NAME.matches(name) && name !in referenced.photoFiles && Picture.Photo(name) !in kept
        }
        return pictograms to photos
    }

    /** Rend le nombre de fichiers effacés ; un nom jamais écrit par l'appli reste. */
    private fun deleteOrphans(directory: File, cutoffMs: Long, isOrphan: (String) -> Boolean): Int {
        val files = directory.listFiles()
        if (files == null) {
            // Absent : rien à faire. Présent mais illisible : un ménage qui ne verrait jamais rien.
            if (directory.exists()) Log.w(TAG, "Images sweep: ${directory.name} could not be listed")
            return 0
        }
        return files.count { file ->
            // 0 : date illisible, donc inconnue.
            val modifiedAtMs = file.lastModified()
            if (!file.isFile || modifiedAtMs == 0L || modifiedAtMs >= cutoffMs || !isOrphan(file.name)) return@count false
            file.delete().also { isDeleted -> if (!isDeleted) Log.w(TAG, "An orphan image in ${directory.name} could not be deleted") }
        }
    }

    /** `null` si les préférences sont illisibles : on ne sait pas. */
    private suspend fun isLossRecorded(): Boolean? = try {
        preferences.data.first()[BOARDS_LOST_AT] != null
    } catch (exception: IOException) {
        Log.e(TAG, "Preferences could not be read for the images sweep", exception)
        null
    }

    /** `null` quand la grille n'existe pas. */
    fun observeBoard(boardId: Long): Flow<Board?> = databases.observe { it.observeBoard(boardId) }.map { it?.toDomain() }
}
