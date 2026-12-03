package com.wobblebot.papotons.backup

import com.wobblebot.papotons.apps.MAX_APPS_PER_PROFILE
import com.wobblebot.papotons.data.board.BoardEntity
import com.wobblebot.papotons.data.board.CellEntity
import com.wobblebot.papotons.data.board.MAX_SCREEN_POSITION
import com.wobblebot.papotons.data.profile.MAX_PROFILES
import com.wobblebot.papotons.data.profile.MAX_PROFILE_NAME_LENGTH
import com.wobblebot.papotons.data.profile.ProfileAppEntity
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.MAX_VOICE_NAME_LENGTH
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private const val PHOTO = "0a1b2c3d-0000-4000-8000-00000000000a.jpg"
private const val MISSING_PHOTO = "0a1b2c3d-0000-4000-8000-00000000000b.jpg"
private const val DEFAULT_NAME = "Utilisateur"
private const val GAME_PACKAGE = "com.example.game"

class BackupArchiveTest {
    private val leo = ProfileEntity(id = 1, name = "Léo", startBoardId = null)
    private val home = BoardEntity(id = 1, name = "Accueil", rowCount = 2, columnCount = 3, profileId = 1, coreBoardId = 1, screenPosition = 0)
    private val food = BoardEntity(id = 7, name = "Manger", rowCount = 1, columnCount = 2, profileId = 1, coreBoardId = 2)

    /** Une grille inatteignable : elle existe en base, elle revient. */
    private val unreachable = BoardEntity(id = 12, name = "Ancienne", rowCount = 1, columnCount = 1, profileId = 1, coreBoardId = null)

    private fun cell(id: Long, boardId: Long, row: Int, column: Int, label: String = "c$id") = CellEntity(
        id = id, boardId = boardId, row = row, column = column, label = label, linkedBoardId = null,
        pictogramId = null, category = null, photoFile = null, spokenText = null,
    )

    private val cells = listOf(
        cell(1, 1, 0, 0, "je").copy(pictogramId = 6632, category = "PEOPLE"),
        cell(2, 1, 0, 2, "Mamie").copy(photoFile = PHOTO, pictogramId = 31, spokenText = "Mamie Jeanne"),
        cell(3, 1, 1, 1, "Manger").copy(linkedBoardId = 7, pictogramId = 4610, category = "FOOD"),
        // Hors de sa grille : gardée en base, elle revient.
        cell(4, 1, 5, 9, "x".repeat(500)).copy(category = "INCONNUE_DEMAIN"),
        // Image absente de l'appareil : la référence revient quand même.
        cell(5, 7, 0, 1, "pomme").copy(pictogramId = 999, photoFile = MISSING_PHOTO),
        cell(6, 12, 0, 0, "vieux"),
    )

    private val content = BackupContent(listOf(leo), listOf(home, food, unreachable), cells, emptyList())

    private fun app(profileId: Long, packageName: String, minutes: Int, position: Int) =
        ProfileAppEntity(profileId = profileId, packageName = packageName, minutes = minutes, position = position)

    private val anna = ProfileEntity(id = 4, name = "Anna", startBoardId = null)
    private val annaHome = BoardEntity(id = 1001, name = "Accueil", rowCount = 1, columnCount = 1, profileId = 4, coreBoardId = 1, screenPosition = 0)

    /** Léo a trois applis dans un ordre qui n'est pas l'alphabétique ; Anna n'en a aucune. */
    private val leoApps = listOf(
        app(1, "org.zebra.paint", 5, 0),
        app(1, GAME_PACKAGE, 20, 1),
        app(1, "net.music.box", 45, 2),
    )
    private val withApps = content.copy(profiles = listOf(leo, anna), boards = content.boards + annaHome, apps = leoApps)

    /** Anna, en tête des utilisateurs, a elle aussi le jeu de Léo, pour un autre temps. */
    private val annaApps = listOf(app(4, "net.music.box", 10, 0), app(4, GAME_PACKAGE, 50, 1))

    private fun entries(value: BackupContent = content) =
        backupEntries(value, pictogramsInArchive = setOf(6632, 31, 4610), photosInArchive = setOf(PHOTO))

    /** La restauration telle que l'appli la fait : le manifeste, puis chaque grille, puis le validateur. */
    private fun restore(archive: Map<String, String>): BackupContent {
        val manifest = readManifest(checkNotNull(archive[MANIFEST_PATH]))
        val boards = manifest.boardPaths.map { readBoard(checkNotNull(archive[it])) }
        return backupContent(manifest, boards.map { it.first }, boards.flatMap { it.second }, DEFAULT_NAME).also(::validate)
    }

    private fun assertRefused(reason: RefusalReason, block: () -> Unit) {
        try {
            block()
            fail("Expected a refusal: $reason")
        } catch (exception: BackupRefusedException) {
            assertEquals(exception.message, reason, exception.reason)
        }
    }

    @Test
    fun `a backup comes back identical, ids and positions included`() {
        val restored = restore(entries())

        assertEquals(content.boards.toSet(), restored.boards.toSet())
        // Les ids de cases sont neufs à la restauration : tout le reste revient.
        assertEquals(content.cells.map { it.copy(id = 0) }.toSet(), restored.cells.toSet())
    }

    @Test
    fun `a folder two screens open is written once and comes back opened by both`() {
        val ime = BoardEntity(id = 20, name = "IME", rowCount = 3, columnCount = 4, profileId = 1, coreBoardId = 13, screenPosition = 1)
        val shared = content.copy(boards = content.boards + ime, cells = cells + cell(40, 20, 0, 0, "Manger").copy(linkedBoardId = 7))
        val archive = entries(shared)

        val restored = restore(archive)

        assertEquals(shared.boards.size, readManifest(checkNotNull(archive[MANIFEST_PATH])).boardPaths.size)
        assertEquals(setOf(1L, 20L), restored.cells.filter { it.linkedBoardId == 7L }.map { it.boardId }.toSet())
        assertEquals(shared.cells.map { it.copy(id = 0) }.toSet(), restored.cells.toSet())
    }

    @Test
    fun `boards written without an image never outgrow the place reserved with it`() {
        fun bytes(archive: Map<String, String>) = archive.values.sumOf { it.toByteArray(Charsets.UTF_8).size }
        val withoutPhoto = backupEntries(content, pictogramsInArchive = setOf(6632, 31, 4610), photosInArchive = emptySet())
        val withoutPictogram = backupEntries(content, pictogramsInArchive = setOf(6632, 4610), photosInArchive = setOf(PHOTO))

        for (written in listOf(withoutPhoto, withoutPictogram)) {
            assertEquals(entries().size, written.size)
            assertTrue(bytes(written) <= bytes(entries()))
        }
    }

    @Test
    fun `the archive names only the images it carries, and the photo wins`() {
        val archive = entries()
        val images = JSONObject(checkNotNull(archive[MANIFEST_PATH])).getJSONObject("paths").getJSONObject("images")
        val paths = images.keys().asSequence().map { images.getString(it) }.toSet()

        // Le picto 31, masqué par la photo de « Mamie », est déclaré aussi : il porte sa licence.
        assertEquals(setOf(pictogramImagePath(6632), pictogramImagePath(31), pictogramImagePath(4610), photoImagePath(PHOTO)), paths)
        val buttons = JSONObject(checkNotNull(archive[boardPath(1)])).getJSONArray("buttons")
        val mamie = (0 until buttons.length()).map { buttons.getJSONObject(it) }.single { it.getString("label") == "Mamie" }
        assertEquals("photo-$PHOTO", mamie.getString("image_id"))
        val pomme = JSONObject(checkNotNull(archive[boardPath(7)])).getJSONArray("buttons").getJSONObject(0)
        assertFalse(pomme.has("image_id"))
    }

    @Test
    fun `other readers find the positions in the grid order`() {
        val grid = JSONObject(checkNotNull(entries()[boardPath(1)])).getJSONObject("grid")
        val order = grid.getJSONArray("order")

        assertEquals(2, order.length())
        assertEquals("1", order.getJSONArray(0).getString(0))
        assertTrue(order.getJSONArray(0).isNull(1))
        assertEquals("2", order.getJSONArray(0).getString(2))
        assertEquals("3", order.getJSONArray(1).getString(1))
    }

    @Test
    fun `a pictogram carries the ARASAAC credit`() {
        val image = JSONObject(checkNotNull(entries()[boardPath(1)])).getJSONArray("images").getJSONObject(0)

        assertEquals(ARASAAC_AUTHOR, image.getJSONObject("license").getString("author_name"))
        assertEquals(ARASAAC_LICENSE_TYPE, image.getJSONObject("license").getString("type"))
    }

    @Test
    fun `an archive from another app is refused`() {
        val manifest = JSONObject(checkNotNull(entries()[MANIFEST_PATH])).apply { remove("ext_papotons_backup") }

        assertRefused(RefusalReason.NotPapotons) { readManifest(manifest.toString()) }
    }

    @Test
    fun `a backup from a newer version is refused`() {
        val manifest = JSONObject(checkNotNull(entries()[MANIFEST_PATH])).put("ext_papotons_backup", BACKUP_FORMAT_VERSION + 1)

        assertRefused(RefusalReason.NotPapotons) { readManifest(manifest.toString()) }
    }

    @Test
    fun `a backup mark that is not a whole number is refused`() {
        for (mark in listOf<Any>(2.5, "2")) {
            val manifest = JSONObject(checkNotNull(entries()[MANIFEST_PATH])).put("ext_papotons_backup", mark)

            assertRefused(RefusalReason.NotPapotons) { readManifest(manifest.toString()) }
        }
    }

    @Test
    fun `broken JSON is unreadable, not a crash`() {
        assertRefused(RefusalReason.Unreadable) { readManifest("{\"ext_papotons_backup\": 1, ") }
        assertRefused(RefusalReason.Unreadable) { readBoard("[") }
    }

    @Test
    fun `a backup without boards is refused, it would look like lost boards`() {
        assertRefused(RefusalReason.Invalid) { validate(BackupContent(listOf(leo), emptyList(), emptyList(), emptyList())) }
        // Toutes les cases supprimées : un accueil vide existe en base, il se sauvegarde.
        validate(BackupContent(listOf(leo), listOf(home), emptyList(), emptyList()))
    }

    @Test
    fun `board ids out of range or repeated are refused`() {
        for (id in listOf(0L, MAX_BOARD_ID + 1)) {
            val bad = content.copy(boards = content.boards.map { if (it.id == 12L) it.copy(id = id) else it }, cells = cells.filter { it.boardId != 12L })
            assertRefused(RefusalReason.Invalid) { validate(bad) }
        }
        assertRefused(RefusalReason.Invalid) { validate(content.copy(boards = content.boards + food.copy(name = "doublon"))) }
        validate(content.copy(boards = content.boards.map { if (it.id == 12L) it.copy(id = MAX_BOARD_ID) else it }, cells = cells.map { if (it.boardId == 12L) it.copy(boardId = MAX_BOARD_ID) else it }))
    }

    @Test
    fun `grid sides out of range are refused`() {
        for ((rows, columns) in listOf(0 to 3, 2 to 0, MAX_GRID_SIDE + 1 to 3, 2 to MAX_GRID_SIDE + 1)) {
            assertRefused(RefusalReason.Invalid) { validate(content.copy(boards = listOf(home.copy(rowCount = rows, columnCount = columns), food, unreachable))) }
        }
        validate(content.copy(boards = listOf(home.copy(rowCount = MAX_GRID_SIDE, columnCount = MAX_GRID_SIDE), food, unreachable)))
    }

    @Test
    fun `two cells at one place are refused`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(cells = cells + cell(9, 7, 0, 1))) }
    }

    @Test
    fun `a folder opening a missing board is refused`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(cells = cells + cell(9, 7, 0, 0).copy(linkedBoardId = 40))) }
    }

    @Test
    fun `apps come back in their order with their time, for their profile only`() {
        val restored = restore(entries(withApps.copy(profiles = listOf(anna, leo), apps = annaApps + leoApps)))

        assertEquals(mapOf(1L to leoApps, 4L to annaApps), restored.apps.groupBy { it.profileId })
        assertEquals(listOf(anna, leo), restored.profiles)
    }

    @Test
    fun `a broken app list is refused at export and at restore`() {
        val broken = listOf(
            leoApps + app(1, "not a package", 15, 3),
            leoApps + app(1, "com.example.zero", 0, 3),
            leoApps + app(1, "com.example.long", 61, 3),
            leoApps + app(1, GAME_PACKAGE, 30, 3),
            leoApps + app(9, "com.example.orphan", 15, 0),
        )
        for (apps in broken) {
            assertRefused(RefusalReason.Invalid) { validate(withApps.copy(apps = apps)) }
            assertRefused(RefusalReason.Invalid) { entries(withApps.copy(apps = apps)) }
        }
    }

    @Test
    fun `a full app page per profile passes, one more app is too large`() {
        fun withAppCount(count: Int) = withApps.copy(apps = (0 until count).map { app(4, "com.example.app$it", 15, it) })

        validate(withAppCount(MAX_APPS_PER_PROFILE))
        validate(withAppCount(MAX_APPS_PER_PROFILE).let { full -> full.copy(apps = full.apps + full.apps.map { it.copy(profileId = 1) }) })
        assertRefused(RefusalReason.TooLarge) { validate(withAppCount(MAX_APPS_PER_PROFILE + 1)) }
        assertRefused(RefusalReason.TooLarge) { entries(withAppCount(MAX_APPS_PER_PROFILE + 1)) }
    }

    /** Une case Appli d'une version de test : ses clés sont ignorées, la case revient en mot. */
    @Test
    fun `an app cell of an older backup comes back as a word`() {
        val archive = entries().toMutableMap()
        val board = JSONObject(checkNotNull(archive[boardPath(1)]))
        val button = board.getJSONArray("buttons").getJSONObject(0)
        button.put("ext_papotons_app_package", GAME_PACKAGE).put("ext_papotons_app_minutes", 20)
        archive[boardPath(1)] = board.toString()

        val restored = restore(archive)

        assertEquals(content.cells.map { it.copy(id = 0) }.toSet(), restored.cells.toSet())
        assertEquals(emptyList<ProfileAppEntity>(), restored.apps)
    }

    @Test
    fun `a cell in a missing board is refused`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(cells = cells + cell(9, 40, 0, 0))) }
    }

    @Test
    fun `a photo name that is not one the app writes is refused`() {
        for (name in listOf("../x.jpg", "Mamie.jpg", "${PHOTO.removeSuffix(".jpg")}.png")) {
            assertRefused(RefusalReason.Invalid) { validate(content.copy(cells = cells + cell(9, 7, 0, 0).copy(photoFile = name))) }
        }
    }

    @Test
    fun `a giant text is too large, a long one passes`() {
        assertRefused(RefusalReason.TooLarge) { validate(content.copy(cells = cells + cell(9, 7, 0, 0, "x".repeat(MAX_TEXT_LENGTH + 1)))) }
        validate(content.copy(cells = cells + cell(9, 7, 0, 0, "x".repeat(MAX_TEXT_LENGTH))))
    }

    @Test
    fun `the export refuses what the restore would refuse`() {
        assertRefused(RefusalReason.Invalid) { entries(content.copy(cells = cells + cell(9, 7, 0, 1))) }
    }

    @Test
    fun `numbers written as text are read, fractions are refused`() {
        val archive = entries()
        val board = JSONObject(checkNotNull(archive[boardPath(7)]))
        val button = board.getJSONArray("buttons").getJSONObject(0)

        button.put("ext_papotons_row", "7")
        assertEquals(7, readBoard(board.toString()).second.single().row)
        button.put("ext_papotons_row", 3_000_000_000L)
        assertRefused(RefusalReason.Invalid) { readBoard(board.toString()) }
        button.put("ext_papotons_row", 0.5)
        assertRefused(RefusalReason.Invalid) { readBoard(board.toString()) }
    }

    @Test
    fun `a button without its position is refused`() {
        val board = JSONObject(checkNotNull(entries()[boardPath(7)]))
        board.getJSONArray("buttons").getJSONObject(0).remove("ext_papotons_column")

        assertRefused(RefusalReason.Invalid) { readBoard(board.toString()) }
    }

    @Test
    fun `the root is the first screen by position, not by id`() {
        assertEquals("boards/1.obf", JSONObject(checkNotNull(entries()[MANIFEST_PATH])).getString("root"))
        val reordered = content.copy(boards = listOf(home.copy(screenPosition = 3), food, unreachable.copy(screenPosition = 1)))
        assertEquals("boards/12.obf", JSONObject(checkNotNull(entries(reordered)[MANIFEST_PATH])).getString("root"))
        assertEquals(reordered.boards.toSet(), restore(entries(reordered)).boards.toSet())
    }

    @Test
    fun `every text is bounded, not only the label`() {
        val giant = "x".repeat(MAX_TEXT_LENGTH + 1)
        assertRefused(RefusalReason.TooLarge) { validate(content.copy(boards = listOf(home.copy(name = giant), food, unreachable))) }
        assertRefused(RefusalReason.TooLarge) { validate(content.copy(cells = cells + cell(9, 7, 0, 0).copy(spokenText = giant))) }
        assertRefused(RefusalReason.TooLarge) { validate(content.copy(cells = cells + cell(9, 7, 0, 0).copy(category = giant))) }
    }

    @Test
    fun `a board listed twice in the manifest is refused before being read twice`() {
        val manifest = JSONObject(checkNotNull(entries()[MANIFEST_PATH]))
        manifest.getJSONObject("paths").getJSONObject("boards").put("copie", boardPath(7))

        assertRefused(RefusalReason.Invalid) { readManifest(manifest.toString()) }
    }

    @Test
    fun `deeply nested JSON is unreadable, not a crash`() {
        assertRefused(RefusalReason.Unreadable) { readBoard("{\"a\":".repeat(100_000)) }
    }

    @Test
    fun `a text field that is not text is refused, never read as missing`() {
        val board = JSONObject(checkNotNull(entries()[boardPath(7)]))
        board.getJSONArray("buttons").getJSONObject(0).put("ext_papotons_photo", 12)

        assertRefused(RefusalReason.Invalid) { readBoard(board.toString()) }
    }

    @Test
    fun `too many images are refused`() {
        val many = (1..MAX_IMAGES + 1).map { index -> cell(1000L + index, 7, index, 5).copy(pictogramId = index.toLong()) }

        assertRefused(RefusalReason.TooLarge) { validate(content.copy(cells = many)) }
    }

    @Test
    fun `the export refuses a board too large for the restore to read`() {
        val text = "x".repeat(MAX_TEXT_LENGTH)
        val big = BoardEntity(id = 50, name = "grosse", rowCount = MAX_GRID_SIDE, columnCount = MAX_GRID_SIDE)
        val bigCells = (0 until 1_000).map { index -> cell(5000L + index, 50, index / MAX_GRID_SIDE, index % MAX_GRID_SIDE, text) }

        assertRefused(RefusalReason.TooLarge) { entries(content.copy(boards = content.boards + big.copy(profileId = 1), cells = cells + bigCells)) }
    }

    @Test
    fun `a pictogram id below one is refused`() {
        for (id in listOf(0L, -5L)) {
            assertRefused(RefusalReason.Invalid) { validate(content.copy(cells = cells + cell(9, 7, 0, 0).copy(pictogramId = id))) }
        }
    }

    @Test
    fun `too many boards or cells are refused`() {
        val boards = (1L..MAX_BOARDS + 1).map { BoardEntity(id = it, name = "b$it", rowCount = 1, columnCount = 1, profileId = 1) }
        assertRefused(RefusalReason.TooLarge) { validate(BackupContent(listOf(leo), boards, boards.map { cell(it.id, it.id, 0, 0) }, emptyList())) }
        val manifest = JSONObject(checkNotNull(entries()[MANIFEST_PATH]))
        val paths = manifest.getJSONObject("paths").getJSONObject("boards")
        for (id in 100L..100L + MAX_BOARDS) paths.put(id.toString(), boardPath(id))
        assertRefused(RefusalReason.TooLarge) { readManifest(manifest.toString()) }
    }

    @Test
    fun `a pictogram hidden by a photo is still declared with its credit`() {
        val board = JSONObject(checkNotNull(entries()[boardPath(1)]))
        val images = board.getJSONArray("images")
        val pictogram31 = (0 until images.length()).map { images.getJSONObject(it) }.single { it.optLong("ext_papotons_arasaac_id") == 31L }

        assertEquals(ARASAAC_AUTHOR, pictogram31.getJSONObject("license").getString("author_name"))
    }

    @Test
    fun `every profile comes back with its boards, origins, screens and exit lock`() {
        // Léo protégé, Anna non : un aller-retour qui perdrait l'option la remettrait à protégé.
        val anna = ProfileEntity(id = 4, name = "Anna", startBoardId = null, isExitLocked = false)
        // Deux écrans chez Anna, le second avant le premier par l'id : les rangs reviennent tels quels.
        val annaHome = BoardEntity(id = 1000, name = "Accueil", rowCount = 2, columnCount = 3, profileId = 4, coreBoardId = 1, screenPosition = 5)
        val annaHouse = BoardEntity(id = 1001, name = "Maison", rowCount = 3, columnCount = 4, profileId = 4, coreBoardId = 13, screenPosition = 2)
        val twoProfiles = content.copy(profiles = listOf(leo, anna), boards = content.boards + annaHome + annaHouse, cells = cells + cell(20, 1000, 0, 0, "moi"))

        val restored = restore(entries(twoProfiles))

        assertEquals(twoProfiles.profiles, restored.profiles)
        assertEquals(twoProfiles.boards.toSet(), restored.boards.toSet())
        assertEquals(listOf(1L, 1L, 1L, 4L, 4L), restored.boards.sortedBy { it.id }.map { it.profileId })
    }

    private fun withFirstProfileChanged(change: (JSONObject) -> Unit): Map<String, String> {
        val archive = entries().toMutableMap()
        val manifest = JSONObject(checkNotNull(archive[MANIFEST_PATH]))
        change(manifest.getJSONArray("ext_papotons_profiles").getJSONObject(0))
        archive[MANIFEST_PATH] = manifest.toString()
        return archive
    }

    /** Sauvegarde d'avant l'option : protégé, comme un nouvel utilisateur. */
    @Test
    fun `a profile without exit lock comes back locked`() {
        val absent = withFirstProfileChanged { it.remove("ext_papotons_exit_locked") }
        val written = withFirstProfileChanged { it.put("ext_papotons_exit_locked", JSONObject.NULL) }

        assertTrue(restore(absent).profiles.single().isExitLocked)
        assertTrue(restore(written).profiles.single().isExitLocked)
    }

    @Test
    fun `each profile comes back with its own voice, and a backup from before voices with the automatic one`() {
        // Une voix chez Léo seulement : un aller-retour qui les mélangerait ou les perdrait se verrait.
        val anna = ProfileEntity(id = 4, name = "Anna", startBoardId = null)
        val annaHome = BoardEntity(id = 1000, name = "Accueil", rowCount = 2, columnCount = 3, profileId = 4, coreBoardId = 1, screenPosition = 0)
        val twoProfiles = content.copy(profiles = listOf(leo.copy(voiceName = "fr-fr-x-frb-local"), anna), boards = content.boards + annaHome)
        val beforeVoices = withFirstProfileChanged { it.remove("ext_papotons_voice") }

        assertEquals(listOf("fr-fr-x-frb-local", null), restore(entries(twoProfiles)).profiles.map { it.voiceName })
        assertEquals(null, restore(beforeVoices).profiles.single().voiceName)
    }

    @Test
    fun `each profile comes back with its own speed, and the normal speed is not written`() {
        // Lente chez Léo seulement : un aller-retour qui les mélangerait ou les perdrait se verrait.
        val anna = ProfileEntity(id = 4, name = "Anna", startBoardId = null)
        val annaHome = BoardEntity(id = 1000, name = "Accueil", rowCount = 2, columnCount = 3, profileId = 4, coreBoardId = 1, screenPosition = 0)
        val twoProfiles = content.copy(profiles = listOf(leo.copy(speechRatePercent = SpeechRate.SLOW.percent), anna), boards = content.boards + annaHome)
        val archive = entries(twoProfiles)
        val written = JSONObject(checkNotNull(archive[MANIFEST_PATH])).getJSONArray("ext_papotons_profiles")

        assertEquals(listOf(75, 100), restore(archive).profiles.map { it.speechRatePercent })
        assertEquals(75, written.getJSONObject(0).getInt("ext_papotons_speech_rate"))
        assertFalse(written.getJSONObject(1).has("ext_papotons_speech_rate"))
    }

    @Test
    fun `each profile comes back with its own theme, and the light theme is not written`() {
        val anna = ProfileEntity(id = 4, name = "Anna", startBoardId = null, theme = ThemeChoice.SYSTEM.storedValue)
        val zoe = ProfileEntity(id = 5, name = "Zoé", startBoardId = null)
        val boards = content.boards + listOf(4L, 5L).map { BoardEntity(id = it * 1000, name = "Accueil", rowCount = 2, columnCount = 3, profileId = it, coreBoardId = 1, screenPosition = 0) }
        val archive = entries(content.copy(profiles = listOf(leo.copy(theme = ThemeChoice.DARK.storedValue), anna, zoe), boards = boards))
        val written = JSONObject(checkNotNull(archive[MANIFEST_PATH])).getJSONArray("ext_papotons_profiles")

        assertEquals(listOf("dark", "system", "light"), restore(archive).profiles.map { it.theme })
        assertEquals("dark", written.getJSONObject(0).getString("ext_papotons_theme"))
        assertFalse(written.getJSONObject(2).has("ext_papotons_theme"))
    }

    /** Two users with opposite options: an option read from the wrong key or the wrong user shows. */
    @Test
    fun `each profile's sentence options come back, and an option off is not written`() {
        val zoe = ProfileEntity(id = 5, name = "Zoé", startBoardId = null, returnsHomeAfterFolderWord = true, agreesVerbsWithSubject = true)
        val boards = content.boards + BoardEntity(id = 5000, name = "Accueil", rowCount = 2, columnCount = 3, profileId = 5, coreBoardId = 1, screenPosition = 0)
        val archive = entries(content.copy(profiles = listOf(leo.copy(clearsSentenceAfterSpeaking = true, agreesVerbsWithSubject = true), zoe), boards = boards))
        val written = JSONObject(checkNotNull(archive[MANIFEST_PATH])).getJSONArray("ext_papotons_profiles")

        val restored = restore(archive).profiles
        assertEquals(listOf(true, false), restored.map { it.clearsSentenceAfterSpeaking })
        assertEquals(listOf(false, true), restored.map { it.returnsHomeAfterFolderWord })
        assertEquals(listOf(true, true), restored.map { it.agreesVerbsWithSubject })
        assertFalse(written.getJSONObject(0).has("ext_papotons_returns_home"))
        assertFalse(written.getJSONObject(1).has("ext_papotons_clears_sentence"))
    }

    /** A backup from before the options, or a value that is not a boolean: off, never refused (invariant 4). */
    @Test
    fun `a missing or unknown sentence option comes back off`() {
        for (key in listOf("ext_papotons_clears_sentence", "ext_papotons_returns_home", "ext_papotons_agrees_verbs")) {
            for (value in listOf<Any>("true", 1, JSONObject.NULL)) {
                val profile = restore(withFirstProfileChanged { it.put(key, value) }).profiles.single()

                assertFalse("$key $value", profile.clearsSentenceAfterSpeaking || profile.returnsHomeAfterFolderWord || profile.agreesVerbsWithSubject)
            }
        }
        val profile = restore(withFirstProfileChanged {
                it.remove("ext_papotons_clears_sentence")
                it.remove("ext_papotons_returns_home")
                it.remove("ext_papotons_agrees_verbs")
            }).profiles.single()
        assertFalse(profile.clearsSentenceAfterSpeaking || profile.returnsHomeAfterFolderWord || profile.agreesVerbsWithSubject)
    }

    /** Un réglage de confort ne rend jamais une sauvegarde irrestaurable (invariant 4). */
    @Test
    fun `any unknown theme comes back light, never refused`() {
        for (value in listOf<Any>("DARK", "sombre", "", 1, true, JSONObject.NULL)) {
            val archive = withFirstProfileChanged { it.put("ext_papotons_theme", value) }

            assertEquals("$value", ThemeChoice.LIGHT.storedValue, restore(archive).profiles.single().theme)
        }
        assertEquals(ThemeChoice.LIGHT.storedValue, restore(withFirstProfileChanged { it.remove("ext_papotons_theme") }).profiles.single().theme)
    }

    /** Une valeur brouillée en base ne repart pas telle quelle dans une sauvegarde. */
    @Test
    fun `a scrambled theme is not exported`() {
        val archive = entries(content.copy(profiles = listOf(leo.copy(theme = "sombre"))))
        val written = JSONObject(checkNotNull(archive[MANIFEST_PATH])).getJSONArray("ext_papotons_profiles").getJSONObject(0)

        assertFalse(written.has("ext_papotons_theme"))
    }

    /** Une valeur brouillée en base ne repart pas telle quelle dans une sauvegarde. */
    @Test
    fun `a scrambled speed is not exported`() {
        val archive = entries(content.copy(profiles = listOf(leo.copy(speechRatePercent = 9_999))))
        val written = JSONObject(checkNotNull(archive[MANIFEST_PATH])).getJSONArray("ext_papotons_profiles").getJSONObject(0)

        assertFalse(written.has("ext_papotons_speech_rate"))
    }

    /** Un réglage de confort ne rend jamais une sauvegarde irrestaurable (invariant 4). */
    @Test
    fun `any unknown speed comes back normal, never refused`() {
        val values = listOf<Any>(60, "lente", "75", 75.5, 1.5, true, 1e20, (1L shl Int.SIZE_BITS) + SpeechRate.SLOW.percent, JSONObject.NULL)
        for (value in values) {
            val archive = withFirstProfileChanged { it.put("ext_papotons_speech_rate", value) }

            assertEquals("$value", SpeechRate.NORMAL.percent, restore(archive).profiles.single().speechRatePercent)
        }
        assertEquals(SpeechRate.NORMAL.percent, restore(withFirstProfileChanged { it.remove("ext_papotons_speech_rate") }).profiles.single().speechRatePercent)
    }

    @Test
    fun `a voice that is not text is refused, never read as missing`() {
        val archive = withFirstProfileChanged { it.put("ext_papotons_voice", 3) }

        assertRefused(RefusalReason.Invalid) { restore(archive) }
    }

    /** Un nom de voix n'est qu'une préférence : hors bornes, l'automatique, sans refuser l'archive ni toucher aux autres. */
    @Test
    fun `a blank or too long voice comes back as the automatic one, and the other profile keeps its voice`() {
        val anna = ProfileEntity(id = 4, name = "Anna", startBoardId = null, voiceName = "fr-fr-x-frb-local")
        val annaHome = BoardEntity(id = 1000, name = "Accueil", rowCount = 2, columnCount = 3, profileId = 4, coreBoardId = 1, screenPosition = 0)
        val tooLong = "v".repeat(MAX_VOICE_NAME_LENGTH + 1)
        val longest = "v".repeat(MAX_VOICE_NAME_LENGTH)

        fun voicesAfterRestore(leoVoice: String) =
            restore(entries(content.copy(profiles = listOf(leo.copy(voiceName = leoVoice), anna), boards = content.boards + annaHome))).profiles.map { it.voiceName }

        assertEquals(listOf(null, "fr-fr-x-frb-local"), voicesAfterRestore(tooLong))
        assertEquals(listOf(null, "fr-fr-x-frb-local"), voicesAfterRestore(" "))
        assertEquals(listOf(longest, "fr-fr-x-frb-local"), voicesAfterRestore(longest))
    }

    @Test
    fun `an exit lock that is not a boolean is refused, never read as missing`() {
        val archive = withFirstProfileChanged { it.put("ext_papotons_exit_locked", "false") }

        assertRefused(RefusalReason.Invalid) { restore(archive) }
    }

    @Test
    fun `a backup from before profiles becomes a single profile`() {
        val archive = entries().toMutableMap()
        val manifest = JSONObject(checkNotNull(archive[MANIFEST_PATH])).put("ext_papotons_backup", 1).apply { remove("ext_papotons_profiles") }
        archive[MANIFEST_PATH] = manifest.toString()
        for (board in content.boards) {
            archive[boardPath(board.id)] = JSONObject(checkNotNull(archive[boardPath(board.id)]))
                .apply { remove("ext_papotons_profile_id"); remove("ext_papotons_core_board_id"); remove("ext_papotons_screen_position") }.toString()
        }

        val restored = restore(archive)

        assertEquals(listOf(ProfileEntity(1, DEFAULT_NAME, startBoardId = null)), restored.profiles)
        // 7 est visé par un dossier : avant les tailles, c'était un dossier de l'adulte, pas l'accueil moyen.
        assertEquals(mapOf(1L to 1L, 7L to null, 12L to 12L), restored.boards.associate { it.id to it.coreBoardId })
        assertTrue(restored.boards.all { it.profileId == 1L })
        assertEquals(mapOf(1L to 0, 7L to null, 12L to null), restored.boards.associate { it.id to it.screenPosition })
    }

    /** Une sauvegarde au format 2 : `content` écrit comme avant les écrans, avec l'écran de départ [startBoardId]. */
    private fun beforeScreens(startBoardId: Long?, value: BackupContent = content): Map<String, String> {
        val archive = entries(value).toMutableMap()
        val manifest = JSONObject(checkNotNull(archive[MANIFEST_PATH])).put("ext_papotons_backup", 2)
        manifest.getJSONArray("ext_papotons_profiles").getJSONObject(0).put("ext_papotons_start_board_id", startBoardId ?: JSONObject.NULL)
        archive[MANIFEST_PATH] = manifest.toString()
        for (board in value.boards) {
            archive[boardPath(board.id)] = JSONObject(checkNotNull(archive[boardPath(board.id)])).apply { remove("ext_papotons_screen_position") }.toString()
        }
        return archive
    }

    @Test
    fun `a backup from before screens opens on its start board, which is then forgotten`() {
        val restored = restore(beforeScreens(startBoardId = 12))

        assertEquals(mapOf(1L to null, 7L to null, 12L to 0), restored.boards.associate { it.id to it.screenPosition })
        assertEquals(listOf(leo.copy(startBoardId = null)), restored.profiles)
    }

    /** L'écran de départ d'un format 2 qui vise un dossier : l'accueil standard le remplace. */
    @Test
    fun `a start board of a backup from before screens that is a folder gives way to the home`() {
        val restored = restore(beforeScreens(startBoardId = 7))

        assertEquals(mapOf(1L to 0, 7L to null, 12L to null), restored.boards.associate { it.id to it.screenPosition })
    }

    /** Données abîmées : toutes les grilles d'un utilisateur sont visées. L'export et la restauration passent quand même. */
    @Test
    fun `a profile whose boards are all opened by folders still restores and exports`() {
        val cycle = content.copy(cells = cells + cell(30, 7, 0, 0).copy(linkedBoardId = 1) + cell(31, 12, 0, 1).copy(linkedBoardId = 12))

        val restored = restore(beforeScreens(startBoardId = null, value = cycle))

        assertEquals(mapOf(1L to 0, 7L to null, 12L to null), restored.boards.associate { it.id to it.screenPosition })
        assertTrue(entries(restored).containsKey(MANIFEST_PATH))
    }

    @Test
    fun `a profile without screens is refused`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(boards = listOf(home.copy(screenPosition = null), food, unreachable))) }
    }

    @Test
    fun `two screens at one place or a negative place are refused`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(boards = listOf(home, food, unreachable.copy(screenPosition = 0)))) }
        assertRefused(RefusalReason.Invalid) { validate(content.copy(boards = listOf(home.copy(screenPosition = -1), food, unreachable))) }
        // Le même rang chez deux utilisateurs, lui, passe.
        val anna = ProfileEntity(id = 2, name = "Anna", startBoardId = null)
        validate(content.copy(profiles = listOf(leo, anna), boards = content.boards + home.copy(id = 1000, profileId = 2)))
    }

    @Test
    fun `a folder that opens another profile's board is refused`() {
        val anna = ProfileEntity(id = 2, name = "Anna", startBoardId = null)
        val annaHome = BoardEntity(id = 1000, name = "Accueil", rowCount = 1, columnCount = 1, profileId = 2, coreBoardId = 1, screenPosition = 0)
        val crossing = content.copy(profiles = listOf(leo, anna), boards = content.boards + annaHome, cells = cells + cell(20, 1000, 0, 0).copy(linkedBoardId = 7))

        assertRefused(RefusalReason.Invalid) { validate(crossing) }
    }

    @Test
    fun `a backup without profile is refused`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(profiles = emptyList())) }
    }

    @Test
    fun `a board of a missing profile is refused`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(boards = listOf(home, food, unreachable.copy(profileId = 3)))) }
        // Format 2 sans `ext_papotons_profile_id` : la grille arrive sans utilisateur.
        assertRefused(RefusalReason.Invalid) { validate(content.copy(boards = listOf(home, food, unreachable.copy(profileId = 0)))) }
    }

    @Test
    fun `a profile without boards is refused, it could never be opened`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(profiles = listOf(leo, ProfileEntity(2, "Anna", null)))) }
    }

    @Test
    fun `a profile name must be filled and not too long`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(profiles = listOf(leo.copy(name = " ")))) }
        assertRefused(RefusalReason.Invalid) { validate(content.copy(profiles = listOf(leo.copy(name = "x".repeat(MAX_PROFILE_NAME_LENGTH + 1))))) }
        validate(content.copy(profiles = listOf(leo.copy(name = "x".repeat(MAX_PROFILE_NAME_LENGTH)))))
    }

    @Test
    fun `profile ids are unique`() {
        assertRefused(RefusalReason.Invalid) { validate(content.copy(profiles = listOf(leo, leo))) }
    }

    @Test
    fun `the largest number of profiles passes, one more is refused`() {
        fun withProfiles(count: Int): BackupContent {
            val profiles = (1L..count).map { ProfileEntity(it, "p$it", startBoardId = null) }
            val boards = profiles.map { BoardEntity(id = it.id, name = "b", rowCount = 1, columnCount = 1, profileId = it.id, screenPosition = 0) }
            return BackupContent(profiles, boards, emptyList(), emptyList())
        }

        validate(withProfiles(MAX_PROFILES))
        assertRefused(RefusalReason.TooLarge) { validate(withProfiles(MAX_PROFILES + 1)) }
    }

    @Test
    fun `the root for other readers is the home of the first profile`() {
        // Le premier utilisateur (id 1) a son accueil à 1001 ; la grille 1 est l'accueil d'un autre.
        val first = ProfileEntity(id = 1, name = "Léo", startBoardId = null)
        val second = ProfileEntity(id = 4, name = "Anna", startBoardId = null)
        val boards = listOf(
            BoardEntity(id = 1, name = "Accueil", rowCount = 1, columnCount = 1, profileId = 4, coreBoardId = 1, screenPosition = 0),
            BoardEntity(id = 1001, name = "Accueil", rowCount = 1, columnCount = 1, profileId = 1, coreBoardId = 1, screenPosition = 0),
        )

        val manifest = JSONObject(checkNotNull(entries(BackupContent(listOf(second, first), boards, emptyList(), emptyList()))[MANIFEST_PATH]))

        assertEquals("boards/1001.obf", manifest.getString("root"))
    }

    /** L'écran de départ ne sert plus : même présent dans un format 3, il n'arrive pas en base. */
    @Test
    fun `a start board in a current backup is not kept`() {
        val archive = entries().toMutableMap()
        val manifest = JSONObject(checkNotNull(archive[MANIFEST_PATH]))
        manifest.getJSONArray("ext_papotons_profiles").getJSONObject(0).put("ext_papotons_start_board_id", 12)
        archive[MANIFEST_PATH] = manifest.toString()

        assertEquals(listOf(leo.copy(startBoardId = null)), restore(archive).profiles)
    }

    /** Un rang que l'appli ne pourrait pas suivre (l'écran suivant déborderait) est refusé ; le plus grand accepté passe. */
    @Test
    fun `a screen position beyond the largest accepted one is refused`() {
        validate(content.copy(boards = listOf(home.copy(screenPosition = MAX_SCREEN_POSITION), food, unreachable)))
        assertRefused(RefusalReason.Invalid) { validate(content.copy(boards = listOf(home.copy(screenPosition = MAX_SCREEN_POSITION + 1), food, unreachable))) }
    }
}

