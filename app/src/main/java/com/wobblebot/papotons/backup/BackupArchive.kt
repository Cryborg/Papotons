package com.wobblebot.papotons.backup

import com.wobblebot.papotons.apps.isValidApp
import com.wobblebot.papotons.apps.MAX_APPS_PER_PROFILE
import com.wobblebot.papotons.data.board.BoardEntity
import com.wobblebot.papotons.data.board.CellEntity
import com.wobblebot.papotons.data.board.MAX_SCREEN_POSITION
import com.wobblebot.papotons.data.board.withFirstScreens
import com.wobblebot.papotons.data.photo.CELL_PHOTO_NAME
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.MAX_PROFILES
import com.wobblebot.papotons.data.profile.NO_PROFILE
import com.wobblebot.papotons.data.profile.ProfileAppEntity
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.data.profile.isValidProfileName
import com.wobblebot.papotons.data.profile.legacyCoreBoardId
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import com.wobblebot.papotons.domain.storableVoiceName
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Version du format de sauvegarde écrite par cette version de l'appli ; une plus récente est refusée. */
const val BACKUP_FORMAT_VERSION = 3

/** Le format d'avant les utilisateurs : toutes ses grilles deviennent celles d'un seul. */
internal const val SINGLE_PROFILE_FORMAT_VERSION = 1

/** Le format d'avant les écrans : l'écran de départ de chaque utilisateur devient son premier écran. */
internal const val BEFORE_SCREENS_FORMAT_VERSION = 2

const val MANIFEST_PATH = "manifest.json"
private const val OPEN_BOARD_FORMAT = "open-board-0.1"
private const val LOCALE = "fr"

// Bornes de ce que la base peut contenir sans faire tomber l'appli : vérifiées à l'export comme à
// la restauration, pour que tout ce que l'export écrit, la restauration l'accepte.
const val MAX_BOARDS = 5_000
const val MAX_CELLS = 200_000
const val MAX_TEXT_LENGTH = 10_000
const val MAX_GRID_SIDE = 100
const val MAX_BOARD_ID = 1_000_000L

/** Images distinctes (pictos et photos) : chacune se lit et s'écrit à la restauration. */
const val MAX_IMAGES = 10_000

// Bornes de l'archive, comptées pendant la lecture (jamais la taille annoncée), et vérifiées à l'export.
const val MAX_ARCHIVE_BYTES = 512L * 1024 * 1024
const val MAX_ENTRIES = 20_000
const val MAX_ENTRY_BYTES = 8L * 1024 * 1024

/** Tout le JSON d'une sauvegarde : ce que la restauration garde en mémoire. */
const val MAX_JSON_BYTES = 64L * 1024 * 1024

/** Toutes les images d'une sauvegarde, décompressées. */
const val MAX_IMAGE_BYTES = 256L * 1024 * 1024

// Clés du manifeste et des grilles (Open Board Format), et extensions propres à Papotons.
private const val KEY_FORMAT = "format"
private const val KEY_ROOT = "root"
private const val KEY_PATHS = "paths"
private const val KEY_BOARDS = "boards"
private const val KEY_IMAGES = "images"
private const val KEY_BACKUP = "ext_papotons_backup"
private const val KEY_ID = "id"
private const val KEY_LOCALE = "locale"
private const val KEY_NAME = "name"
private const val KEY_GRID = "grid"
private const val KEY_ROWS = "rows"
private const val KEY_COLUMNS = "columns"
private const val KEY_ORDER = "order"
private const val KEY_BUTTONS = "buttons"
private const val KEY_LABEL = "label"
private const val KEY_VOCALIZATION = "vocalization"
private const val KEY_IMAGE_ID = "image_id"
private const val KEY_LOAD_BOARD = "load_board"
private const val KEY_PATH = "path"
private const val KEY_CONTENT_TYPE = "content_type"
private const val KEY_LICENSE = "license"
private const val KEY_ROW = "ext_papotons_row"
private const val KEY_COLUMN = "ext_papotons_column"
private const val KEY_CATEGORY = "ext_papotons_word_category"
private const val KEY_PICTOGRAM_ID = "ext_papotons_pictogram_id"
private const val KEY_PHOTO = "ext_papotons_photo"
private const val KEY_ARASAAC_ID = "ext_papotons_arasaac_id"
private const val KEY_PROFILES = "ext_papotons_profiles"
private const val KEY_START_BOARD_ID = "ext_papotons_start_board_id"
private const val KEY_EXIT_LOCKED = "ext_papotons_exit_locked"
private const val KEY_VOICE = "ext_papotons_voice"
private const val KEY_SPEECH_RATE = "ext_papotons_speech_rate"
private const val KEY_THEME = "ext_papotons_theme"
private const val KEY_CLEARS_SENTENCE = "ext_papotons_clears_sentence"
private const val KEY_RETURNS_HOME = "ext_papotons_returns_home"
private const val KEY_AGREES_VERBS = "ext_papotons_agrees_verbs"
private const val KEY_PROFILE_ID = "ext_papotons_profile_id"
private const val KEY_CORE_BOARD_ID = "ext_papotons_core_board_id"
private const val KEY_SCREEN_POSITION = "ext_papotons_screen_position"
private const val KEY_APPS = "ext_papotons_apps"
private const val KEY_APP_PACKAGE = "package"
private const val KEY_APP_MINUTES = "minutes"

/**
 * Crédit des pictos ARASAAC (invariant 5), seule source de l'export : licence de chaque image du manifeste
 * et `LICENCE.txt`. Chaque partie figure aussi dans `about_arasaac_credit` et la fiche Play (`CreditStringsTest`).
 * Sans adresse : aucune URL dans le code (invariant 1, `InvariantsTest`).
 */
internal const val ARASAAC_AUTHOR = "Sergio Palao"
internal const val ARASAAC_ORIGIN = "ARASAAC"
internal const val ARASAAC_LICENSE_TYPE = "CC BY-NC-SA 4.0"
internal const val ARASAAC_OWNER = "Gouvernement d'Aragon (Espagne)"

private val ARASAAC_LICENSE = mapOf(
    "type" to ARASAAC_LICENSE_TYPE,
    "author_name" to ARASAAC_AUTHOR,
    "copyright_notice" to "Pictogrammes $ARASAAC_ORIGIN. Propriété : $ARASAAC_OWNER",
)

/** Tous les utilisateurs, leurs grilles, leurs cases et leurs applis : ce qu'une sauvegarde porte et ce qu'une restauration remet. */
data class BackupContent(
    val profiles: List<ProfileEntity>,
    val boards: List<BoardEntity>,
    val cells: List<CellEntity>,
    val apps: List<ProfileAppEntity>,
)

/** Pourquoi une sauvegarde est refusée, à l'export comme à la restauration. */
enum class RefusalReason { NotPapotons, Unreadable, TooLarge, Invalid }

/** [detail] va au journal (règle et id de grille), jamais à l'écran. */
class BackupRefusedException(val reason: RefusalReason, detail: String) : Exception(detail)

fun boardPath(boardId: Long) = "boards/$boardId.obf"

fun pictogramImagePath(pictogramId: Long) = "images/pictogram-$pictogramId.png"

fun photoImagePath(photoFile: String) = "images/photo-$photoFile"

private fun pictogramImageId(pictogramId: Long) = "pictogram-$pictogramId"

private fun photoImageId(photoFile: String) = "photo-$photoFile"

internal fun refuse(reason: RefusalReason, detail: String): Nothing = throw BackupRefusedException(reason, detail)

/**
 * Ce que la base ne peut pas contenir, et rien d'autre : un libellé long, une case hors de sa grille,
 * une catégorie inconnue, un accueil absent ou une image manquante existent en base et passent. Le
 * même contrôle tourne avant d'écrire un export : une sauvegarde de Papotons ne peut pas être
 * refusée par Papotons.
 */
fun validate(content: BackupContent) {
    val (profiles, boards, cells, apps) = content
    // Sans grille, la base restaurée passerait pour perdue au lancement suivant. Un accueil sans
    // case, lui, existe en base (toutes les cases supprimées) et se sauvegarde.
    if (boards.isEmpty()) refuse(RefusalReason.Invalid, "No board")
    if (profiles.isEmpty()) refuse(RefusalReason.Invalid, "No profile")
    if (profiles.size > MAX_PROFILES) refuse(RefusalReason.TooLarge, "${profiles.size} profiles")
    if (boards.size > MAX_BOARDS || cells.size > MAX_CELLS) refuse(RefusalReason.TooLarge, "${boards.size} boards, ${cells.size} cells")
    val profileIds = HashSet<Long>()
    for (profile in profiles) {
        if (profile.id !in 1..MAX_BOARD_ID || !profileIds.add(profile.id)) refuse(RefusalReason.Invalid, "Profile id ${profile.id} out of range or repeated")
        // Un nom vide ou trop long ne se saisit pas dans l'appli.
        if (!isValidProfileName(profile.name)) refuse(RefusalReason.Invalid, "Profile ${profile.id} name")
    }
    val profileOfBoard = HashMap<Long, Long>()
    for (board in boards) {
        if (board.id !in 1..MAX_BOARD_ID || profileOfBoard.containsKey(board.id)) refuse(RefusalReason.Invalid, "Board id ${board.id} out of range or repeated")
        if (board.profileId !in profileIds) refuse(RefusalReason.Invalid, "Board ${board.id} of missing profile ${board.profileId}")
        if (board.rowCount !in 1..MAX_GRID_SIDE || board.columnCount !in 1..MAX_GRID_SIDE) refuse(RefusalReason.Invalid, "Board ${board.id} size")
        checkLength(board.name, board.id)
        profileOfBoard[board.id] = board.profileId
    }
    // Un utilisateur sans grille ne s'ouvrirait jamais, et l'appli n'en produit pas (créé avec son
    // vocabulaire, supprimé avec ses grilles, en transaction).
    (profileIds - profileOfBoard.values.toSet()).firstOrNull()?.let { refuse(RefusalReason.Invalid, "Profile $it without boards") }
    // Un dossier qui viserait un écran passe : une base migrée depuis des données abîmées peut en avoir
    // un, et doit pouvoir s'exporter. Deux écrans au même rang, eux, la base les refuse (index unique).
    val screenPlaces = HashSet<Pair<Long, Int>>()
    for (board in boards) {
        val position = board.screenPosition ?: continue
        if (position !in 0..MAX_SCREEN_POSITION || !screenPlaces.add(board.profileId to position)) refuse(RefusalReason.Invalid, "Screen ${board.id} position")
    }
    (profileIds - screenPlaces.map { it.first }.toSet()).firstOrNull()?.let { refuse(RefusalReason.Invalid, "Profile $it without screens") }
    val positions = HashSet<Triple<Long, Int, Int>>()
    for (cell in cells) {
        val profileId = profileOfBoard[cell.boardId] ?: refuse(RefusalReason.Invalid, "Cell in missing board ${cell.boardId}")
        if (!positions.add(Triple(cell.boardId, cell.row, cell.column))) refuse(RefusalReason.Invalid, "Two cells at one place in board ${cell.boardId}")
        val linked = cell.linkedBoardId
        if (linked != null) {
            val linkedProfileId = profileOfBoard[linked] ?: refuse(RefusalReason.Invalid, "Folder in board ${cell.boardId} opens missing board $linked")
            // Un tel dossier empêcherait de supprimer l'un des deux utilisateurs (RESTRICT).
            if (linkedProfileId != profileId) refuse(RefusalReason.Invalid, "Folder in board ${cell.boardId} opens board $linked of another profile")
        }
        // Un id nul ou négatif deviendrait un nom de fichier que le ménage ne reconnaîtrait jamais.
        cell.pictogramId?.let { if (it < 1) refuse(RefusalReason.Invalid, "Pictogram id in board ${cell.boardId}") }
        val photo = cell.photoFile
        // Le nom devient un chemin d'écriture : seul le format que l'appli écrit passe.
        if (photo != null && !CELL_PHOTO_NAME.matches(photo)) refuse(RefusalReason.Invalid, "Photo name in board ${cell.boardId}")
        checkLength(cell.label, cell.boardId)
        cell.spokenText?.let { checkLength(it, cell.boardId) }
        cell.category?.let { checkLength(it, cell.boardId) }
    }
    validateApps(apps, profileIds)
    val imageCount = cells.mapNotNull { it.pictogramId }.toSet().size + cells.mapNotNull { it.photoFile }.toSet().size
    if (imageCount > MAX_IMAGES) refuse(RefusalReason.TooLarge, "$imageCount images")
}

/** What the database would refuse (unique index, foreign key) or the apps list refuses (`MAX_APPS_PER_PROFILE`). */
private fun validateApps(apps: List<ProfileAppEntity>, profileIds: Set<Long>) {
    val appPlaces = HashSet<Pair<Long, String>>()
    for (app in apps) {
        if (app.profileId !in profileIds) refuse(RefusalReason.Invalid, "App of missing profile ${app.profileId}")
        if (!isValidApp(app.packageName, app.minutes)) refuse(RefusalReason.Invalid, "Invalid app of profile ${app.profileId}")
        if (!appPlaces.add(app.profileId to app.packageName)) refuse(RefusalReason.Invalid, "Repeated app of profile ${app.profileId}")
    }
    apps.groupingBy { it.profileId }.eachCount().entries.firstOrNull { it.value > MAX_APPS_PER_PROFILE }
        ?.let { refuse(RefusalReason.TooLarge, "${it.value} apps for profile ${it.key}") }
}

private fun checkLength(text: String, boardId: Long) {
    if (text.length > MAX_TEXT_LENGTH) refuse(RefusalReason.TooLarge, "Text of ${text.length} characters in board $boardId")
}

/**
 * Les fichiers JSON de l'archive, par chemin. [pictogramsInArchive] et [photosInArchive] : les images
 * que l'archive embarque ; une case dont l'image manque garde sa référence (`ext_papotons_*`) sans `image_id`.
 */
fun backupEntries(content: BackupContent, pictogramsInArchive: Set<Long>, photosInArchive: Set<String>): Map<String, String> {
    validate(content)
    val cellsByBoard = content.cells.groupBy { it.boardId }
    // Pour les autres lecteurs seulement : le premier écran du premier utilisateur.
    val firstProfileId = content.profiles.minOf { it.id }
    val rootId = content.boards.filter { it.profileId == firstProfileId }
        .mapNotNull { board -> board.screenPosition?.let { position -> board.id to position } }
        .minByOrNull { (_, position) -> position }?.first
        ?: content.boards.minOf { it.id }
    val boardPaths = JSONObject()
    val imagePaths = JSONObject()
    val entries = LinkedHashMap<String, String>()
    for (board in content.boards) {
        val cells = cellsByBoard[board.id].orEmpty()
        val images = LinkedHashMap<String, JSONObject>()
        val buttons = JSONArray()
        for (cell in cells) {
            val button = JSONObject()
                .put(KEY_ID, cell.id.toString())
                .put(KEY_LABEL, cell.label)
                .put(KEY_ROW, cell.row)
                .put(KEY_COLUMN, cell.column)
            cell.spokenText?.let { button.put(KEY_VOCALIZATION, it) }
            cell.category?.let { button.put(KEY_CATEGORY, it) }
            cell.pictogramId?.let { button.put(KEY_PICTOGRAM_ID, it) }
            cell.photoFile?.let { button.put(KEY_PHOTO, it) }
            cell.linkedBoardId?.let { button.put(KEY_LOAD_BOARD, JSONObject().put(KEY_ID, it.toString()).put(KEY_PATH, boardPath(it))) }
            // La photo l'emporte sur le picto, comme à l'affichage.
            val photo = cell.photoFile?.takeIf { it in photosInArchive }
            val pictogram = cell.pictogramId?.takeIf { it in pictogramsInArchive }
            // Tout picto de l'archive est déclaré avec sa licence (invariant 5), même masqué par une photo.
            if (pictogram != null) {
                images.getOrPut(pictogramImageId(pictogram)) {
                    JSONObject().put(KEY_ID, pictogramImageId(pictogram)).put(KEY_PATH, pictogramImagePath(pictogram))
                        .put(KEY_CONTENT_TYPE, "image/png").put(KEY_ARASAAC_ID, pictogram).put(KEY_LICENSE, JSONObject(ARASAAC_LICENSE))
                }
            }
            if (photo != null) {
                images.getOrPut(photoImageId(photo)) {
                    JSONObject().put(KEY_ID, photoImageId(photo)).put(KEY_PATH, photoImagePath(photo))
                        .put(KEY_CONTENT_TYPE, "image/jpeg").put(KEY_PHOTO, photo)
                }
            }
            when {
                photo != null -> button.put(KEY_IMAGE_ID, photoImageId(photo))
                pictogram != null -> button.put(KEY_IMAGE_ID, pictogramImageId(pictogram))
            }
            buttons.put(button)
        }
        for ((imageId, image) in images) imagePaths.put(imageId, image.getString(KEY_PATH))
        boardPaths.put(board.id.toString(), boardPath(board.id))
        val boardJson = JSONObject()
            .put(KEY_FORMAT, OPEN_BOARD_FORMAT)
            .put(KEY_ID, board.id.toString())
            .put(KEY_LOCALE, LOCALE)
            .put(KEY_NAME, board.name)
            .put(KEY_GRID, JSONObject().put(KEY_ROWS, board.rowCount).put(KEY_COLUMNS, board.columnCount).put(KEY_ORDER, order(board, cells)))
            .put(KEY_BUTTONS, buttons)
            .put(KEY_IMAGES, JSONArray(images.values))
            .put(KEY_PROFILE_ID, board.profileId)
        board.coreBoardId?.let { boardJson.put(KEY_CORE_BOARD_ID, it) }
        board.screenPosition?.let { boardJson.put(KEY_SCREEN_POSITION, it) }
        entries[boardPath(board.id)] = boardJson.toString()
    }
    val appsByProfile = content.apps.sortedBy { it.position }.groupBy { it.profileId }
    val manifest = JSONObject()
        .put(KEY_FORMAT, OPEN_BOARD_FORMAT)
        .put(KEY_ROOT, boardPath(rootId))
        .put(KEY_PATHS, JSONObject().put(KEY_BOARDS, boardPaths).put(KEY_IMAGES, imagePaths))
        .put(KEY_BACKUP, BACKUP_FORMAT_VERSION)
        .put(KEY_PROFILES, JSONArray(content.profiles.map { profile ->
            JSONObject().put(KEY_ID, profile.id).put(KEY_NAME, profile.name).put(KEY_EXIT_LOCKED, profile.isExitLocked)
                .apply { profile.voiceName?.let { put(KEY_VOICE, it) } }
                .apply { appsByProfile[profile.id]?.let { put(KEY_APPS, appsJson(it)) } }
                .apply { SpeechRate.fromPercent(profile.speechRatePercent).takeIf { it != SpeechRate.NORMAL }?.let { put(KEY_SPEECH_RATE, it.percent) } }
                .apply { ThemeChoice.fromStored(profile.theme).takeIf { it != ThemeChoice.LIGHT }?.let { put(KEY_THEME, it.storedValue) } }
                .apply { if (profile.clearsSentenceAfterSpeaking) put(KEY_CLEARS_SENTENCE, true) }
                .apply { if (profile.returnsHomeAfterFolderWord) put(KEY_RETURNS_HOME, true) }
                .apply { if (profile.agreesVerbsWithSubject) put(KEY_AGREES_VERBS, true) }
        }))
    val all = linkedMapOf(MANIFEST_PATH to manifest.toString()) + entries
    // Ce que la restauration refuserait ne s'écrit pas : une sauvegarde de Papotons se restaure toujours.
    val sizes = all.mapValues { (_, text) -> text.toByteArray(Charsets.UTF_8).size.toLong() }
    sizes.entries.firstOrNull { it.value > MAX_ENTRY_BYTES }?.let { refuse(RefusalReason.TooLarge, "${it.key}: ${it.value} bytes") }
    if (sizes.values.sum() > MAX_JSON_BYTES) refuse(RefusalReason.TooLarge, "${sizes.values.sum()} bytes of JSON")
    return all
}

/** Dans l'ordre de la page : le rang dans le tableau est la position, relue telle quelle. */
private fun appsJson(apps: List<ProfileAppEntity>) =
    JSONArray(apps.map { JSONObject().put(KEY_APP_PACKAGE, it.packageName).put(KEY_APP_MINUTES, it.minutes) })

/** Pour les autres lecteurs : Papotons relit les positions dans `ext_papotons_row` et `ext_papotons_column`. */
private fun order(board: BoardEntity, cells: List<CellEntity>): JSONArray {
    val byPosition = cells.associateBy { it.row to it.column }
    return JSONArray((0 until board.rowCount).map { row ->
        JSONArray((0 until board.columnCount).map { column -> byPosition[row to column]?.id?.toString() ?: JSONObject.NULL })
    })
}

/**
 * Le manifeste d'une sauvegarde de Papotons : son format, ses grilles, ses utilisateurs (`null` au
 * format 1, d'avant eux) et leurs applis.
 */
data class BackupManifest(val version: Long, val boardPaths: List<String>, val profiles: List<ProfileEntity>?, val apps: List<ProfileAppEntity>)

/** Le manifeste d'une sauvegarde de Papotons, ou un refus. */
fun readManifest(text: String): BackupManifest = parse {
    val manifest = JSONObject(text)
    val version = (manifest.opt(KEY_BACKUP) as? Int)?.toLong() ?: refuse(RefusalReason.NotPapotons, "No whole backup mark")
    if (version !in SINGLE_PROFILE_FORMAT_VERSION..BACKUP_FORMAT_VERSION.toLong()) refuse(RefusalReason.NotPapotons, "Backup format $version")
    val paths = manifest.optJSONObject(KEY_PATHS) ?: refuse(RefusalReason.Unreadable, "No paths")
    val boards = paths.optJSONObject(KEY_BOARDS) ?: refuse(RefusalReason.Unreadable, "No board paths")
    if (boards.length() > MAX_BOARDS) refuse(RefusalReason.TooLarge, "${boards.length()} boards")
    val boardPaths = boards.keys().asSequence().map { boards.opt(it) as? String ?: refuse(RefusalReason.Unreadable, "Board path") }.toList()
    // Un même chemin listé mille fois ferait relire mille fois la même grille.
    if (boardPaths.size != boardPaths.toSet().size) refuse(RefusalReason.Invalid, "Repeated board path")
    if (version == SINGLE_PROFILE_FORMAT_VERSION.toLong()) return@parse BackupManifest(version, boardPaths, profiles = null, apps = emptyList())
    val profiles = manifest.optJSONArray(KEY_PROFILES) ?: refuse(RefusalReason.Invalid, "No profiles")
    if (profiles.length() > MAX_PROFILES) refuse(RefusalReason.TooLarge, "${profiles.length()} profiles")
    val apps = ArrayList<ProfileAppEntity>()
    val profileEntities = (0 until profiles.length()).map { index ->
        val profile = profiles.optJSONObject(index) ?: refuse(RefusalReason.Invalid, "Profile $index")
        val profileId = profile.longOrNull(KEY_ID) ?: refuse(RefusalReason.Invalid, "Profile $index without id")
        apps += readApps(profile, profileId)
        ProfileEntity(
            id = profileId,
            name = profile.stringOrNull(KEY_NAME) ?: refuse(RefusalReason.Invalid, "Profile $index without name"),
            // Ne sert qu'au format 2 (le premier écran en dépend) ; jamais écrit depuis, jamais gardé.
            startBoardId = profile.longOrNull(KEY_START_BOARD_ID),
            // Absent (sauvegarde d'avant l'option) : protégé, comme un nouvel utilisateur.
            isExitLocked = profile.booleanOrNull(KEY_EXIT_LOCKED) ?: true,
            // Jamais refusée sur sa valeur : une voix absente de la tablette retombe sur l'automatique.
            voiceName = storableVoiceName(profile.stringOrNull(KEY_VOICE)),
            // Jamais refusée : un réglage de confort ne rend pas une sauvegarde irrestaurable.
            speechRatePercent = SpeechRate.fromPercent(profile.opt(KEY_SPEECH_RATE) as? Int).percent,
            theme = ThemeChoice.fromStored(profile.opt(KEY_THEME) as? String).storedValue,
            // Absent (off, or a backup from before the option) or unreadable: off, never refused.
            clearsSentenceAfterSpeaking = profile.opt(KEY_CLEARS_SENTENCE) == true,
            returnsHomeAfterFolderWord = profile.opt(KEY_RETURNS_HOME) == true,
            agreesVerbsWithSubject = profile.opt(KEY_AGREES_VERBS) == true,
        )
    }
    BackupManifest(version, boardPaths, profileEntities, apps)
}

/** Absentes (sauvegarde d'avant la liste, ou aucune appli) : aucune. Leur rang devient leur position. */
private fun readApps(profile: JSONObject, profileId: Long): List<ProfileAppEntity> {
    val value = profile.opt(KEY_APPS)
    if (value == null || value == JSONObject.NULL) return emptyList()
    val apps = value as? JSONArray ?: refuse(RefusalReason.Invalid, "Apps of profile $profileId")
    if (apps.length() > MAX_APPS_PER_PROFILE) refuse(RefusalReason.TooLarge, "${apps.length()} apps for profile $profileId")
    return (0 until apps.length()).map { index ->
        val app = apps.optJSONObject(index) ?: refuse(RefusalReason.Invalid, "App $index of profile $profileId")
        ProfileAppEntity(
            profileId = profileId,
            packageName = app.stringOrNull(KEY_APP_PACKAGE) ?: refuse(RefusalReason.Invalid, "App $index of profile $profileId without package"),
            minutes = app.intOrNull(KEY_APP_MINUTES) ?: refuse(RefusalReason.Invalid, "App $index of profile $profileId without minutes"),
            position = index,
        )
    }
}

/**
 * Le contenu d'une sauvegarde à partir de son manifeste et de ses grilles lues. Au format 1, toutes
 * les grilles deviennent celles d'un seul utilisateur, nommé [defaultProfileName], et les copies du
 * vocabulaire de base sont reconnues comme le fait la migration 3 → 4. Aux formats 1 et 2, le premier
 * écran de chaque utilisateur est choisi comme le fait la migration 4 → 5, et l'écran de départ, qui
 * ne sert plus, n'est pas gardé.
 */
fun backupContent(manifest: BackupManifest, boards: List<BoardEntity>, cells: List<CellEntity>, defaultProfileName: String): BackupContent {
    val isSingleProfile = manifest.profiles == null
    val profiles = manifest.profiles ?: listOf(ProfileEntity(FIRST_PROFILE_ID, defaultProfileName, startBoardId = null))
    // L'écran de départ ne sert plus : jamais gardé, quel que soit le format (la colonne reste inerte).
    val forgottenStarts = profiles.map { it.copy(startBoardId = null) }
    if (manifest.version > BEFORE_SCREENS_FORMAT_VERSION) return BackupContent(forgottenStarts, boards, cells, manifest.apps)
    val profiledBoards = if (isSingleProfile) {
        val linkedBoardIds = cells.mapNotNullTo(HashSet()) { it.linkedBoardId }
        boards.map { board -> board.copy(profileId = FIRST_PROFILE_ID, coreBoardId = legacyCoreBoardId(board.id, isLinked = board.id in linkedBoardIds)) }
    } else {
        boards
    }
    return BackupContent(forgottenStarts, withFirstScreens(profiles, profiledBoards, cells), cells, manifest.apps)
}

/** Une grille et ses cases (ids de cases à zéro : la base en donne de neufs). */
fun readBoard(text: String): Pair<BoardEntity, List<CellEntity>> = parse {
    val json = JSONObject(text)
    val boardId = json.longOrNull(KEY_ID) ?: refuse(RefusalReason.Invalid, "Board without id")
    val grid = json.optJSONObject(KEY_GRID) ?: refuse(RefusalReason.Invalid, "Board $boardId without grid")
    val board = BoardEntity(
        id = boardId,
        name = json.stringOrNull(KEY_NAME) ?: refuse(RefusalReason.Invalid, "Board $boardId without name"),
        rowCount = grid.intOrNull(KEY_ROWS) ?: refuse(RefusalReason.Invalid, "Board $boardId without rows"),
        columnCount = grid.intOrNull(KEY_COLUMNS) ?: refuse(RefusalReason.Invalid, "Board $boardId without columns"),
        // Absent au format 1 : posé ensuite par [backupContent] ; au format 2, un absent est refusé par [validate].
        profileId = json.longOrNull(KEY_PROFILE_ID) ?: NO_PROFILE,
        coreBoardId = json.longOrNull(KEY_CORE_BOARD_ID),
        // Absent : un dossier (au format 3) ; aux formats 1 et 2, posé ensuite par [backupContent].
        screenPosition = json.intOrNull(KEY_SCREEN_POSITION),
    )
    val buttons = json.optJSONArray(KEY_BUTTONS) ?: JSONArray()
    if (buttons.length() > MAX_CELLS) refuse(RefusalReason.TooLarge, "Board $boardId: ${buttons.length()} buttons")
    val cells = (0 until buttons.length()).map { index ->
        val button = buttons.optJSONObject(index) ?: refuse(RefusalReason.Invalid, "Board $boardId: button $index")
        CellEntity(
            boardId = boardId,
            row = button.intOrNull(KEY_ROW) ?: refuse(RefusalReason.Invalid, "Board $boardId: button $index without row"),
            column = button.intOrNull(KEY_COLUMN) ?: refuse(RefusalReason.Invalid, "Board $boardId: button $index without column"),
            label = button.stringOrNull(KEY_LABEL) ?: refuse(RefusalReason.Invalid, "Board $boardId: button $index without label"),
            linkedBoardId = button.optJSONObject(KEY_LOAD_BOARD)?.let { link ->
                link.longOrNull(KEY_ID) ?: refuse(RefusalReason.Invalid, "Board $boardId: folder $index without board id")
            },
            pictogramId = button.longOrNull(KEY_PICTOGRAM_ID),
            category = button.stringOrNull(KEY_CATEGORY),
            photoFile = button.stringOrNull(KEY_PHOTO),
            spokenText = button.stringOrNull(KEY_VOCALIZATION),
        )
    }
    board to cells
}

/**
 * JSON invalide, trop imbriqué ou trop gros pour la mémoire : illisible, jamais un plantage. La classe
 * seulement au journal : le message d'`org.json` cite le texte lu (un prénom, un libellé).
 */
private inline fun <T> parse(block: () -> T): T = try {
    block()
} catch (exception: JSONException) {
    refuse(RefusalReason.Unreadable, "Invalid JSON")
} catch (error: StackOverflowError) {
    refuse(RefusalReason.Unreadable, "JSON nested too deeply")
} catch (error: OutOfMemoryError) {
    refuse(RefusalReason.TooLarge, "Out of memory while reading")
}

/** Absent : `null` ; présent mais pas du texte : refusé (jamais un `null` qui effacerait en silence). */
private fun JSONObject.stringOrNull(key: String): String? {
    val value = opt(key)
    if (value == null || value == JSONObject.NULL) return null
    return value as? String ?: refuse(RefusalReason.Invalid, "$key is not text")
}

// `opt` et conversion explicite : le org.json d'Android et celui des tests JVM ne convertissent pas
// pareil (« 12 » en texte, 12.0, grands nombres).
private fun JSONObject.longOrNull(key: String): Long? {
    val value = opt(key)
    if (value == null || value == JSONObject.NULL) return null
    val number = (value as? Int)?.toLong() ?: value as? Long ?: (value as? String)?.toLongOrNull()
    return number ?: refuse(RefusalReason.Invalid, "$key is not a whole number")
}

/** Absent : `null` ; présent mais pas un booléen : refusé. */
private fun JSONObject.booleanOrNull(key: String): Boolean? {
    val value = opt(key)
    if (value == null || value == JSONObject.NULL) return null
    return value as? Boolean ?: refuse(RefusalReason.Invalid, "$key is not a boolean")
}

private fun JSONObject.intOrNull(key: String): Int? = longOrNull(key)?.let { value ->
    if (value !in Int.MIN_VALUE..Int.MAX_VALUE) refuse(RefusalReason.Invalid, "$key out of range")
    value.toInt()
}
