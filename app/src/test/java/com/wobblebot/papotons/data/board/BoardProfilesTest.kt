package com.wobblebot.papotons.data.board

import android.content.Context
import com.wobblebot.papotons.apps.AppLink
import com.wobblebot.papotons.apps.MAX_APPS_PER_PROFILE
import com.wobblebot.papotons.backup.MAX_BOARD_ID
import com.wobblebot.papotons.backup.MAX_BOARDS
import com.wobblebot.papotons.backup.MAX_CELLS
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.MAX_PROFILES
import com.wobblebot.papotons.data.profile.MAX_PROFILE_NAME_LENGTH
import com.wobblebot.papotons.data.profile.ProfileAppEntity
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Les utilisateurs côté données : chacun ses grilles, son écran de départ, et rien qui déborde chez l'autre. */
class BoardProfilesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { resources } returns deviceResources(TABLET_SMALLEST_WIDTH_DP)
        every { filesDir } answers { folder.root }
    }
    private val preferences = FakePreferences()

    /** Une base neuve (l'utilisateur 1 aux ids fixes) et son dépôt, accueil ouvert. */
    private suspend fun freshRepository(dao: FakeBoardDao = FakeBoardDao()): BoardRepository =
        BoardRepository(dao, preferences, context).also { it.ensureHomeBoard() }

    private fun FakeBoardDao.homeOf(profileId: Long) = boards.value.single { it.profileId == profileId && it.coreBoardId == HOME_BOARD_ID }.id

    @Test
    fun `a fresh install seeds a first profile at the fixed ids`() = runTest {
        val dao = FakeBoardDao()

        assertEquals(HOME_BOARD_ID, freshRepository(dao).openProfileId.value?.let { dao.homeOf(it) })
        assertEquals(listOf(FIRST_PROFILE_ID), dao.profiles.value.map { it.id })
        assertTrue(dao.boards.value.all { it.profileId == FIRST_PROFILE_ID && it.coreBoardId == it.id })
    }

    /** On a phone, the standard home's cells are too small to read. */
    @Test
    fun `on a phone the first profile and the next ones start on the medium home and its folders`() = runTest {
        every { context.resources } returns deviceResources(PHONE_SMALLEST_WIDTH_DP)
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)

        val anna = repository.createProfile("Anna")

        val mediumHome = BoardSize.MEDIUM.coreHomeId
        val mediumBoardIds = CoreVocabulary.build { "label$it" }.subtree(mediumHome).boards.map { it.id }
        for (profileId in listOf(FIRST_PROFILE_ID, anna)) {
            assertEquals(mediumBoardIds, dao.boards.value.filter { it.profileId == profileId }.map { it.coreBoardId })
            val screen = dao.screensOf(profileId).single()
            assertEquals(mediumHome, screen.coreBoardId)
            assertEquals(BoardSize.MEDIUM, BoardSize.ofHome(screen.rowCount, screen.columnCount))
        }
        assertEquals(mediumHome, repository.ensureHomeBoard())
    }

    /** Le défaut grave : un nouvel utilisateur qui s'ouvrirait sur les grilles du premier. */
    @Test
    fun `a new profile opens on its own home, never on the first profile's`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)

        val anna = repository.createProfile("Anna")
        repository.switchProfile(anna)
        val start = repository.ensureHomeBoard()

        assertEquals(dao.homeOf(anna), start)
        assertTrue("id $start", start >= FIRST_USER_BOARD_ID)
        assertEquals(anna, repository.openProfileId.value)
    }

    @Test
    fun `a start board pointing at another profile's board falls back to the profile's own home`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        dao.profiles.value = dao.profiles.value.map { if (it.id == anna) it.copy(startBoardId = BoardSize.MEDIUM.homeBoardId) else it }

        repository.switchProfile(anna)

        assertEquals(dao.homeOf(anna), repository.ensureHomeBoard())
    }

    @Test
    fun `a vanished open profile falls back to the smallest one`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        repository.switchProfile(42)

        assertEquals(HOME_BOARD_ID, repository.ensureHomeBoard())
        assertEquals(FIRST_PROFILE_ID, repository.openProfileId.value)
    }

    @Test
    fun `each profile keeps its own screens`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        repository.switchProfile(anna)
        repository.ensureHomeBoard()

        val annaHouse = repository.createScreen("Maison", BoardSize.MEDIUM)
        repository.moveScreen(annaHouse, 0)

        assertEquals(anna, dao.boards.value.single { it.id == annaHouse }.profileId)
        assertEquals(BoardSize.MEDIUM.homeBoardId, dao.boards.value.single { it.id == annaHouse }.coreBoardId)
        repository.switchProfile(FIRST_PROFILE_ID)
        assertEquals(HOME_BOARD_ID, repository.ensureHomeBoard())
        repository.switchProfile(anna)
        assertEquals(annaHouse, repository.ensureHomeBoard())
    }

    /** Écrit pendant un changement d'utilisateur, un dossier ne doit jamais relier deux utilisateurs. */
    @Test
    fun `a folder belongs to the profile of its parent board, not to the open one`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        val annaHome = dao.homeOf(anna)

        // L'utilisateur 1 est ouvert ; la grille parente est à Anna. Ligne 6 de l'accueil : libre.
        repository.addFolder(annaHome, 6, 7, CellContent("Animaux", null, null, null, null), BoardSize.STANDARD)

        assertEquals(anna, dao.boards.value.single { it.name == "Animaux" }.profileId)
    }

    @Test
    fun `deleting a profile removes only its boards and returns its photos`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val firstBoards = dao.boards.value.toSet()
        val anna = repository.createProfile("Anna")
        val annaHome = dao.homeOf(anna)
        repository.addWord(annaHome, 6, 7, CellContent("Mamie", null, null, "0a1b2c3d-0000-4000-8000-00000000000a.jpg", null))
        repository.addFolder(annaHome, 6, 6, CellContent("Animaux", null, null, null, null), BoardSize.STANDARD)

        val photos = repository.deleteProfile(anna)

        assertEquals(listOf("0a1b2c3d-0000-4000-8000-00000000000a.jpg"), photos)
        assertEquals(firstBoards, dao.boards.value.toSet())
        assertEquals(listOf(FIRST_PROFILE_ID), dao.profiles.value.map { it.id })
    }

    @Test
    fun `deleting a profile never gives to delete a photo a word of the sentence still shows`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        val annaHome = dao.homeOf(anna)
        repository.addWord(annaHome, 6, 6, CellContent("Mamie", null, null, "mamie.jpg", null))
        repository.addWord(annaHome, 6, 7, CellContent("Papi", null, null, "papi.jpg", null))
        repository.keepSentencePictures(setOf(Picture.Photo("mamie.jpg")))

        assertEquals(listOf("papi.jpg"), repository.deleteProfile(anna))
    }

    @Test
    fun `deleting the open profile gives all its photos to delete, its sentence going with it`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        repository.switchProfile(anna)
        repository.addWord(dao.homeOf(anna), 6, 6, CellContent("Mamie", null, null, "mamie.jpg", null))
        repository.keepSentencePictures(setOf(Picture.Photo("mamie.jpg")))

        assertEquals(listOf("mamie.jpg"), repository.deleteProfile(anna))
    }

    @Test
    fun `deleting the open profile first opens another one`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        repository.switchProfile(anna)
        repository.ensureHomeBoard()
        val switchesBefore = repository.profileSwitches.value

        repository.deleteProfile(anna)

        assertEquals(switchesBefore + 1, repository.profileSwitches.value)
        assertEquals(FIRST_PROFILE_ID, repository.openProfileId.value)
        assertEquals(HOME_BOARD_ID, repository.ensureHomeBoard())
    }

    /** Sinon la phrase de l'enfant se viderait quand l'adulte supprime un autre utilisateur. */
    @Test
    fun `deleting another profile leaves the open one alone`() = runTest {
        val repository = freshRepository()
        val anna = repository.createProfile("Anna")
        val switchesBefore = repository.profileSwitches.value

        repository.deleteProfile(anna)

        assertEquals(switchesBefore, repository.profileSwitches.value)
        assertEquals(FIRST_PROFILE_ID, repository.openProfileId.value)
    }

    /** Le nombre de grilles et de cases qu'ajoute un utilisateur : mesuré, la graine pouvant grandir. */
    private suspend fun BoardRepository.seedSizeOfAProfile(dao: FakeBoardDao): Pair<Int, Int> {
        val boards = dao.boards.value.size
        val cells = dao.cells.value.size
        createProfile("mesure")
        return dao.boards.value.size - boards to dao.cells.value.size - cells
    }

    @Test
    fun `a profile that would exceed the boards of a backup is refused, one that fits is created`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val (seedBoards, _) = repository.seedSizeOfAProfile(dao)
        val firstFillerId = 100_000L
        val missing = MAX_BOARDS - seedBoards + 1 - dao.boards.value.size
        dao.boards.value += (0 until missing).map { BoardEntity(firstFillerId + it, "rempli", 1, 1, profileId = FIRST_PROFILE_ID) }
        val profileCount = dao.profiles.value.size

        assertThrows(TooManyProfilesException::class.java) { runBlocking { repository.createProfile("de trop") } }
        assertEquals(profileCount, dao.profiles.value.size)

        dao.boards.value = dao.boards.value.filter { it.id != firstFillerId }
        repository.createProfile("juste")
        assertEquals(MAX_BOARDS, dao.boards.value.size)
    }

    @Test
    fun `a profile that would exceed the cells of a backup is refused, one that fits is created`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val (_, seedCells) = repository.seedSizeOfAProfile(dao)
        dao.extraCellCount = MAX_CELLS - dao.cells.value.size - seedCells + 1
        val profileCount = dao.profiles.value.size

        assertThrows(TooManyProfilesException::class.java) { runBlocking { repository.createProfile("de trop") } }
        assertEquals(profileCount, dao.profiles.value.size)

        dao.extraCellCount -= 1
        repository.createProfile("juste")
        assertEquals(MAX_CELLS, dao.countCells())
    }

    @Test
    fun `a profile whose board ids would pass the backup limit is refused, one that fits is created`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val (seedBoards, _) = repository.seedSizeOfAProfile(dao)
        val tooHigh = MAX_BOARD_ID - seedBoards + 1
        dao.boards.value += BoardEntity(tooHigh, "rempli", 1, 1, profileId = FIRST_PROFILE_ID)

        assertThrows(TooManyProfilesException::class.java) { runBlocking { repository.createProfile("de trop") } }

        dao.boards.value = dao.boards.value.map { if (it.id == tooHigh) it.copy(id = tooHigh - 1) else it }
        repository.createProfile("juste")
        assertEquals(MAX_BOARD_ID, dao.boards.value.maxOf { it.id })
    }

    @Test
    fun `no more than the maximum number of profiles can be created`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        repeat(MAX_PROFILES - 1) { repository.createProfile("p$it") }
        val boardCount = dao.boards.value.size

        assertThrows(TooManyProfilesException::class.java) { runBlocking { repository.createProfile("one too many") } }
        assertEquals(MAX_PROFILES, dao.profiles.value.size)
        assertEquals(boardCount, dao.boards.value.size)
    }

    @Test
    fun `deleting a folder never deletes a screen of a profile added later`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        repository.switchProfile(anna)
        val annaLarge = repository.createScreen("Maison", BoardSize.LARGE_CELLS)
        val annaHome = dao.homeOf(anna)
        repository.addWord(annaHome, 6, 7, CellContent("porte", null, null, null, null))
        val door = dao.cells.value.single { it.label == "porte" }
        dao.cells.value = dao.cells.value.map { if (it.id == door.id) it.copy(linkedBoardId = annaLarge) else it }
        val doorCell = checkNotNull(repository.observeBoard(annaHome).first()).cells.single { it.label == "porte" }

        repository.deleteCell(doorCell, boardId = annaHome, openRootBoardId = annaHome)

        assertTrue(dao.boards.value.any { it.id == annaLarge })
    }

    @Test
    fun `the last profile cannot be deleted`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)

        assertThrows(LastProfileException::class.java) { runBlocking { repository.deleteProfile(FIRST_PROFILE_ID) } }
        assertEquals(1, dao.profiles.value.size)
    }

    @Test
    fun `switching profiles is not a change to save`() = runTest {
        val repository = freshRepository()
        val anna = repository.createProfile("Anna")
        val (_, count) = repository.snapshot()
        repository.markSaved(count)

        repository.switchProfile(anna)

        assertFalse(repository.observeUnsavedChanges().first())
    }

    /** Protégé par défaut : un utilisateur ajouté ne sort jamais librement vers le bureau. */
    @Test
    fun `the exit lock is on by default and changes only the profile it targets`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        val (_, count) = repository.snapshot()
        repository.markSaved(count)
        assertTrue(repository.observeProfiles().first().all { it.isExitLocked })
        assertFalse(repository.observeUnsavedChanges().first())

        repository.setExitLocked(anna, isLocked = false)

        assertEquals(mapOf(FIRST_PROFILE_ID to true, anna to false), repository.observeProfiles().first().associate { it.id to it.isExitLocked })
        // L'option part dans la sauvegarde : elle est un changement à sauvegarder.
        assertTrue(repository.observeUnsavedChanges().first())
        assertThrows(ProfileNotFoundException::class.java) { runBlocking { repository.setExitLocked(42, isLocked = false) } }
    }

    @Test
    fun `a theme is light by default and changes only the profile it targets`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        val (_, count) = repository.snapshot()
        repository.markSaved(count)

        repository.setTheme(anna, ThemeChoice.DARK)

        assertEquals(mapOf(FIRST_PROFILE_ID to ThemeChoice.LIGHT, anna to ThemeChoice.DARK), repository.observeProfiles().first().associate { it.id to it.theme })
        // Le thème part dans la sauvegarde : il est un changement à sauvegarder.
        assertTrue(repository.observeUnsavedChanges().first())
        assertThrows(ProfileNotFoundException::class.java) { runBlocking { repository.setTheme(42, ThemeChoice.SYSTEM) } }
    }

    @Test
    fun `a speed is normal by default and changes only the profile it targets`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        val (_, count) = repository.snapshot()
        repository.markSaved(count)

        repository.setSpeechRate(anna, SpeechRate.VERY_SLOW)

        assertEquals(mapOf(FIRST_PROFILE_ID to SpeechRate.NORMAL, anna to SpeechRate.VERY_SLOW), repository.observeProfiles().first().associate { it.id to it.speechRate })
        // La vitesse part dans la sauvegarde : elle est un changement à sauvegarder.
        assertTrue(repository.observeUnsavedChanges().first())
        assertThrows(ProfileNotFoundException::class.java) { runBlocking { repository.setSpeechRate(42, SpeechRate.FAST) } }
    }

    @Test
    fun `a voice is automatic by default and changes only the profile it targets`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        val (_, count) = repository.snapshot()
        repository.markSaved(count)

        repository.setVoice(anna, "fr-fr-x-frb-local")

        assertEquals(mapOf(FIRST_PROFILE_ID to null, anna to "fr-fr-x-frb-local"), repository.observeProfiles().first().associate { it.id to it.voiceName })
        // La voix part dans la sauvegarde : elle est un changement à sauvegarder.
        assertTrue(repository.observeUnsavedChanges().first())
        repository.setVoice(anna, null)
        assertEquals(null, repository.observeProfiles().first().single { it.id == anna }.voiceName)
        assertThrows(ProfileNotFoundException::class.java) { runBlocking { repository.setVoice(42, "fr-fr-x-frb-local") } }
        // Le nom vient du moteur : un nom hors bornes est un défaut de l'appelant, jamais enregistré.
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.setVoice(anna, " ") } }
        assertEquals(null, repository.observeProfiles().first().single { it.id == anna }.voiceName)
    }

    /** Grilles perdues, utilisateurs restés : le vocabulaire revient chez le plus petit, les autres partent. */
    @Test
    fun `reseeding a database without boards drops the profiles left without boards`() = runTest {
        val dao = FakeBoardDao(profiles = listOf(ProfileEntity(2, "Léo", null), ProfileEntity(5, "Anna", null)))

        freshRepository(dao)

        assertEquals(listOf(2L), dao.profiles.value.map { it.id })
        assertTrue(dao.boards.value.all { it.profileId == 2L })
    }

    @Test
    fun `a name the backup would refuse is never written`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)

        assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.createProfile(" ") } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { repository.renameProfile(FIRST_PROFILE_ID, "x".repeat(MAX_PROFILE_NAME_LENGTH + 1)) } }
        assertEquals(1, dao.profiles.value.size)
    }

    @Test
    fun `profiles are listed with their names`() = runTest {
        val dao = FakeBoardDao(profiles = emptyList())
        val repository = freshRepository(dao)
        repository.createProfile("Anna")
        repository.renameProfile(FIRST_PROFILE_ID, "Léo")

        assertEquals(listOf("Léo", "Anna"), repository.observeProfiles().first().map { it.name })
    }

    @Test
    fun `a restored profile without the open id opens the smallest`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val (content, _) = repository.snapshot()
        val renumbered = content.copy(
            profiles = listOf(ProfileEntity(5, "Léo", startBoardId = null)),
            boards = content.boards.map { it.copy(profileId = 5) },
        )

        repository.replaceAll(renumbered, isSaved = true)

        assertEquals(HOME_BOARD_ID, repository.ensureHomeBoard())
        assertEquals(5L, repository.openProfileId.value)
    }

    @Test
    fun `a restore that keeps the open profile keeps it open`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        repository.switchProfile(anna)
        repository.ensureHomeBoard()
        val (content, _) = repository.snapshot()

        repository.replaceAll(content, isSaved = true)

        assertEquals(dao.homeOf(anna), repository.ensureHomeBoard())
        assertEquals(anna, repository.openProfileId.value)
    }

    private val paint = AppLink("org.zebra.paint", 5)
    private val game = AppLink("com.example.game", 20)
    private val music = AppLink("net.music.box", 45)

    private fun FakeBoardDao.appLinksOf(profileId: Long) =
        apps.value.filter { it.profileId == profileId }.sortedBy { it.position }.map { AppLink(it.packageName, it.minutes) }

    /** Après des retraits, les rangs ont des trous : la suivante va après la dernière, pas au rang du compte. */
    @Test
    fun `an added app goes after the last one of its profile, a repeated one is ignored`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        dao.apps.value = listOf(
            ProfileAppEntity(profileId = FIRST_PROFILE_ID, packageName = paint.packageName, minutes = paint.minutes, position = 7),
            ProfileAppEntity(profileId = FIRST_PROFILE_ID, packageName = game.packageName, minutes = game.minutes, position = 3),
        )

        repository.addApp(FIRST_PROFILE_ID, music)
        repository.addApp(FIRST_PROFILE_ID, paint.copy(minutes = 60))
        repository.addApp(anna, paint)

        assertEquals(listOf(game, paint, music), repository.observeApps(FIRST_PROFILE_ID).first())
        assertEquals(listOf(paint), repository.observeApps(anna).first())
    }

    @Test
    fun `a thirteenth app is refused, and so is an invalid one`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val full = (0 until MAX_APPS_PER_PROFILE).map { AppLink("com.example.app$it", 15) }
        full.forEach { repository.addApp(FIRST_PROFILE_ID, it) }

        assertThrows(TooManyAppsException::class.java) { runBlocking { repository.addApp(FIRST_PROFILE_ID, paint) } }
        repository.addApp(FIRST_PROFILE_ID, full.first())
        assertEquals(full, dao.appLinksOf(FIRST_PROFILE_ID))

        repository.removeApp(FIRST_PROFILE_ID, full.first().packageName)
        for (invalid in listOf(AppLink("pas un paquet", 15), paint.copy(minutes = 0), paint.copy(minutes = 61))) {
            assertThrows(InvalidAppException::class.java) { runBlocking { repository.addApp(FIRST_PROFILE_ID, invalid) } }
        }
        assertEquals(full.drop(1), dao.appLinksOf(FIRST_PROFILE_ID))
    }

    @Test
    fun `removing an app keeps the others in their order, and touches no other profile`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        listOf(paint, game, music).forEach { repository.addApp(FIRST_PROFILE_ID, it) }
        repository.addApp(anna, game)

        repository.removeApp(FIRST_PROFILE_ID, game.packageName)

        assertEquals(listOf(paint, music), dao.appLinksOf(FIRST_PROFILE_ID))
        assertEquals(listOf(game), dao.appLinksOf(anna))
    }

    @Test
    fun `a new time changes only that app of that profile, never out of bounds`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        listOf(paint, game).forEach { repository.addApp(FIRST_PROFILE_ID, it) }
        repository.addApp(anna, game)

        repository.setAppMinutes(FIRST_PROFILE_ID, game.copy(minutes = 60))
        assertThrows(InvalidAppException::class.java) { runBlocking { repository.setAppMinutes(FIRST_PROFILE_ID, paint.copy(minutes = 61)) } }

        assertEquals(listOf(paint, game.copy(minutes = 60)), dao.appLinksOf(FIRST_PROFILE_ID))
        assertEquals(listOf(game), dao.appLinksOf(anna))
    }

    @Test
    fun `deleting a profile takes its apps, never another profile's`() = runTest {
        val dao = FakeBoardDao()
        val repository = freshRepository(dao)
        val anna = repository.createProfile("Anna")
        repository.addApp(FIRST_PROFILE_ID, paint)
        listOf(game, music).forEach { repository.addApp(anna, it) }

        repository.deleteProfile(anna)

        assertEquals(listOf(FIRST_PROFILE_ID), dao.apps.value.map { it.profileId })
        assertEquals(listOf(paint), repository.observeApps(FIRST_PROFILE_ID).first())
    }

    /** Invariant 4 : la liste de chaque utilisateur part dans l'export. */
    @Test
    fun `the exported content carries the apps of every profile, in their order`() = runTest {
        val repository = freshRepository()
        val anna = repository.createProfile("Anna")
        listOf(paint, game, music).forEach { repository.addApp(FIRST_PROFILE_ID, it) }
        listOf(music.copy(minutes = 10), paint).forEach { repository.addApp(anna, it) }

        val (content, _) = repository.snapshot()

        assertEquals(
            mapOf(FIRST_PROFILE_ID to listOf(paint, game, music), anna to listOf(music.copy(minutes = 10), paint)),
            content.apps.sortedBy { it.position }.groupBy({ it.profileId }, { AppLink(it.packageName, it.minutes) }),
        )
    }
}
