package com.wobblebot.papotons.ui.board

import android.content.Context
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteException
import android.net.Uri
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.wobblebot.papotons.backup.BackupContent
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.board.BoardEntity
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.CellEntity
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.board.TestDatabases
import com.wobblebot.papotons.data.pictogram.PictogramResult
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.domain.Screen
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.grammar.ConjugationTable
import com.wobblebot.papotons.grammar.FakeConjugations
import com.wobblebot.papotons.grammar.SentenceWord
import com.wobblebot.papotons.keyboard.KeyboardInput
import com.wobblebot.papotons.speech.OnlineQuestionsStore
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.ui.settings.SettingsPage
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException

/** Nom persisté du marqueur : le changer ferait passer toute installation existante pour neuve. */
private val CORE_VOCABULARY_SEEDED = booleanPreferencesKey("core_vocabulary_seeded")

/** A folder linking back to the home board, followed again and again: past SQLite's bound parameters. */
private const val DEEP_STACK_LOOPS = 600

@OptIn(ExperimentalCoroutinesApi::class)
class BoardViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val speaker = FakeSpeaker()
    private val volume = FakeMediaVolume()
    private val arasaac = FakeArasaacClient()
    private val pictogramStore = FakePictogramStore()
    private val photos = FakePhotoStore()
    private val conjugations = FakeConjugations()
    private var nowMs = 0L
    private var filesDirectory = File("build/tmp/no-files")
    private val preferences = FakePreferences()
    private val onlineQuestions = OnlineQuestionsStore(preferences)
    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        // Aucune copie de base corrompue, sauf dans un test qui en pose.
        every { filesDir } answers { filesDirectory }
    }

    // Accueil → dossier « A » (grille 2) → dossier « B » (grille 3) : une pile de trois
    // distingue « Retour » (un cran) de « Accueil » (la racine).
    private val boards = listOf(
        BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 2, columnCount = 2),
        BoardEntity(id = 2, name = "second", rowCount = 1, columnCount = 2),
        BoardEntity(id = 3, name = "third", rowCount = 2, columnCount = 1),
    )
    private val cells = listOf(
        CellEntity(id = 1, boardId = HOME_BOARD_ID, row = 0, column = 0, label = "je", linkedBoardId = null, pictogramId = 10, category = null),
        CellEntity(id = 2, boardId = HOME_BOARD_ID, row = 0, column = 1, label = "veux", linkedBoardId = null, pictogramId = null, category = null),
        CellEntity(id = 3, boardId = HOME_BOARD_ID, row = 1, column = 0, label = "A", linkedBoardId = 2, pictogramId = null, category = null),
        CellEntity(id = 4, boardId = HOME_BOARD_ID, row = 1, column = 1, label = "lost", linkedBoardId = 99, pictogramId = null, category = null),
        CellEntity(id = 5, boardId = 2, row = 0, column = 0, label = "B", linkedBoardId = 3, pictogramId = null, category = null),
        CellEntity(id = 6, boardId = 3, row = 0, column = 0, label = "rouge", linkedBoardId = null, pictogramId = null, category = null),
        CellEntity(id = 8, boardId = 3, row = 1, column = 0, label = "ai", linkedBoardId = null, category = "VERB", pictogramId = 80),
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.startViewModel(
        dao: FakeBoardDao = FakeBoardDao(boards, cells),
        savedState: SavedStateHandle = SavedStateHandle(),
        voice: FakeSpeaker = speaker,
    ): BoardViewModel {
        val viewModel = BoardViewModel(BoardRepository(dao, preferences, context).also { it.fileDispatcher = dispatcher }, voice, volume, arasaac, pictogramStore, photos, conjugations, onlineQuestions, savedState).also { it.elapsedRealtimeMs = { nowMs } }
        backgroundScope.launch { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun BoardViewModel.state() = uiState.value

    private fun BoardViewModel.messageTexts() = state().message.map { it.text }

    private fun BoardViewModel.cell(label: String): Cell = checkNotNull(state().board).grid.flatten().filterNotNull().first { it.label == label }

    private fun BoardViewModel.tap(label: String) {
        onCellClick(cell(label))
    }

    private fun BoardViewModel.typeWord(word: String, closesKeyboard: Boolean) {
        onKeyboardInput { KeyboardInput(word) }
        onTypedWord(closesKeyboard)
    }

    /** Ouvre la grille 3, où « ai » est un verbe avec un picto. */
    private fun BoardViewModel.openVerbBoard() {
        tap("A")
        tap("B")
    }

    @Test
    fun `nothing is shown until the first launch insertion is done`() = runTest(dispatcher) {
        val dao = FakeBoardDao().apply { insertGate = CompletableDeferred() }
        val viewModel = startViewModel(dao)

        assertNull(viewModel.state().board)
        // Le marqueur suit l'insertion, jamais ne la précède.
        assertNull(preferences.current[CORE_VOCABULARY_SEEDED])
        checkNotNull(dao.insertGate).complete(Unit)

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertEquals(true, preferences.current[CORE_VOCABULARY_SEEDED])
    }

    @Test
    fun `lost boards raise an alert that only an acknowledgement clears`() = runTest(dispatcher) {
        preferences.updateData { it.toMutablePreferences().apply { set(CORE_VOCABULARY_SEEDED, true) } }
        val viewModel = startViewModel(FakeBoardDao())

        // On peut parler tout de suite : le vocabulaire de base est remis.
        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertTrue(viewModel.state().hasLostBoards)

        // La personne elle-même, en mode utilisateur : l'alerte destinée à l'adulte reste.
        viewModel.onAcknowledgeLostBoards()
        assertTrue(viewModel.state().hasLostBoards)
        viewModel.onCaregiverSignedIn(SIGNED_IN_CAREGIVER_ID)
        viewModel.onAcknowledgeLostBoards()

        assertFalse(viewModel.state().hasLostBoards)
    }

    @Test
    fun `a home board emptied while in use comes back with an alert`() = runTest(dispatcher) {
        val dao = FakeBoardDao()
        val viewModel = startViewModel(dao)
        viewModel.tap(checkNotNull(viewModel.state().board).grid.flatten().filterNotNull().first { it.linkedBoardId == null }.label)

        // Base vidée en cours d'usage.
        dao.cells.value = emptyList()
        dao.boards.value = emptyList()

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertTrue(viewModel.state().hasLostBoards)
        assertEquals(2, dao.insertCount)
    }

    @Test
    fun `the home board is reopened only once while the reopening is pending`() = runTest(dispatcher) {
        val dao = FakeBoardDao()
        startViewModel(dao)
        dao.insertGate = CompletableDeferred()

        dao.boards.value = emptyList()
        // D'autres émissions de l'accueil absent pendant que la réinsertion attend.
        dao.cells.value = emptyList()
        dao.cells.value = listOf(CellEntity(id = 50, boardId = 99, row = 0, column = 0, label = "x", linkedBoardId = null, pictogramId = null, category = null))
        checkNotNull(dao.insertGate).complete(Unit)

        assertEquals(2, dao.insertCount)
    }

    @Test
    fun `a first launch raises no lost boards alert`() = runTest(dispatcher) {
        val viewModel = startViewModel(FakeBoardDao())

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertFalse(viewModel.state().hasLostBoards)
    }

    @Test
    fun `the board is shown with its name and each cell at its position`() = runTest(dispatcher) {
        // Grille 2 × 3 non carrée : des dimensions inversées déplaceraient « coin ».
        val dao = FakeBoardDao(
            boards = listOf(BoardEntity(id = HOME_BOARD_ID, name = "wide", rowCount = 2, columnCount = 3)),
            cells = listOf(CellEntity(id = 1, boardId = HOME_BOARD_ID, row = 1, column = 2, label = "coin", linkedBoardId = null, pictogramId = null, category = null)),
        )

        val board = checkNotNull(startViewModel(dao).state().board)

        assertEquals("wide", board.name)
        assertEquals(2, board.grid.size)
        assertEquals(listOf(3, 3), board.grid.map { it.size })
        assertEquals("coin", board.grid[1][2]?.label)
    }

    @Test
    fun `waking the screen up never shows the loading state again`() = runTest(dispatcher) {
        val viewModel = BoardViewModel(BoardRepository(FakeBoardDao(boards, cells), preferences, context), speaker, volume, arasaac, pictogramStore, photos, conjugations, onlineQuestions, SavedStateHandle()).also { it.elapsedRealtimeMs = { nowMs } }
        val firstCollector = backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.tap("A")
        firstCollector.cancel()
        advanceTimeBy(STOP_TIMEOUT_MS + 1)

        val states = mutableListOf<BoardUiState>()
        backgroundScope.launch { viewModel.uiState.collect { states += it } }

        assertTrue(states.isNotEmpty())
        assertTrue(states.all { it.board?.id == 2L })
    }

    @Test
    fun `a word is spoken and added at the end of the message`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.tap("veux")
        viewModel.tap("je")

        assertEquals(listOf("veux", "je"), speaker.spoken)
        // Touchés vite, les deux mots doivent s'entendre : aucun ne coupe le précédent.
        assertEquals(listOf(false, false), speaker.interruptions)
        assertEquals(listOf("veux", "je"), viewModel.messageTexts())
        // Chaque mot garde le picto de sa case ; « veux » est en texte seul.
        assertEquals(listOf(emptyList(), listOf(10L)), viewModel.state().message.map { token -> token.pictures.map { (it as Picture.Pictogram).id } })
    }

    @Test
    fun `a folder opens its board without speaking or adding anything`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.tap("A")

        assertEquals(2L, viewModel.state().board?.id)
        assertEquals(true, viewModel.state().board?.canGoBack)
        assertTrue(speaker.spoken.isEmpty())
        assertTrue(viewModel.state().message.isEmpty())
    }

    @Test
    fun `back goes up one board`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("A")
        viewModel.tap("B")

        viewModel.onBack()

        assertEquals(2L, viewModel.state().board?.id)
        assertEquals(true, viewModel.state().board?.canGoBack)
    }

    @Test
    fun `home goes back to the root board`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("A")
        viewModel.tap("B")

        viewModel.onHome()

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertEquals(false, viewModel.state().board?.canGoBack)
    }

    /** Each shown board carries the path of its own stack, never one behind or ahead of it. */
    @Test
    fun `every shown board comes with the path of its own stack`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        val shown = mutableListOf<DisplayedBoard>()
        backgroundScope.launch { viewModel.uiState.collect { state -> state.board?.let(shown::add) } }

        viewModel.tap("A")
        viewModel.tap("B")
        viewModel.onBack()
        viewModel.onHome()

        val expectedPaths = mapOf(
            HOME_BOARD_ID to listOf("home"),
            2L to listOf("home", "second"),
            3L to listOf("home", "second", "third"),
        )
        assertEquals(expectedPaths.keys, shown.map { it.id }.toSet())
        shown.forEach { board -> assertEquals(expectedPaths[board.id], board.path) }
    }

    /** Renaming the shown board would prove nothing: its name already comes with it. */
    @Test
    fun `a folder renamed below the shown board is renamed in the path`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.tap("A")
        viewModel.tap("B")

        dao.renameBoard(2, "renamed")

        assertEquals(listOf("home", "renamed", "third"), viewModel.state().board?.path)
    }

    @Test
    fun `a restored stack shows its path, without a board that no longer exists`() = runTest(dispatcher) {
        val savedState = SavedStateHandle(mapOf(NAVIGATION_KEY to longArrayOf(HOME_BOARD_ID, 99, 3)))

        val board = startViewModel(savedState = savedState).state().board

        assertEquals(3L, board?.id)
        assertEquals(listOf("home", "third"), board?.path)
    }

    @Test
    fun `a stack deeper than the database bound still shows its whole path`() = runTest(dispatcher) {
        val loops = List(DEEP_STACK_LOOPS) { listOf(2L, HOME_BOARD_ID) }.flatten()
        val stack = listOf(HOME_BOARD_ID) + loops + listOf(2L, 3L)
        val savedState = SavedStateHandle(mapOf(NAVIGATION_KEY to stack.toLongArray()))

        val board = startViewModel(savedState = savedState).state().board

        assertEquals(3L, board?.id)
        assertEquals(stack.size, board?.path?.size)
        assertEquals(listOf("home", "second", "third"), board?.path?.takeLast(3))
    }

    @Test
    fun `back on the home board stays there`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onBack()

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertEquals(false, viewModel.state().board?.canGoBack)
    }

    @Test
    fun `a folder whose board is missing leads back where it was`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.tap("lost")

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertNull(viewModel.state().editor)
    }

    @Test
    fun `a missing board deeper in the stack leads back one level only`() = runTest(dispatcher) {
        val dao = FakeBoardDao(
            boards,
            cells + CellEntity(id = 7, boardId = 2, row = 0, column = 1, label = "gone", linkedBoardId = 98, pictogramId = null, category = null),
        )
        val viewModel = startViewModel(dao)
        viewModel.tap("A")

        viewModel.tap("gone")

        assertEquals(2L, viewModel.state().board?.id)
        assertEquals(true, viewModel.state().board?.canGoBack)
    }

    @Test
    fun `a second tap while the next board loads does not stack it twice`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        dao.areReadsHeld.value = true

        viewModel.tap("A")
        viewModel.tap("A")
        dao.areReadsHeld.value = false
        viewModel.onBack()

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
    }

    @Test
    fun `a second back while the previous board loads goes up one level only`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.tap("A")
        viewModel.tap("B")
        dao.areReadsHeld.value = true

        viewModel.onBack()
        viewModel.onBack()
        dao.areReadsHeld.value = false

        assertEquals(2L, viewModel.state().board?.id)
    }

    @Test
    fun `a sentence is built across folders and survives going home`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.tap("je")
        viewModel.tap("A")
        viewModel.tap("B")
        viewModel.tap("rouge")
        viewModel.onHome()

        assertEquals(listOf("je", "rouge"), viewModel.messageTexts())
    }

    @Test
    fun `the whole sentence is spoken in order`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("veux")
        viewModel.tap("je")
        speaker.spoken.clear()
        speaker.interruptions.clear()

        viewModel.onSpeakMessage()

        assertEquals(listOf("veux je"), speaker.spoken)
        // La phrase remplace les mots encore en attente au lieu de passer après eux.
        assertEquals(listOf(true), speaker.interruptions)
    }

    @Test
    fun `listening in the editor speaks the cell at once and leaves the sentence alone`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("je")
        speaker.spoken.clear()
        speaker.interruptions.clear()
        val refreshesBefore = volume.refreshCount

        viewModel.onEditorListen("un verre d'eau")

        assertEquals(listOf("un verre d'eau"), speaker.spoken)
        // Un second appui remplace le premier au lieu d'attendre derrière lui.
        assertEquals(listOf(true), speaker.interruptions)
        assertEquals(refreshesBefore + 1, volume.refreshCount)
        assertEquals(listOf("je"), viewModel.messageTexts())
    }

    @Test
    fun `an empty sentence is never sent to the voice`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onSpeakMessage()

        assertTrue(speaker.spoken.isEmpty())
    }

    @Test
    fun `je before a verb is shown and spoken elided, and delete removes the last touched word`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("je")
        viewModel.tap("A")
        viewModel.tap("B")
        viewModel.tap("ai")
        speaker.spoken.clear()

        assertEquals(listOf("j'ai"), viewModel.messageTexts())
        // « j'ai » montre les deux pictos touchés, celui de « je » puis celui du verbe.
        assertEquals(listOf(listOf(10L, 80L)), viewModel.state().message.map { token -> token.pictures.map { (it as Picture.Pictogram).id } })
        viewModel.onSpeakMessage()
        assertEquals(listOf("j'ai"), speaker.spoken)
        assertTrue(speaker.asked.isEmpty())
        viewModel.onDeleteLastWord()
        assertEquals(listOf("je"), viewModel.messageTexts())
    }

    @Test
    fun `delete removes only the last word even when it is repeated`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("je")
        viewModel.tap("veux")
        viewModel.tap("je")

        viewModel.onDeleteLastWord()

        assertEquals(listOf("je", "veux"), viewModel.messageTexts())
    }

    @Test
    fun `delete and clear on an empty sentence change nothing`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onDeleteLastWord()
        viewModel.onClearMessage()

        assertTrue(viewModel.state().message.isEmpty())
    }

    @Test
    fun `the question button ends the sentence with a question mark and says it as a question`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("veux")
        viewModel.tap("je")
        speaker.spoken.clear()
        speaker.interruptions.clear()

        viewModel.onAskQuestion()

        assertEquals(listOf("veux", "je", "?"), viewModel.messageTexts())
        assertEquals(listOf("veux je\u00a0?"), speaker.asked)
        assertTrue(speaker.spoken.isEmpty())
    }

    @Test
    fun `a second question tap says the question again without a second question mark`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("veux")
        viewModel.onAskQuestion()
        speaker.spoken.clear()
        speaker.interruptions.clear()
        speaker.asked.clear()

        viewModel.onAskQuestion()

        assertEquals(listOf("veux", "?"), viewModel.messageTexts())
        assertEquals(listOf("veux\u00a0?"), speaker.asked)
        assertTrue(speaker.spoken.isEmpty())
    }

    @Test
    fun `a sentence already ending with a question word is said again as it is`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()
        viewModel.typeWord("quoi\u00a0?", closesKeyboard = true)
        speaker.spoken.clear()
        speaker.interruptions.clear()

        viewModel.onAskQuestion()

        assertEquals(listOf("quoi\u00a0?"), viewModel.messageTexts())
        assertEquals(listOf("quoi\u00a0?"), speaker.asked)
        assertTrue(speaker.spoken.isEmpty())
    }

    @Test
    fun `speak asks a sentence whose typed last word ends with a question mark`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("je")
        viewModel.onKeyboardClick()
        viewModel.typeWord("quoi ?", closesKeyboard = true)
        speaker.spoken.clear()

        viewModel.onSpeakMessage()

        assertEquals(listOf("je quoi ?"), speaker.asked)
        assertTrue(speaker.spoken.isEmpty())
    }

    @Test
    fun `the question button on an empty sentence neither adds nor says anything`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onAskQuestion()

        assertTrue(viewModel.state().message.isEmpty())
        assertTrue(speaker.spoken.isEmpty())
        assertTrue(speaker.asked.isEmpty())
    }

    @Test
    fun `the online questions switch is off at first, then reaches the voice and the Settings`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onOnlineQuestionsChanged(true)

        assertTrue(viewModel.isOnlineQuestionsEnabled.value)
        assertEquals(listOf(false, true), speaker.onlineQuestions)
        assertFalse(viewModel.isOnlineQuestionsNotSaved.value)
    }

    @Test
    fun `a failed save of the online questions switch is said until the next success`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        preferences.writeFailure = IOException("disk full")

        viewModel.onOnlineQuestionsChanged(true)

        assertTrue(viewModel.isOnlineQuestionsNotSaved.value)
        assertFalse(viewModel.isOnlineQuestionsEnabled.value)
        preferences.writeFailure = null
        viewModel.onOnlineQuestionsChanged(true)
        assertFalse(viewModel.isOnlineQuestionsNotSaved.value)
    }

    @Test
    fun `a failed save of the online questions switch is forgotten when the Settings open again`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onCaregiverSignedIn(SIGNED_IN_CAREGIVER_ID)
        preferences.writeFailure = IOException("disk full")
        viewModel.onOnlineQuestionsChanged(true)
        assertTrue(viewModel.isOnlineQuestionsNotSaved.value)

        assertTrue(viewModel.onSettingsRequested())

        assertFalse(viewModel.isOnlineQuestionsNotSaved.value)
    }

    @Test
    fun `delete removes the question mark like a word`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("veux")
        viewModel.onAskQuestion()

        viewModel.onDeleteLastWord()

        assertEquals(listOf("veux"), viewModel.messageTexts())
    }

    @Test
    fun `clear empties the message`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("veux")
        viewModel.tap("je")

        viewModel.onClearMessage()

        assertTrue(viewModel.state().message.isEmpty())
        // Les mots touchés en rafale qui attendent encore leur tour se taisent avec le message.
        assertEquals(1, speaker.stopCount)
    }

    @Test
    fun `the voice status reaches the screen`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        speaker.status.value = SpeechStatus.Unavailable

        assertEquals(SpeechStatus.Unavailable, viewModel.state().speechStatus)
    }

    @Test
    fun `recovering the voice asks the speaker, and reads the installed voices again`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.recoverSpeech()

        assertEquals(1, speaker.recoverCount)
        assertEquals(1, speaker.refreshCount)
    }

    @Test
    fun `the voice preview reaches the speaker with its text, voice and speed`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onVoicePreview("essai", "fr-b", SpeechRate.SLOW)

        assertEquals(listOf(Triple("essai", "fr-b", SpeechRate.SLOW)), speaker.previews)
        assertTrue(speaker.spoken.isEmpty())
    }

    @Test
    fun `the voice is released with the view model`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        val store = ViewModelStore()
        store.put("board", viewModel)

        store.clear()

        assertTrue(speaker.isShutDown)
    }

    /** Ce que le système garde quand il tue le processus : une copie, le premier ViewModel libéré. */
    private fun BoardViewModel.dieAndKeep(savedState: SavedStateHandle): SavedStateHandle {
        ViewModelStore().apply { put("board", this@dieAndKeep) }.clear()
        return SavedStateHandle(savedState.keys().associateWith { savedState.get<Any>(it) })
    }

    @Test
    fun `the sentence and the open board survive the process death`() = runTest(dispatcher) {
        val savedState = SavedStateHandle()
        val first = startViewModel(savedState = savedState)
        first.tap("je")
        first.tap("A")
        first.tap("B")
        first.tap("ai")
        first.onAskQuestion()

        val second = startViewModel(savedState = first.dieAndKeep(savedState), voice = FakeSpeaker())

        // Pile de trois grilles : la troisième revient, pas l'accueil ni la deuxième.
        assertEquals(3L, second.state().board?.id)
        assertTrue(second.state().board?.canGoBack == true)
        // « j'ai » se refait : la catégorie du verbe est revenue avec le mot ; le « ? » revient comme un mot.
        assertEquals(listOf("j'ai", "?"), second.messageTexts())
        assertEquals(listOf(listOf(10L, 80L), emptyList()), second.state().message.map { token -> token.pictures.map { (it as Picture.Pictogram).id } })
        second.onAskQuestion()
        assertEquals(listOf("j'ai", "?"), second.messageTexts())
    }

    @Test
    fun `a saved stack that does not start at home is dropped for home`() = runTest(dispatcher) {
        val savedState = SavedStateHandle(mapOf(NAVIGATION_KEY to longArrayOf(2, 3)))

        assertEquals(HOME_BOARD_ID, startViewModel(savedState = savedState).state().board?.id)
        // L'état sauvé suit : la pile rejetée ne revient pas à la mort suivante.
        assertEquals(listOf(HOME_BOARD_ID), savedState.get<LongArray>(NAVIGATION_KEY)?.toList())
    }

    @Test
    fun `a saved word whose category no longer exists comes back without color`() {
        val word = SavedWord("x", "GONE", 7).toSentenceWord()

        assertNull(word.category)
        assertEquals("x" to Picture.Pictogram(7), word.label to word.picture)
    }

    @Test
    fun `a saved photo comes back, and wins over a pictogram`() {
        val word = SavedWord("Mamie", null, 7, photoFile = "a1b2.jpg").toSentenceWord()

        assertEquals(Picture.Photo("a1b2.jpg"), word.picture)
        assertEquals(word, SavedWord.from(word).toSentenceWord())
    }

    @Test
    fun `a cell says its own text, and that text enters the sentence`() = runTest(dispatcher) {
        val dao = FakeBoardDao(
            listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 1, columnCount = 1)),
            listOf(CellEntity(id = 1, boardId = HOME_BOARD_ID, row = 0, column = 0, label = "Mamie", linkedBoardId = null, pictogramId = 7, category = null, photoFile = "m.jpg", spokenText = "Mamie Jeanne")),
        )
        val viewModel = startViewModel(dao)

        viewModel.tap("Mamie")

        assertEquals(listOf("Mamie Jeanne"), speaker.spoken)
        assertEquals(listOf("Mamie Jeanne"), viewModel.messageTexts())
        assertEquals(listOf(listOf(Picture.Photo("m.jpg"))), viewModel.state().message.map { it.pictures })
    }

    @Test
    fun `a board gone from the saved stack is left, the sentence stays`() = runTest(dispatcher) {
        val savedState = SavedStateHandle()
        val first = startViewModel(savedState = savedState)
        first.tap("veux")
        val kept = first.dieAndKeep(savedState).apply { set(NAVIGATION_KEY, longArrayOf(HOME_BOARD_ID, 2, 99)) }

        val second = startViewModel(savedState = kept, voice = FakeSpeaker())

        assertEquals(2L, second.state().board?.id)
        assertEquals(listOf("veux"), second.messageTexts())
    }

    @Test
    fun `going back, deleting a word and clearing all reach the saved state`() = runTest(dispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = startViewModel(savedState = savedState)
        viewModel.tap("je")
        viewModel.tap("veux")
        viewModel.tap("A")

        viewModel.onBack()
        viewModel.onDeleteLastWord()

        assertEquals(listOf(HOME_BOARD_ID), savedState.get<LongArray>(NAVIGATION_KEY)?.toList())
        assertEquals(listOf("je"), savedState.get<ArrayList<SavedWord>>(MESSAGE_KEY)?.map { it.label })

        viewModel.onClearMessage()

        assertEquals(emptyList<SavedWord>(), savedState.get<ArrayList<SavedWord>>(MESSAGE_KEY))
    }

    @Test
    fun `the saved stack stays saved while home is being prepared`() = runTest(dispatcher) {
        // Le processus peut mourir à nouveau pendant l'attente : la pile sauvée doit y être encore.
        val savedState = SavedStateHandle(mapOf(NAVIGATION_KEY to longArrayOf(HOME_BOARD_ID, 2)))
        val dao = FakeBoardDao().apply { insertGate = CompletableDeferred() }

        startViewModel(dao, savedState)

        assertEquals(listOf(HOME_BOARD_ID, 2L), savedState.get<LongArray>(NAVIGATION_KEY)?.toList())
        checkNotNull(dao.insertGate).complete(Unit)
    }

    @Test
    fun `a muted volume shows, and goes away once raised`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        volume.deviceIsMuted = true

        // Lu au moment de parler : « Ne pas déranger » ne se signale pas toujours.
        viewModel.tap("je")
        assertTrue(viewModel.state().isMuted)

        viewModel.onMutedAlertClick()
        assertFalse(viewModel.state().isMuted)
        assertFalse(viewModel.state().isVolumeLockedDialogOpen)
    }

    @Test
    fun `speaking the sentence and coming back to the app read the volume again`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onSpeakMessage()
        // Phrase vide : rien n'est dit, rien n'est relu.
        assertEquals(0, volume.refreshCount)
        viewModel.tap("je")
        assertEquals(1, volume.refreshCount)

        viewModel.onSpeakMessage()
        assertEquals(2, volume.refreshCount)
        viewModel.recoverSpeech()
        assertEquals(3, volume.refreshCount)
    }

    @Test
    fun `a volume that cannot be raised opens the dialog, which the sound coming back closes for good`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        volume.deviceIsMuted = true
        volume.canRaise = false
        volume.refresh()

        viewModel.onMutedAlertClick()
        assertTrue(viewModel.state().isVolumeLockedDialogOpen)

        // L'adulte coupe « Ne pas déranger » sans fermer la modale : elle part, et ne revient pas
        // quand le son est recoupé plus tard.
        volume.deviceIsMuted = false
        volume.refresh()
        assertFalse(viewModel.state().isVolumeLockedDialogOpen)
        volume.deviceIsMuted = true
        volume.refresh()
        assertTrue(viewModel.state().isMuted)
        assertFalse(viewModel.state().isVolumeLockedDialogOpen)
    }

    @Test
    fun `closing the volume dialog keeps the alert`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        volume.deviceIsMuted = true
        volume.canRaise = false
        viewModel.onMutedAlertClick()
        assertTrue(viewModel.state().isVolumeLockedDialogOpen)

        viewModel.onVolumeLockedDialogClose()

        assertFalse(viewModel.state().isVolumeLockedDialogOpen)
        assertTrue(viewModel.state().isMuted)
    }

    @Test
    fun `the volume watch is released with the view model`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        ViewModelStore().apply { put("board", viewModel) }.clear()

        assertTrue(volume.isReleased)
    }

    private fun BoardViewModel.cellNamed(label: String): Cell = checkNotNull(state().board).grid.flatten().filterNotNull().first { it.label == label }

    // Deux écrans : l'accueil (1, standard) et « grandes cases » (13, et son dossier 14, à la taille de ses
    // dossiers), plus l'accueil moyen (7) caché, comme sur un appareil d'avant les écrans.
    private val screenBoards = boards.map { if (it.id == HOME_BOARD_ID) it.copy(screenPosition = 0) else it } + listOf(
        BoardEntity(id = BoardSize.LARGE_CELLS.homeBoardId, name = "large", rowCount = 1, columnCount = 2, screenPosition = 1),
        BoardEntity(id = 14, name = "large food", rowCount = 2, columnCount = 3),
        BoardEntity(id = BoardSize.MEDIUM.homeBoardId, name = "medium", rowCount = 1, columnCount = 1),
    )
    private val screenCells = cells + listOf(
        CellEntity(id = 20, boardId = BoardSize.LARGE_CELLS.homeBoardId, row = 0, column = 0, label = "food", linkedBoardId = 14, pictogramId = null, category = null),
        CellEntity(id = 21, boardId = BoardSize.LARGE_CELLS.homeBoardId, row = 0, column = 1, label = "ai", linkedBoardId = null, category = "VERB", pictogramId = 80),
    )

    @Test
    fun `the tabs come with the board, in their order`() = runTest(dispatcher) {
        val viewModel = startViewModel(FakeBoardDao(screenBoards, screenCells))

        val board = checkNotNull(viewModel.state().board)
        assertEquals(listOf(HOME_BOARD_ID, BoardSize.LARGE_CELLS.homeBoardId), board.screens.map { it.id })
        assertEquals(listOf(BoardSize.STANDARD, BoardSize.LARGE_CELLS), board.screens.map { it.size })
        assertEquals(HOME_BOARD_ID, board.rootId)
    }

    /** Jamais une grille sans ses onglets : elle glisserait sous le doigt quand ils arrivent. */
    @Test
    fun `every shown board comes with its tabs, from the first one`() = runTest(dispatcher) {
        val viewModel = BoardViewModel(
            BoardRepository(FakeBoardDao(screenBoards, screenCells), preferences, context).also { it.fileDispatcher = dispatcher },
            speaker, volume, arasaac, pictogramStore, photos, conjugations, onlineQuestions, SavedStateHandle(),
        )
        val shown = mutableListOf<DisplayedBoard>()
        backgroundScope.launch { viewModel.uiState.collect { state -> state.board?.let(shown::add) } }

        viewModel.tap("A")
        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)

        assertTrue(shown.isNotEmpty())
        assertTrue(shown.all { it.screens.map(Screen::id) == listOf(HOME_BOARD_ID, BoardSize.LARGE_CELLS.homeBoardId) })
    }

    /** La page ouverte sur l'écran lui-même : la pile ne change pas, c'est le choix de l'onglet qui la ferme. */
    @Test
    fun `choosing the tab of the shown screen closes the forms of a verb`() = runTest(dispatcher) {
        val viewModel = startViewModel(FakeBoardDao(screenBoards, screenCells))
        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)
        viewModel.onCellLongClick(viewModel.cell("ai"))
        assertNotNull(viewModel.state().verbForms)

        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)

        assertNull(viewModel.state().verbForms)
        assertEquals(BoardSize.LARGE_CELLS.homeBoardId, viewModel.state().board?.id)
    }

    @Test
    fun `choosing a tab opens that screen at its root, keeping the sentence`() = runTest(dispatcher) {
        val viewModel = startViewModel(FakeBoardDao(screenBoards, screenCells))
        viewModel.tap("je")
        viewModel.tap("A")

        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)

        assertEquals(BoardSize.LARGE_CELLS.homeBoardId, viewModel.state().board?.id)
        assertEquals(false, viewModel.state().board?.canGoBack)
        assertEquals(BoardSize.LARGE_CELLS, viewModel.state().boardSize)
        assertEquals(listOf("je"), viewModel.messageTexts())
    }

    /** Depuis un dossier de l'écran, son onglet reste marqué, et « Accueil » ramène à cet écran. */
    @Test
    fun `inside a folder the tab of its screen stays marked and home returns to that screen`() = runTest(dispatcher) {
        val viewModel = startViewModel(FakeBoardDao(screenBoards, screenCells))
        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)
        viewModel.tap("food")

        assertEquals(14L, viewModel.state().board?.id)
        assertEquals(BoardSize.LARGE_CELLS.homeBoardId, viewModel.state().board?.rootId)
        viewModel.onHome()
        assertEquals(BoardSize.LARGE_CELLS.homeBoardId, viewModel.state().board?.id)
    }

    /** Le premier onglet s'ouvre au lancement : le rang décide, pas l'id. */
    @Test
    fun `the first screen by position opens at launch`() = runTest(dispatcher) {
        val reordered = screenBoards.map {
            when (it.id) {
                HOME_BOARD_ID -> it.copy(screenPosition = 4)
                BoardSize.LARGE_CELLS.homeBoardId -> it.copy(screenPosition = 2)
                else -> it
            }
        }

        val viewModel = startViewModel(FakeBoardDao(reordered, screenCells))

        assertEquals(BoardSize.LARGE_CELLS.homeBoardId, viewModel.state().board?.id)
    }

    @Test
    fun `a stack saved on another screen survives the process death`() = runTest(dispatcher) {
        val savedState = SavedStateHandle(mapOf(NAVIGATION_KEY to longArrayOf(BoardSize.LARGE_CELLS.homeBoardId, 14)))

        val restored = startViewModel(FakeBoardDao(screenBoards, screenCells), savedState = savedState)

        assertEquals(14L, restored.state().board?.id)
        assertEquals(BoardSize.LARGE_CELLS, restored.state().boardSize)
    }

    /** L'accueil moyen n'est pas un écran : une pile qui part de lui ne se garde pas. */
    @Test
    fun `a saved stack that does not start at a screen is dropped`() = runTest(dispatcher) {
        val savedState = SavedStateHandle(mapOf(NAVIGATION_KEY to longArrayOf(BoardSize.MEDIUM.homeBoardId)))

        val restored = startViewModel(FakeBoardDao(screenBoards, screenCells), savedState = savedState)

        assertEquals(HOME_BOARD_ID, restored.state().board?.id)
    }

    /** Supprimé dans les Réglages pendant qu'il est affiché, même depuis un de ses dossiers : le premier écran revient. */
    @Test
    fun `a shown screen deleted in the settings gives way to the first screen`() = runTest(dispatcher) {
        val dao = FakeBoardDao(screenBoards, screenCells)
        val viewModel = startViewModel(dao)
        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)
        viewModel.tap("food")

        dao.deleteScreen(FIRST_PROFILE_ID, BoardSize.LARGE_CELLS.homeBoardId)

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertEquals(listOf(HOME_BOARD_ID), viewModel.state().board?.screens?.map { it.id })
    }

    /** Dans un dossier de l'écran (pile [13, 14]) : la taille vient de la racine, pas de la grille ouverte. */
    @Test
    fun `a folder created in a large cells screen takes their folder size`() = runTest(dispatcher) {
        val dao = FakeBoardDao(screenBoards, screenCells)
        val viewModel = startViewModel(dao)
        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)
        viewModel.tap("food")
        assertEquals(14L, viewModel.state().board?.id)
        viewModel.startEditingAsCaregiver()

        viewModel.onEmptySlotClick(1, 2)
        viewModel.onEditorSave(CellContent("Animaux", null, null, null, null), asFolder = true)

        val folder = dao.boards.value.single { it.name == "Animaux" }
        assertEquals(BoardSize.LARGE_CELLS.folderRowCount to BoardSize.LARGE_CELLS.folderColumnCount, folder.rowCount to folder.columnCount)
        assertNull(folder.screenPosition)
    }

    /** Dans « large food » (14), au premier emplacement libre : un éditeur de nouvelle case. */
    private fun TestScope.editorInLargeFood(dao: FakeBoardDao): BoardViewModel = startViewModel(dao).also { viewModel ->
        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)
        viewModel.tap("food")
        viewModel.startEditingAsCaregiver()
        viewModel.onEmptySlotClick(0, 0)
    }

    @Test
    fun `an existing folder chosen in a new cell editor is opened, not copied`() = runTest(dispatcher) {
        val dao = FakeBoardDao(screenBoards, screenCells)
        val viewModel = editorInLargeFood(dao)
        val boardCount = dao.boards.value.size

        val choices = checkNotNull(viewModel.state().editor).folderChoices
        assertEquals(listOf(2L, 3L), choices.map { it.boardId })
        assertTrue(choices.all { it.isOtherSize })
        viewModel.onFolderChosen(choices.first())
        viewModel.onEditorSave(CellContent("second", null, null, null, null), asFolder = true)

        assertNull(viewModel.state().editor)
        assertEquals(2L, viewModel.state().board?.grid?.get(0)?.get(0)?.linkedBoardId)
        assertEquals(boardCount, dao.boards.value.size)
    }

    @Test
    fun `back to a new folder, the save creates one`() = runTest(dispatcher) {
        val dao = FakeBoardDao(screenBoards, screenCells)
        val viewModel = editorInLargeFood(dao)
        val boardCount = dao.boards.value.size
        val existing = checkNotNull(viewModel.state().editor).folderChoices.first()
        viewModel.onFolderChosen(existing)

        viewModel.onFolderChosen(null)
        viewModel.onEditorSave(CellContent("Animaux", null, null, null, null), asFolder = true)

        val linked = checkNotNull(viewModel.state().board?.grid?.get(0)?.get(0)?.linkedBoardId)
        assertEquals("Animaux", dao.boards.value.single { it.id == linked }.name)
        assertEquals(boardCount + 1, dao.boards.value.size)
        assertEquals(existing.name, dao.boards.value.single { it.id == existing.boardId }.name)
    }

    @Test
    fun `a folder list that cannot be read leaves the editor making a new folder`() = runTest(dispatcher) {
        val dao = FakeBoardDao(screenBoards, screenCells)
        dao.folderChoicesGate = CompletableDeferred<Unit>().apply { completeExceptionally(SQLiteException("disk I/O error")) }
        val viewModel = editorInLargeFood(dao)
        val boardCount = dao.boards.value.size

        assertTrue(checkNotNull(viewModel.state().editor).folderChoices.isEmpty())
        viewModel.onEditorSave(CellContent("Animaux", null, null, null, null), asFolder = true)

        assertNull(viewModel.state().editor)
        assertEquals(boardCount + 1, dao.boards.value.size)
    }

    @Test
    fun `choosing a folder forgets the pictogram chosen before, so it is not put back over the folder's`() = runTest(dispatcher) {
        val viewModel = editorInLargeFood(FakeBoardDao(screenBoards, screenCells))
        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")
        viewModel.onSearchPick(20)

        viewModel.onFolderChosen(checkNotNull(viewModel.state().editor).folderChoices.first())

        assertNull(viewModel.state().editor?.chosenPictogram)
        assertEquals(2L, viewModel.state().editor?.chosenFolder?.boardId)
    }

    @Test
    fun `choosing a folder gives up the photo imported before`() = runTest(dispatcher) {
        val viewModel = editorInLargeFood(FakeBoardDao(screenBoards, screenCells))
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)

        viewModel.onFolderChosen(checkNotNull(viewModel.state().editor).folderChoices.first())

        assertEquals(listOf("photo1.jpg"), photos.deleted)
        assertNull(viewModel.state().editor?.chosenPhoto)
    }

    @Test
    fun `a folder that can no longer be opened from here makes the save fail as a changed grid`() = runTest(dispatcher) {
        val dao = FakeBoardDao(screenBoards, screenCells)
        val viewModel = editorInLargeFood(dao)
        viewModel.onFolderChosen(checkNotNull(viewModel.state().editor).folderChoices.first())
        dao.boards.value = dao.boards.value.map { if (it.id == 2L) it.copy(screenPosition = 2) else it }

        viewModel.onEditorSave(CellContent("second", null, null, null, null), asFolder = true)

        assertEquals(EditFailure.SlotTakenOrCellGone, viewModel.state().editor?.failure)
    }

    @Test
    fun `a folder cell says whether another cell opens its folder too`() = runTest(dispatcher) {
        val dao = FakeBoardDao(screenBoards, screenCells)
        val viewModel = startViewModel(dao)
        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)
        viewModel.startEditingAsCaregiver()
        viewModel.tap("food")
        viewModel.onEditFolder()
        assertFalse(checkNotNull(viewModel.state().editor).isSharedFolder)
        viewModel.onEditorClose()
        viewModel.onBack()

        dao.cells.value += CellEntity(id = 30, boardId = 2, row = 0, column = 1, label = "food", linkedBoardId = 14, pictogramId = null, category = null)
        viewModel.tap("food")
        viewModel.onEditFolder()

        assertTrue(checkNotNull(viewModel.state().editor).isSharedFolder)
    }

    @Test
    fun `a folder list read after its editor gave way to another never lands in it`() = runTest(dispatcher) {
        val dao = FakeBoardDao(screenBoards, screenCells)
        val viewModel = editorInLargeFood(dao)
        viewModel.onFolderChosen(checkNotNull(viewModel.state().editor).folderChoices.first())
        viewModel.onEditorSave(CellContent("second", null, null, null, null), asFolder = true)
        dao.folderChoicesGate = CompletableDeferred()
        viewModel.onEmptySlotClick(0, 1)
        viewModel.onEditorClose()

        viewModel.tap("second")
        viewModel.onEditFolder()
        checkNotNull(dao.folderChoicesGate).complete(Unit)
        advanceUntilIdle()

        assertTrue(checkNotNull(viewModel.state().editor).folderChoices.isEmpty())
    }

    @Test
    fun `a folder list read during a save never leaves the editor stuck writing`() = runTest(dispatcher) {
        val dao = FakeBoardDao(screenBoards, screenCells)
        dao.folderChoicesGate = CompletableDeferred()
        val viewModel = editorInLargeFood(dao)
        dao.insertGate = CompletableDeferred()
        viewModel.onEditorSave(CellContent("Animaux", null, null, null, null), asFolder = false)

        checkNotNull(dao.folderChoicesGate).complete(Unit)
        checkNotNull(dao.insertGate).complete(Unit)
        advanceUntilIdle()

        assertNull(viewModel.state().editor)
    }

    private fun BoardViewModel.labelAt(row: Int, column: Int) = checkNotNull(state().board).grid[row][column]?.label

    @Test
    fun `a cell moved in edit mode swaps places with the one it lands on`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()

        // De (1, 0) vers (0, 1) : une ligne ou une colonne inversée en chemin se verrait.
        viewModel.onCellMoved(viewModel.cell("A"), 0, 1)

        assertEquals("A", viewModel.labelAt(0, 1))
        assertEquals("veux", viewModel.labelAt(1, 0))
        assertEquals("je", viewModel.labelAt(0, 0))
        assertFalse(viewModel.state().hasMoveFailed)
    }

    /** Hors édition, rien ne bouge : l'enfant ne déplace jamais une case (invariant 3). */
    @Test
    fun `outside the edit mode a move changes nothing`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        val before = dao.cells.value

        viewModel.onCellMoved(viewModel.cell("je"), 1, 1)

        assertEquals(before, dao.cells.value)
    }

    /** Revenir des Réglages en pleine édition n'efface pas l'échec ; quitter la grille, si. */
    @Test
    fun `a move failure stays through the settings and goes with the board`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        dao.cellPositionFailure = SQLiteException("disk full")
        viewModel.onCellMoved(viewModel.cell("je"), 1, 1)
        assertTrue(viewModel.state().hasMoveFailed)

        viewModel.startEditingAsCaregiver()
        assertTrue(viewModel.state().hasMoveFailed)

        viewModel.onCellClick(viewModel.cell("A"))
        assertFalse(viewModel.state().hasMoveFailed)
    }

    /** Un second geste parti avant que la première case soit relue : ignoré, sans échec affiché. */
    @Test
    fun `a second move while the first is written is ignored`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        val je = viewModel.cell("je")
        val slowWrite = CompletableDeferred<Unit>()
        dao.cellPositionGate = slowWrite

        viewModel.onCellMoved(je, 1, 1)
        viewModel.onCellMoved(je, 0, 1)
        slowWrite.complete(Unit)

        assertEquals("je", viewModel.labelAt(1, 1))
        assertEquals("veux", viewModel.labelAt(0, 1))
        assertFalse(viewModel.state().hasMoveFailed)
    }

    /** Terminée pendant l'écriture qui échoue : l'édition suivante ne s'ouvre pas sur un échec. */
    @Test
    fun `a move that fails after the edit mode ended is not said in the next one`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        val slowWrite = CompletableDeferred<Unit>()
        dao.cellPositionGate = slowWrite
        dao.cellPositionFailure = SQLiteException("disk full")

        viewModel.onCellMoved(viewModel.cell("je"), 1, 1)
        viewModel.onStopEditing()
        viewModel.startEditingAsCaregiver()
        // L'échec arrive dans une autre édition que celle qui a lancé le geste.
        slowWrite.complete(Unit)

        assertFalse(viewModel.state().hasMoveFailed)
    }

    @Test
    fun `a move that cannot be written is said, until the next move or the end of the edit mode`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        dao.cellPositionFailure = SQLiteException("disk full")

        viewModel.onCellMoved(viewModel.cell("je"), 1, 1)

        assertTrue(viewModel.state().hasMoveFailed)
        assertEquals("je", viewModel.labelAt(0, 0))
        dao.cellPositionFailure = null
        viewModel.onCellMoved(viewModel.cell("veux"), 1, 1)
        assertFalse(viewModel.state().hasMoveFailed)
        assertEquals("veux", viewModel.labelAt(1, 1))

        dao.cellPositionFailure = SQLiteException("disk full")
        viewModel.onCellMoved(viewModel.cell("je"), 0, 1)
        assertTrue(viewModel.state().hasMoveFailed)
        viewModel.onStopEditing()
        assertFalse(viewModel.state().hasMoveFailed)
    }

    @Test
    fun `the settings close when the edit mode starts`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        assertFalse(viewModel.state().isSettingsOpen)

        viewModel.openSettingsAsCaregiver()
        assertTrue(viewModel.state().isSettingsOpen)
        viewModel.onCloseSettings()
        assertFalse(viewModel.state().isSettingsOpen)

        viewModel.openSettingsAsCaregiver()
        // Sinon la grille à modifier resterait cachée sous les Réglages.
        viewModel.startEditingAsCaregiver()
        assertFalse(viewModel.state().isSettingsOpen)
        assertTrue(viewModel.state().isEditing)
    }

    /** Chaque ouverture repart de l'accueil des Réglages, et une page ne se choisit pas Réglages fermés. */
    @Test
    fun `the settings always open on their home page`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onSettingsPageChosen(SettingsPage.Caregivers)
        assertNull(viewModel.state().settingsPage)

        viewModel.openSettingsAsCaregiver()
        viewModel.onSettingsPageChosen(SettingsPage.Caregivers)
        assertEquals(SettingsPage.Caregivers, viewModel.state().settingsPage)
        viewModel.onCloseSettings()
        viewModel.openSettingsAsCaregiver()

        assertEquals(SettingsPage.Home, viewModel.state().settingsPage)
    }

    /** Une sous-page laissée ouverte ne revient pas : l'édition ferme les Réglages, l'entrée Réglages rouvre l'accueil. */
    @Test
    fun `editing closes the settings and the gear reopens their home`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openSettingsAsCaregiver()
        viewModel.onSettingsPageChosen(SettingsPage.Profiles)

        viewModel.startEditingAsCaregiver()
        assertNull(viewModel.state().settingsPage)
        assertTrue(viewModel.onSettingsRequested())

        assertEquals(SettingsPage.Home, viewModel.state().settingsPage)
    }

    @Test
    fun `the gear opens the settings at once only in the caregiver mode`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        assertFalse(viewModel.onSettingsRequested())
        assertFalse(viewModel.state().isSettingsOpen)

        viewModel.onCaregiverSignedIn(SIGNED_IN_CAREGIVER_ID)
        assertTrue(viewModel.onSettingsRequested())
        assertTrue(viewModel.state().isSettingsOpen)
    }

    @Test
    fun `outside the caregiver mode, the edit mode does not start`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onStartEditing()

        assertFalse(viewModel.state().isEditing)
    }

    @Test
    fun `the caregiver mode remembers who opened it and stays after the edit ends`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        assertFalse(viewModel.state().isCaregiverMode)

        viewModel.onCaregiverSignedIn(SIGNED_IN_CAREGIVER_ID)
        assertEquals(CaregiverSession(SIGNED_IN_CAREGIVER_ID), viewModel.state().caregiverSession)
        viewModel.onStartEditing()
        viewModel.onStopEditing()

        assertFalse(viewModel.state().isEditing)
        assertTrue(viewModel.state().isCaregiverMode)
        // Par le calcul, sans accompagnant : une séance sans prénom.
        viewModel.onCaregiverSignedIn(caregiverId = null)
        assertEquals(CaregiverSession(caregiverId = null), viewModel.state().caregiverSession)
    }

    /** Decisions taken after the screen is left (share sheet, gate) read the source, not the screen state. */
    @Test
    fun `the mode is read from its source`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onCaregiverSignedIn(SIGNED_IN_CAREGIVER_ID)
        assertTrue(viewModel.isCaregiverModeNow)
        viewModel.onCaregiverSignedOut()
        assertFalse(viewModel.isCaregiverModeNow)
    }

    @Test
    fun `signing out ends the edit and closes the settings`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openSettingsAsCaregiver()

        viewModel.onCaregiverSignedOut()

        assertFalse(viewModel.state().isSettingsOpen)
        assertFalse(viewModel.state().isCaregiverMode)
        viewModel.startEditingAsCaregiver()
        viewModel.onCaregiverSignedOut()
        assertFalse(viewModel.state().isEditing)
        assertFalse(viewModel.state().isCaregiverMode)
    }

    /** Écran éteint, autre appli, Bureau : la tablette rendue à l'enfant n'est jamais en mode accompagnant. */
    @Test
    fun `a real departure ends the caregiver mode with its edit and settings`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        assertTrue(viewModel.onSettingsRequested())

        viewModel.onAdultLeft()

        assertFalse(viewModel.state().isEditing)
        assertFalse(viewModel.state().isSettingsOpen)
        assertNull(viewModel.state().caregiverSession)
    }

    @Test
    fun `neither the settings nor the caregiver mode reopen after the process died`() = runTest(dispatcher) {
        val savedState = SavedStateHandle()
        val first = startViewModel(savedState = savedState)
        first.openSettingsAsCaregiver()

        val second = startViewModel(savedState = first.dieAndKeep(savedState), voice = FakeSpeaker())

        assertFalse(second.state().isSettingsOpen)
        assertFalse(second.state().isCaregiverMode)
    }

    @Test
    fun `the overlay permission is awaited only just after the request, never after a failure`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onOverlayPermissionRequested()
        nowMs += OVERLAY_PAGE_START_WINDOW_MS
        assertTrue(viewModel.isAwaitingOverlayPermission)

        nowMs += 1

        assertFalse(viewModel.isAwaitingOverlayPermission)

        viewModel.onOverlayPermissionRequested()
        viewModel.onOverlayPermissionRequestFailed()

        assertFalse(viewModel.isAwaitingOverlayPermission)
    }

    @Test
    fun `coming back late from the overlay permission page ends the caregiver mode, in time keeps it`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openSettingsAsCaregiver()
        viewModel.onOverlayPermissionRequested()
        nowMs += PHOTO_REQUEST_TIMEOUT_MS

        viewModel.onReturnToForeground()

        assertTrue(viewModel.state().isCaregiverMode)
        assertTrue(viewModel.state().isSettingsOpen)

        viewModel.onOverlayPermissionRequested()
        nowMs += PHOTO_REQUEST_TIMEOUT_MS + 1
        viewModel.onReturnToForeground()

        assertFalse(viewModel.state().isCaregiverMode)
        assertFalse(viewModel.state().isSettingsOpen)
    }

    @Test
    fun `a return long after an overlay request already answered keeps the caregiver mode`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openSettingsAsCaregiver()
        viewModel.onOverlayPermissionRequested()
        viewModel.onReturnToForeground()
        nowMs += PHOTO_REQUEST_TIMEOUT_MS + 1

        viewModel.onReturnToForeground()

        assertTrue(viewModel.state().isCaregiverMode)
        assertTrue(viewModel.state().isSettingsOpen)
    }

    /** The page never opened (pinned): a photo taken minutes later must not come back "too late". */
    @Test
    fun `a stop after the window drops an unanswered overlay request`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openSettingsAsCaregiver()
        viewModel.onOverlayPermissionRequested()
        nowMs += OVERLAY_PAGE_START_WINDOW_MS + 1

        assertFalse(viewModel.onStopped())
        nowMs += PHOTO_REQUEST_TIMEOUT_MS + 1
        viewModel.onReturnToForeground()

        assertTrue(viewModel.state().isCaregiverMode)
        assertTrue(viewModel.state().isSettingsOpen)
    }

    @Test
    fun `a stop within the window keeps the overlay request`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openSettingsAsCaregiver()
        viewModel.onOverlayPermissionRequested()
        nowMs += OVERLAY_PAGE_START_WINDOW_MS

        assertTrue(viewModel.onStopped())
        assertTrue(viewModel.isAwaitingOverlayPermission)
    }

    @Test
    fun `an emptied app list closes the apps page`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onAppsClick()

        viewModel.onNoApps()

        assertFalse(viewModel.state().isAppsPageOpen)
    }

    @Test
    fun `the apps entry opens the page in place of the forms, and a second tap leaves it open`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))

        viewModel.onAppsClick()

        assertTrue(viewModel.state().isAppsPageOpen)
        assertNull(viewModel.state().verbForms)

        viewModel.onAppsClick()

        assertTrue(viewModel.state().isAppsPageOpen)
        assertEquals(3L, viewModel.state().board?.id)
    }

    @Test
    fun `the apps entry closes the keyboard, and the keyboard opened over the page closes it`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()

        viewModel.onAppsClick()

        assertFalse(viewModel.state().isKeyboardOpen)
        assertTrue(viewModel.state().isAppsPageOpen)

        viewModel.onKeyboardClick()

        assertTrue(viewModel.state().isKeyboardOpen)
        assertFalse(viewModel.state().isAppsPageOpen)
    }

    @Test
    fun `back closes the apps page first, even on the home board, without leaving the folder`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onAppsClick()
        // Sur l'accueil, le retour doit rester dans l'appli pour fermer la page.
        assertTrue(viewModel.state().canGoBack)
        viewModel.onBack()
        assertFalse(viewModel.state().isAppsPageOpen)
        viewModel.openVerbBoard()
        viewModel.onAppsClick()

        viewModel.onBack()

        assertFalse(viewModel.state().isAppsPageOpen)
        assertEquals(3L, viewModel.state().board?.id)
    }

    @Test
    fun `home, a tab or the start of editing close the apps page`() = runTest(dispatcher) {
        val viewModel = startViewModel(FakeBoardDao(screenBoards, screenCells))
        val closings: List<() -> Unit> = listOf(
            { viewModel.onHome() },
            { viewModel.onScreenChosen(HOME_BOARD_ID) },
            { viewModel.startEditingAsCaregiver() },
        )
        for ((index, closing) in closings.withIndex()) {
            viewModel.onAppsClick()
            assertTrue("closing $index", viewModel.state().isAppsPageOpen)

            closing()

            assertFalse("closing $index", viewModel.state().isAppsPageOpen)
        }
    }

    @Test
    fun `an app launching closes the apps page`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onAppsClick()

        viewModel.onAppLaunching()

        assertFalse(viewModel.state().isAppsPageOpen)
    }

    @Test
    fun `the apps entry opens nothing while editing`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()

        viewModel.onAppsClick()

        assertFalse(viewModel.state().isAppsPageOpen)
    }

    @Test
    fun `a long press started just before the apps page opened does nothing`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()
        viewModel.onAppsClick()

        viewModel.onCellLongClick(viewModel.cell("ai"))

        assertNull(viewModel.state().verbForms)
        assertEquals(emptyList<String>(), speaker.spoken)
        assertTrue(viewModel.state().isAppsPageOpen)
    }

    @Test
    fun `while editing a word opens the editor, a folder opens, nothing speaks`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()

        viewModel.tap("je")
        assertEquals(EditTarget.ExistingCell(HOME_BOARD_ID, viewModel.cellNamed("je")), viewModel.state().editor?.target)
        viewModel.onEditorClose()
        viewModel.tap("A")

        assertEquals(emptyList<String>(), speaker.spoken)
        assertEquals(emptyList<String>(), viewModel.messageTexts())
        assertEquals(2L, viewModel.state().board?.id)
        assertNull(viewModel.state().editor)
    }

    @Test
    fun `an empty slot opens a new cell editor only while editing`() = runTest(dispatcher) {
        val dao = FakeBoardDao(listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 2, columnCount = 3)), emptyList())
        val viewModel = startViewModel(dao)

        viewModel.onEmptySlotClick(1, 2)
        assertNull(viewModel.state().editor)

        viewModel.startEditingAsCaregiver()
        viewModel.onEmptySlotClick(1, 2)
        viewModel.onEditorSave(CellContent("eau", null, WordCategory.NOUN, null, null), asFolder = false)

        assertNull(viewModel.state().editor)
        val word = viewModel.state().board?.grid?.get(1)?.get(2)
        assertEquals("eau", word?.label)
        assertNull(word?.linkedBoardId)

        viewModel.onEmptySlotClick(0, 0)
        viewModel.onEditorSave(CellContent("Animaux", null, null, null, null), asFolder = true)
        val folder = checkNotNull(viewModel.state().board?.grid?.get(0)?.get(0))
        assertEquals("Animaux", dao.boards.value.single { it.id == folder.linkedBoardId }.name)
    }

    @Test
    fun `a double tap on save writes once`() = runTest(dispatcher) {
        val dao = FakeBoardDao(listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 2, columnCount = 3)), emptyList())
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.onEmptySlotClick(0, 0)
        dao.insertGate = CompletableDeferred()

        viewModel.onEditorSave(CellContent("eau", null, null, null, null), asFolder = false)
        viewModel.onEditorSave(CellContent("eau", null, null, null, null), asFolder = false)
        // Fermer pendant l'écriture ne la perd pas de vue.
        viewModel.onEditorClose()
        assertTrue(viewModel.state().editor?.isWriting == true)
        checkNotNull(dao.insertGate).complete(Unit)

        assertEquals(1, dao.cells.value.size)
        assertNull(viewModel.state().editor)
    }

    @Test
    fun `editing an existing cell changes it in place, deleting a folder removes its board`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.tap("veux")
        // Une case existante garde son type, quoi que dise asFolder.
        viewModel.onEditorSave(CellContent("voudrais", null, WordCategory.VERB, null, null), asFolder = true)
        assertEquals("voudrais", viewModel.state().board?.grid?.get(0)?.get(1)?.label)
        assertNull(viewModel.state().board?.grid?.get(0)?.get(1)?.linkedBoardId)

        viewModel.tap("A")
        viewModel.tap("B")
        viewModel.onEditFolder()
        viewModel.onEditorDelete()

        // B (grille 3, ouverte) part avec sa case : on revient dans A (grille 2, porteuse de la case), qui reste.
        assertFalse(dao.boards.value.any { it.id == 3L })
        assertFalse(dao.cells.value.any { it.id == 5L })
        assertEquals(2L, viewModel.state().board?.id)
        assertNull(viewModel.state().editor)
    }

    @Test
    fun `a cell deleted meanwhile makes the save fail visibly`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.tap("veux")
        dao.cells.value = dao.cells.value.filterNot { it.label == "veux" }

        viewModel.onEditorSave(CellContent("voudrais", null, null, null, null), asFolder = false)

        assertEquals(EditFailure.SlotTakenOrCellGone, viewModel.state().editor?.failure)
    }

    @Test
    fun `a write that fails keeps the editor open with the failure`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        // (1, 1) est déjà pris (« lost ») : un « + » affiché avant que la grille ne soit relue.
        viewModel.onEmptySlotClick(1, 1)
        viewModel.onEditorSave(CellContent("y", null, null, null, null), asFolder = false)

        assertEquals(EditFailure.SlotTakenOrCellGone, viewModel.state().editor?.failure)
        assertEquals("lost", viewModel.state().board?.grid?.get(1)?.get(1)?.label)
        assertFalse(viewModel.state().editor?.isWriting == true)
    }

    @Test
    fun `a write finishing after the editor was left touches no other editor`() = runTest(dispatcher) {
        val dao = FakeBoardDao(listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 2, columnCount = 3)), emptyList())
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        dao.insertGate = CompletableDeferred()
        viewModel.onEmptySlotClick(0, 0)
        viewModel.onEditorSave(CellContent("lent", null, null, null, null), asFolder = false)

        viewModel.onStopEditing()
        viewModel.startEditingAsCaregiver()
        viewModel.onEmptySlotClick(1, 1)
        checkNotNull(dao.insertGate).complete(Unit)

        assertEquals(EditTarget.NewCell(HOME_BOARD_ID, 1, 1), viewModel.state().editor?.target)
    }

    @Test
    fun `stopping the edit closes everything, and starting it silences the voice`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        assertEquals(1, speaker.stopCount)
        assertTrue(viewModel.state().isEditing)
        viewModel.tap("je")

        viewModel.onStopEditing()

        assertFalse(viewModel.state().isEditing)
        assertNull(viewModel.state().editor)
    }

    @Test
    fun `neither the edit mode nor the editor come back after the process death`() = runTest(dispatcher) {
        val savedState = SavedStateHandle()
        val first = startViewModel(savedState = savedState)
        first.startEditingAsCaregiver()
        first.tap("je")

        val second = startViewModel(savedState = first.dieAndKeep(savedState), voice = FakeSpeaker())

        assertFalse(second.state().isEditing)
        assertNull(second.state().editor)
    }

    @Test
    fun `a folder tapped in edit mode opens and stays in edit mode`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()

        viewModel.tap("A")

        assertEquals(2L, viewModel.state().board?.id)
        assertTrue(viewModel.state().isEditing)
        assertNull(viewModel.state().editor)
    }

    @Test
    fun `the open folder is edited from inside, through its cell in the board above`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        viewModel.tap("A")

        viewModel.onEditFolder()

        val target = viewModel.state().editor?.target as EditTarget.ExistingCell
        assertEquals(HOME_BOARD_ID, target.boardId)
        assertEquals(3L, target.cell.id)
        viewModel.onEditorSave(CellContent("Animaux", null, null, null, null), asFolder = true)
        assertEquals(2L, viewModel.state().board?.id)
        assertEquals("Animaux", viewModel.state().board?.name)
    }

    @Test
    fun `a folder whose board is lost comes back to its cell in the editor, to be deleted`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()

        viewModel.tap("lost")

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertEquals(4L, (viewModel.state().editor?.target as EditTarget.ExistingCell).cell.id)
        viewModel.onEditorDelete()
        assertFalse(dao.cells.value.any { it.id == 4L })
    }

    @Test
    fun `the folder editor stays closed when the adult leaves the folder or the edit, or opens the settings, during the read`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.tap("A")

        dao.areReadsHeld.value = true
        viewModel.onEditFolder()
        viewModel.onBack()
        dao.areReadsHeld.value = false
        assertNull(viewModel.state().editor)

        viewModel.tap("A")
        dao.areReadsHeld.value = true
        viewModel.onEditFolder()
        viewModel.onStopEditing()
        dao.areReadsHeld.value = false
        assertNull(viewModel.state().editor)

        viewModel.startEditingAsCaregiver()
        dao.areReadsHeld.value = true
        viewModel.onEditFolder()
        viewModel.openSettingsAsCaregiver()
        dao.areReadsHeld.value = false
        assertNull(viewModel.state().editor)
    }

    @Test
    fun `a screen has no folder to edit, and outside edit mode nothing opens`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        viewModel.onEditFolder()
        assertNull(viewModel.state().editor)

        viewModel.onStopEditing()
        viewModel.tap("A")
        viewModel.onEditFolder()
        assertNull(viewModel.state().editor)
    }

    @Test
    fun `a storage failure keeps the editor open with its own message`() = runTest(dispatcher) {
        filesDirectory = kotlin.io.path.createTempDirectory("papotons").toFile()
        File(filesDirectory, "corrupted-databases/000001-x").mkdirs()
        File(filesDirectory, "corrupted-databases.edited/occupied").mkdirs()
        val dao = FakeBoardDao(listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 2, columnCount = 3)), emptyList())
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.onEmptySlotClick(0, 0)

        viewModel.onEditorSave(CellContent("eau", null, null, null, null), asFolder = false)

        assertEquals(EditFailure.Storage, viewModel.state().editor?.failure)
        assertFalse(viewModel.state().editor?.isWriting == true)
        assertEquals(emptyList<CellEntity>(), dao.cells.value)
        filesDirectory.deleteRecursively()
    }

    @Test
    fun `a pictogram picked in the search is kept on the device only when the cell is saved`() = runTest(dispatcher) {
        val dao = FakeBoardDao(listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 2, columnCount = 3)), emptyList())
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.onEmptySlotClick(0, 0)

        viewModel.onSearchOpen("pomme")
        // Ouvrir ne fait que préremplir : rien ne part avant « Chercher ».
        assertEquals(emptyList<String>(), arasaac.searches)
        assertEquals("pomme", viewModel.state().pictogramSearch?.query)
        viewModel.onSearch("pomme")
        assertEquals(listOf("pomme"), arasaac.searches)
        assertEquals(listOf(10L, 20L), viewModel.state().pictogramSearch?.results?.map { it.id })
        viewModel.onSearchPick(20)

        assertNull(viewModel.state().pictogramSearch)
        assertEquals(20L, viewModel.state().editor?.chosenPictogram?.id)
        assertTrue(pictogramStore.stored.isEmpty())

        viewModel.onEditorSave(CellContent("poire", 20, null, null, null), asFolder = false)

        assertEquals(setOf(20L), pictogramStore.stored.keys)
        assertEquals(20L, dao.cells.value.single().pictogramId)
    }

    @Test
    fun `a pictogram that cannot be kept stops the save before the database`() = runTest(dispatcher) {
        val dao = FakeBoardDao(listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 2, columnCount = 3)), emptyList())
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.onEmptySlotClick(0, 0)
        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")
        viewModel.onSearchPick(10)
        pictogramStore.canStore = false

        viewModel.onEditorSave(CellContent("pomme", 10, null, null, null), asFolder = false)

        assertEquals(EditFailure.Storage, viewModel.state().editor?.failure)
        assertEquals(emptyList<CellEntity>(), dao.cells.value)
        assertEquals(10L, viewModel.state().editor?.chosenPictogram?.id)

        // L'adulte réessaie une fois la place libérée : le choix n'a pas été perdu.
        pictogramStore.canStore = true
        viewModel.onEditorSave(CellContent("pomme", 10, null, null, null), asFolder = false)
        assertEquals(setOf(10L), pictogramStore.stored.keys)
        assertEquals(10L, dao.cells.value.single().pictogramId)
    }

    @Test
    fun `an offline search says so and can be retried`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        viewModel.tap("je")
        arasaac.isOffline = true

        viewModel.onSearchOpen("je")
        viewModel.onSearch("je")
        assertEquals(SearchStatus.Failed, viewModel.state().pictogramSearch?.status)

        arasaac.isOffline = false
        viewModel.onSearch("je")
        assertEquals(SearchStatus.Done, viewModel.state().pictogramSearch?.status)
    }

    @Test
    fun `an empty keyword is not sent and leaving the edit closes the search`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        viewModel.tap("je")

        viewModel.onSearchOpen(" ")
        viewModel.onSearch(" ")
        assertEquals(emptyList<String>(), arasaac.searches)
        assertEquals(SearchStatus.Idle, viewModel.state().pictogramSearch?.status)

        viewModel.onStopEditing()
        assertNull(viewModel.state().pictogramSearch)
    }

    private fun TestScope.editingEmptyHome(): Pair<BoardViewModel, FakeBoardDao> {
        val dao = FakeBoardDao(listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 2, columnCount = 3)), emptyList())
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.onEmptySlotClick(0, 0)
        return viewModel to dao
    }

    @Test
    fun `a picked pictogram given up in the editor is never kept`() = runTest(dispatcher) {
        val (viewModel, dao) = editingEmptyHome()
        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")
        viewModel.onSearchPick(20)

        // L'adulte retire le picto et enregistre sans : rien n'est gardé.
        viewModel.onEditorSave(CellContent("poire", null, null, null, null), asFolder = false)
        assertTrue(pictogramStore.stored.isEmpty())
        assertNull(dao.cells.value.single().pictogramId)

        // Un choix fait dans un éditeur fermé ne suit pas dans le suivant.
        viewModel.onEmptySlotClick(0, 1)
        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")
        viewModel.onSearchPick(10)
        viewModel.onEditorClose()
        viewModel.onEmptySlotClick(0, 2)
        viewModel.onEditorSave(CellContent("autre", 10, null, null, null), asFolder = false)
        assertTrue(pictogramStore.stored.isEmpty())
    }

    @Test
    fun `a thumbnail that fails stays grey and cannot be picked`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        arasaac.failingDownloads += 10L

        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")

        val results = checkNotNull(viewModel.state().pictogramSearch).results
        assertEquals(SearchStatus.Done, viewModel.state().pictogramSearch?.status)
        assertNull(results.single { it.id == 10L }.image)
        assertNotNull(results.single { it.id == 20L }.image)
        viewModel.onSearchPick(10)
        assertNull(viewModel.state().editor?.chosenPictogram)
        assertNotNull(viewModel.state().pictogramSearch)
    }

    @Test
    fun `a slow search replaced by a newer one never shows up`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        arasaac.resultsFor = { keyword -> if (keyword == "lent") listOf(PictogramResult(1, "lent")) else listOf(PictogramResult(2, "vite")) }
        arasaac.searchGates["lent"] = CompletableDeferred()

        viewModel.onSearchOpen("lent")
        viewModel.onSearch("lent")
        assertEquals(SearchStatus.Loading, viewModel.state().pictogramSearch?.status)
        viewModel.onSearch("vite")
        checkNotNull(arasaac.searchGates["lent"]).complete(Unit)

        assertEquals(listOf(2L), viewModel.state().pictogramSearch?.results?.map { it.id })
    }

    @Test
    fun `a search closed while loading leaves nothing behind`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        arasaac.searchGates["pomme"] = CompletableDeferred()
        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")

        viewModel.onSearchClose()
        checkNotNull(arasaac.searchGates["pomme"]).complete(Unit)

        assertNull(viewModel.state().pictogramSearch)
        // Annulée pour de bon (la connexion se ferme) : aucune vignette n'est partie après la fermeture.
        assertEquals(listOf("pomme"), arasaac.cancelledSearches)
        assertEquals(emptyList<Long>(), arasaac.downloads)
    }

    @Test
    fun `a replaced search failing late never hides the newer results`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        arasaac.resultsFor = { listOf(PictogramResult(2, "chien")) }
        arasaac.searchGates["chat"] = CompletableDeferred()
        arasaac.failingSearches += "chat"

        viewModel.onSearchOpen("chat")
        viewModel.onSearch("chat")
        viewModel.onSearch("chien")
        checkNotNull(arasaac.searchGates["chat"]).complete(Unit)

        assertEquals(SearchStatus.Done, viewModel.state().pictogramSearch?.status)
        assertEquals(listOf(2L), viewModel.state().pictogramSearch?.results?.map { it.id })
    }

    @Test
    fun `removing a picked pictogram forgets it for good`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")
        viewModel.onSearchPick(20)

        viewModel.onChosenPictogramRemoved()

        assertNull(viewModel.state().editor?.chosenPictogram)
        viewModel.onEditorSave(CellContent("poire", 20, null, null, null), asFolder = false)
        assertTrue(pictogramStore.stored.isEmpty())
    }

    @Test
    fun `removing the picked pictogram while saving neither blocks the editor nor changes the save`() = runTest(dispatcher) {
        val (viewModel, dao) = editingEmptyHome()
        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")
        viewModel.onSearchPick(20)
        pictogramStore.storeGate = CompletableDeferred()

        viewModel.onEditorSave(CellContent("poire", 20, null, null, null), asFolder = false)
        viewModel.onChosenPictogramRemoved()
        checkNotNull(pictogramStore.storeGate).complete(Unit)

        assertNull(viewModel.state().editor)
        assertEquals(20L, dao.cells.value.single().pictogramId)
    }

    @Test
    fun `a too vague word asks for a more precise one`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        arasaac.tooVagueSearches += "le"

        viewModel.onSearchOpen("le")
        viewModel.onSearch("le")

        assertEquals(SearchStatus.TooManyResults, viewModel.state().pictogramSearch?.status)
    }

    private val gallery: Uri = mockk(relaxed = true)

    @Test
    fun `a chosen photo is committed with the cell and replaces nothing else`() = runTest(dispatcher) {
        val (viewModel, dao) = editingEmptyHome()

        viewModel.onGalleryRequested()
        assertTrue(viewModel.isAwaitingPhoto)
        viewModel.onPhotoResult(gallery)
        assertFalse(viewModel.isAwaitingPhoto)
        assertEquals("photo1.jpg", viewModel.state().editor?.chosenPhoto)

        viewModel.onEditorSave(CellContent("Mamie", null, null, "photo1.jpg", "Mamie Jeanne"), asFolder = false)

        assertEquals(setOf("photo1.jpg"), photos.committed)
        assertEquals(emptyList<String>(), photos.deleted)
        val cell = dao.cells.value.single()
        assertEquals("photo1.jpg" to "Mamie Jeanne", cell.photoFile to cell.spokenText)
    }

    @Test
    fun `a photo given up is deleted, whatever the way out`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)

        // Un autre choix remplace la première.
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        assertEquals(listOf("photo1.jpg"), photos.deleted)

        viewModel.onEditorClose()
        assertEquals(listOf("photo1.jpg", "photo2.jpg"), photos.deleted)
        assertTrue(photos.committed.isEmpty())
    }

    @Test
    fun `a save failing after the photo is committed reuses it on retry`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        // (1, 1) est pris : l'écriture en base échoue après la validation de la photo.
        viewModel.onEmptySlotClick(1, 1)
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)

        viewModel.onEditorSave(CellContent("x", null, null, "photo1.jpg", null), asFolder = false)
        assertEquals(EditFailure.SlotTakenOrCellGone, viewModel.state().editor?.failure)
        viewModel.onEditorSave(CellContent("x", null, null, "photo1.jpg", null), asFolder = false)

        assertEquals(setOf("photo1.jpg"), photos.committed)
        viewModel.onEditorClose()
        // Écrite dans aucune case : effacée.
        assertEquals(listOf("photo1.jpg"), photos.deleted)
    }

    @Test
    fun `replacing or removing the photo of a cell deletes the old one once saved`() = runTest(dispatcher) {
        val dao = FakeBoardDao(
            listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 1, columnCount = 2)),
            listOf(
                CellEntity(id = 1, boardId = HOME_BOARD_ID, row = 0, column = 0, label = "Mamie", linkedBoardId = null, pictogramId = null, category = null, photoFile = "old.jpg", spokenText = null),
                CellEntity(id = 2, boardId = HOME_BOARD_ID, row = 0, column = 1, label = "Papi", linkedBoardId = null, pictogramId = null, category = null, photoFile = "papi.jpg", spokenText = null),
            ),
        )
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.tap("Mamie")
        viewModel.onEditorSave(CellContent("Mamie", 7, null, null, null), asFolder = false)
        assertEquals(listOf("old.jpg"), photos.deleted)

        viewModel.tap("Papi")
        viewModel.onEditorDelete()
        assertEquals(listOf("old.jpg", "papi.jpg"), photos.deleted)
    }

    @Test
    fun `the photo of a word in the sentence outlives its cell`() = runTest(dispatcher) {
        val dao = FakeBoardDao(
            listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 1, columnCount = 2)),
            listOf(
                CellEntity(id = 1, boardId = HOME_BOARD_ID, row = 0, column = 0, label = "Mamie", linkedBoardId = null, pictogramId = null, category = null, photoFile = "mamie.jpg", spokenText = null),
                CellEntity(id = 2, boardId = HOME_BOARD_ID, row = 0, column = 1, label = "Tata", linkedBoardId = null, pictogramId = null, category = null, photoFile = "tata.jpg", spokenText = null),
            ),
        )
        val viewModel = startViewModel(dao)
        viewModel.tap("Mamie")
        viewModel.tap("Tata")
        viewModel.startEditingAsCaregiver()
        viewModel.tap("Mamie")
        viewModel.onEditorSave(CellContent("Mamie", 7, null, null, null), asFolder = false)
        assertNull(dao.cells.value.single { it.label == "Mamie" }.photoFile)
        assertEquals(emptyList<String>(), photos.deleted)

        viewModel.onClearMessage()
        viewModel.tap("Tata")
        viewModel.onEditorDelete()

        assertEquals(listOf("tata.jpg"), photos.deleted)
    }

    @Test
    fun `a photo coming back too late ends the caregiver mode`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        viewModel.onCameraRequested()

        nowMs += PHOTO_REQUEST_TIMEOUT_MS + 1
        viewModel.onCameraResult(isSaved = true)

        assertFalse(viewModel.state().isEditing)
        assertFalse(viewModel.state().isCaregiverMode)
        assertFalse(viewModel.isAwaitingPhoto)
        assertEquals(0, photos.prepareCount)
        assertEquals(1, photos.cameraCaptureDiscarded)
    }

    @Test
    fun `the print dialog or share sheet keeps the caregiver mode within the photo's delay and ends it when closed later`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        viewModel.onOtherAppOpened()
        nowMs += PHOTO_REQUEST_TIMEOUT_MS
        assertTrue(viewModel.isOtherAppOpen)
        viewModel.onResumed()
        assertFalse(viewModel.isOtherAppOpen)
        assertTrue(viewModel.state().isEditing)
        assertTrue(viewModel.state().isCaregiverMode)

        viewModel.onOtherAppOpened()
        nowMs += PHOTO_REQUEST_TIMEOUT_MS + 1
        assertFalse(viewModel.isOtherAppOpen)
        viewModel.onResumed()
        assertFalse(viewModel.state().isEditing)
        assertFalse(viewModel.state().isCaregiverMode)
    }

    @Test
    fun `a photo coming back to a recreated process is discarded`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()

        viewModel.onCameraResult(isSaved = true)

        assertEquals(0, photos.prepareCount)
        assertEquals(1, photos.cameraCaptureDiscarded)
    }

    @Test
    fun `an import finishing after the editor closed is thrown away`() = runTest(dispatcher) {
        val (viewModel, dao) = editingEmptyHome()
        photos.prepareGate = CompletableDeferred()
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        assertTrue(viewModel.state().editor?.isImportingPhoto == true)
        // « Enregistrer » attend la fin de l'import.
        viewModel.onEditorSave(CellContent("x", null, null, null, null), asFolder = false)
        assertFalse(viewModel.state().editor?.isWriting == true)

        assertTrue(dao.cells.value.isEmpty())

        // Fermé puis rouvert sur une autre case : l'import en retard ne doit pas y atterrir.
        viewModel.onEditorClose()
        viewModel.onEmptySlotClick(0, 1)
        checkNotNull(photos.prepareGate).complete(Unit)

        assertEquals(listOf("photo1.jpg"), photos.deleted)
        assertNull(viewModel.state().editor?.chosenPhoto)
    }

    @Test
    fun `an unusable image says so`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        photos.canPrepare = false

        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)

        assertEquals(PhotoFailure.UnusableImage, viewModel.state().editor?.photoFailure)
        assertNull(viewModel.state().editor?.chosenPhoto)
    }

    private fun TestScope.editingCellWithPhoto(): Pair<BoardViewModel, FakeBoardDao> {
        val dao = FakeBoardDao(
            listOf(BoardEntity(id = HOME_BOARD_ID, name = "home", rowCount = 1, columnCount = 2)),
            listOf(CellEntity(id = 1, boardId = HOME_BOARD_ID, row = 0, column = 0, label = "Mamie", linkedBoardId = null, pictogramId = null, category = null, photoFile = "old.jpg", spokenText = null)),
        )
        val viewModel = startViewModel(dao)
        viewModel.startEditingAsCaregiver()
        viewModel.tap("Mamie")
        return viewModel to dao
    }

    @Test
    fun `a cell keeping its photo never loses it, saved or not`() = runTest(dispatcher) {
        val (viewModel, dao) = editingCellWithPhoto()

        viewModel.onEditorSave(CellContent("Mamou", null, null, "old.jpg", "Mamie Jeanne"), asFolder = false)

        assertTrue(photos.deleted.isEmpty())
        assertEquals("old.jpg", dao.cells.value.single().photoFile)

        // Une écriture qui échoue n'efface pas non plus l'ancienne photo.
        viewModel.tap("Mamou")
        dao.cells.value = emptyList()
        viewModel.onEditorSave(CellContent("Mamie", null, null, null, null), asFolder = false)
        assertEquals(EditFailure.SlotTakenOrCellGone, viewModel.state().editor?.failure)
        assertTrue(photos.deleted.isEmpty())
    }

    @Test
    fun `leaving the edit while a photo is being saved never deletes it`() = runTest(dispatcher) {
        val (viewModel, dao) = editingEmptyHome()
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        photos.commitGate = CompletableDeferred()
        viewModel.onEditorSave(CellContent("Mamie", null, null, "photo1.jpg", null), asFolder = false)

        viewModel.onStopEditing()
        checkNotNull(photos.commitGate).complete(Unit)

        assertEquals("photo1.jpg", dao.cells.value.single().photoFile)
        assertTrue(photos.deleted.isEmpty())
    }

    @Test
    fun `a photo that cannot be committed is not written and stays pending`() = runTest(dispatcher) {
        val (viewModel, dao) = editingEmptyHome()
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        photos.canCommit = false

        viewModel.onEditorSave(CellContent("Mamie", null, null, "photo1.jpg", null), asFolder = false)

        assertEquals(EditFailure.Storage, viewModel.state().editor?.failure)
        assertTrue(dao.cells.value.isEmpty())
        assertTrue(photos.deleted.isEmpty())
        assertEquals("photo1.jpg", viewModel.state().editor?.chosenPhoto)
    }

    @Test
    fun `a photo and a pictogram replace each other`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")
        viewModel.onSearchPick(20)
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        assertNull(viewModel.state().editor?.chosenPictogram)
        assertEquals("photo1.jpg", viewModel.state().editor?.chosenPhoto)

        viewModel.onSearchOpen("pomme")
        viewModel.onSearch("pomme")
        viewModel.onSearchPick(10)
        assertNull(viewModel.state().editor?.chosenPhoto)
        assertEquals(listOf("photo1.jpg"), photos.deleted)

        viewModel.onEditorSave(CellContent("x", 10, null, null, null), asFolder = false)
        assertEquals(setOf(10L), pictogramStore.stored.keys)
    }

    @Test
    fun `a photo taken in time lands in the editor, a cancelled one changes nothing`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()

        viewModel.onCameraRequested()
        viewModel.onCameraResult(isSaved = false)
        assertFalse(viewModel.isAwaitingPhoto)
        assertEquals(0, photos.prepareCount)

        viewModel.onCameraRequested()
        nowMs += PHOTO_REQUEST_TIMEOUT_MS
        viewModel.onCameraResult(isSaved = true)
        assertTrue(viewModel.state().isEditing)
        assertEquals("photo1.jpg", viewModel.state().editor?.chosenPhoto)
        assertEquals(2, photos.cameraCaptureDiscarded)
    }

    @Test
    fun `a missing camera app says so and stops waiting`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        viewModel.onCameraRequested()

        viewModel.onPhotoRequestFailed()

        assertFalse(viewModel.isAwaitingPhoto)
        assertEquals(PhotoFailure.NoPhotoApp, viewModel.state().editor?.photoFailure)
    }

    @Test
    fun `stopping the edit deletes the photo not yet saved`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        viewModel.tap("A")
        viewModel.onEditFolder()
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)

        viewModel.onStopEditing()

        assertEquals(listOf("photo1.jpg"), photos.deleted)
    }

    @Test
    fun `a late import never deletes the photo taken after it was removed`() = runTest(dispatcher) {
        val (viewModel, _) = editingEmptyHome()
        photos.prepareGate = CompletableDeferred()
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        viewModel.onChosenPictogramRemoved()

        viewModel.onCameraRequested()
        checkNotNull(photos.prepareGate).complete(Unit)

        assertEquals(0, photos.cameraCaptureDiscarded)
        viewModel.onCameraResult(isSaved = true)
        assertEquals("photo2.jpg", viewModel.state().editor?.chosenPhoto)
        assertEquals(1, photos.cameraCaptureDiscarded)
    }

    @Test
    fun `removing the image during an import never leaves the editor stuck`() = runTest(dispatcher) {
        val (viewModel, dao) = editingEmptyHome()
        photos.prepareGate = CompletableDeferred()
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)

        viewModel.onChosenPictogramRemoved()
        checkNotNull(photos.prepareGate).complete(Unit)

        assertFalse(viewModel.state().editor?.isImportingPhoto == true)
        assertEquals(listOf("photo1.jpg"), photos.deleted)
        viewModel.onEditorSave(CellContent("eau", null, null, null, null), asFolder = false)
        assertEquals("eau", dao.cells.value.single().label)
    }

    @Test
    fun `a write failing after the editor closed deletes its photo`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        // (1, 1) est pris : l'écriture échoue après la validation.
        viewModel.onEmptySlotClick(1, 1)
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        photos.commitGate = CompletableDeferred()
        viewModel.onEditorSave(CellContent("x", null, null, "photo1.jpg", null), asFolder = false)

        viewModel.onStopEditing()
        checkNotNull(photos.commitGate).complete(Unit)

        assertEquals(listOf("photo1.jpg"), photos.deleted)
    }

    @Test
    fun `replacing a photo by another deletes the old one and commits the new one`() = runTest(dispatcher) {
        val (viewModel, dao) = editingCellWithPhoto()
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)

        viewModel.onEditorSave(CellContent("Mamie", null, null, "photo1.jpg", null), asFolder = false)

        assertEquals(setOf("photo1.jpg"), photos.committed)
        assertEquals(listOf("old.jpg"), photos.deleted)
        assertEquals("photo1.jpg", dao.cells.value.single().photoFile)
    }

    @Test
    fun `a write failing late never deletes the photo of an editor opened since`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.startEditingAsCaregiver()
        // A : (1, 1) est pris, l'écriture échouera ; retenue pendant qu'un autre éditeur s'ouvre.
        viewModel.onEmptySlotClick(1, 1)
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        val gateOfA = CompletableDeferred<Unit>()
        photos.commitGate = gateOfA
        viewModel.onEditorSave(CellContent("x", null, null, "photo1.jpg", null), asFolder = false)
        viewModel.onStopEditing()
        viewModel.startEditingAsCaregiver()
        // B : son propre choix.
        viewModel.tap("je")
        photos.commitGate = null
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        assertEquals("photo2.jpg", viewModel.state().editor?.chosenPhoto)

        gateOfA.complete(Unit)

        assertEquals(listOf("photo1.jpg"), photos.deleted)
        assertEquals("photo2.jpg", viewModel.state().editor?.chosenPhoto)
    }

    @Test
    fun `a photo given up earlier is refused, the current one is kept`() = runTest(dispatcher) {
        val (viewModel, dao) = editingEmptyHome()
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)
        viewModel.onGalleryRequested()
        viewModel.onPhotoResult(gallery)

        // Brouillon en retard : il vise encore la première photo, déjà effacée.
        viewModel.onEditorSave(CellContent("Mamie", null, null, "photo1.jpg", null), asFolder = false)

        assertEquals(EditFailure.Storage, viewModel.state().editor?.failure)
        assertTrue(dao.cells.value.none { it.label == "Mamie" })
        assertEquals(listOf("photo1.jpg"), photos.deleted)
        assertTrue(photos.committed.isEmpty())
        viewModel.onEditorSave(CellContent("Mamie", null, null, "photo2.jpg", null), asFolder = false)
        assertEquals("photo2.jpg", dao.cells.value.single { it.label == "Mamie" }.photoFile)
        assertEquals(listOf("photo1.jpg"), photos.deleted)
    }

    @Test
    fun `an editor opened on a cell not yet reread never brings back its old photo`() = runTest(dispatcher) {
        val (viewModel, dao) = editingCellWithPhoto()
        // La case a déjà reçu une nouvelle photo, que l'éditeur n'a pas encore vue.
        dao.cells.value = dao.cells.value.map { it.copy(photoFile = "new.jpg") }

        viewModel.onEditorSave(CellContent("Mamou", null, null, "old.jpg", null), asFolder = false)

        assertEquals(EditFailure.SlotTakenOrCellGone, viewModel.state().editor?.failure)
        assertEquals("Mamie" to "new.jpg", dao.cells.value.single().let { it.label to it.photoFile })
        assertTrue(photos.deleted.isEmpty())
    }

    @Test
    fun `opening the home board sweeps the images no cell points to`() = runTest(dispatcher) {
        filesDirectory = kotlin.io.path.createTempDirectory("papotons").toFile()
        val (orphan, ofTheFirstCell) = listOf("999.png", "10.png").map { name ->
            File(filesDirectory, "pictograms/$name").apply {
                parentFile?.mkdirs()
                writeText("image")
                setLastModified(System.currentTimeMillis() - 3_600_000L)
            }
        }

        // Le ménage passe sur le dispatcher de test, sans file d'attente : fini au retour.
        startViewModel()

        assertFalse(orphan.exists())
        assertTrue(ofTheFirstCell.exists())
        filesDirectory.deleteRecursively()
    }

    @Test
    fun `the restored sentence keeps its images through the launch sweep`() = runTest(dispatcher) {
        filesDirectory = kotlin.io.path.createTempDirectory("papotons").toFile()
        val shownPhoto = "0a1b2c3d-0000-4000-8000-00000000000d.jpg"
        val orphanPhoto = "0a1b2c3d-0000-4000-8000-00000000000e.jpg"
        val paths = listOf("pictograms/999.png", "photos/$orphanPhoto", "pictograms/998.png", "photos/$shownPhoto")
        val (orphan, orphanPhotoFile, shownPictogram, shownPhotoFile) = paths.map { path ->
            File(filesDirectory, path).apply {
                parentFile?.mkdirs()
                writeText("image")
                setLastModified(System.currentTimeMillis() - 3_600_000L)
            }
        }
        val sentence = arrayListOf(SavedWord("chat", null, 998), SavedWord("Mamie", null, null, photoFile = shownPhoto))

        // Le ménage passe sur le dispatcher de test, sans file d'attente : fini au retour.
        startViewModel(savedState = SavedStateHandle(mapOf(MESSAGE_KEY to sentence)))

        assertFalse(orphan.exists())
        assertFalse(orphanPhotoFile.exists())
        assertTrue(shownPictogram.exists())
        assertTrue(shownPhotoFile.exists())
        filesDirectory.deleteRecursively()
    }

    @Test
    fun `a restore brings the stack back home and closes the editor`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val repository = BoardRepository(dao, preferences, context).also { it.fileDispatcher = dispatcher }
        val viewModel = BoardViewModel(repository, speaker, volume, arasaac, pictogramStore, photos, conjugations, onlineQuestions, SavedStateHandle()).also { it.elapsedRealtimeMs = { nowMs } }
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.tap("A")
        viewModel.tap("B")
        viewModel.startEditingAsCaregiver()
        viewModel.tap("rouge")
        assertNotNull(viewModel.state().editor)

        repository.replaceAll(BackupContent(dao.profiles.value, listOf(dao.boards.value[0].copy(name = "restored")), listOf(cells[0]), emptyList()), isSaved = true)

        assertEquals("restored", viewModel.state().board?.name)
        assertFalse(viewModel.state().board?.canGoBack == true)
        assertNull(viewModel.state().editor)
        assertTrue(viewModel.state().isEditing)
    }

    @Test
    fun `a database lost in use brings the stack back home on a new database, with the alert`() = runTest(dispatcher) {
        val test = TestDatabases(FakeBoardDao(boards, cells), FakeBoardDao())
        val repository = BoardRepository(test.databases, preferences, context).also { it.fileDispatcher = dispatcher }
        val viewModel = BoardViewModel(repository, speaker, volume, arasaac, pictogramStore, photos, conjugations, onlineQuestions, SavedStateHandle()).also { it.elapsedRealtimeMs = { nowMs } }
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.tap("A")
        viewModel.tap("B")
        viewModel.startEditingAsCaregiver()
        viewModel.tap("rouge")
        assertNotNull(viewModel.state().editor)
        assertFalse(viewModel.state().hasLostBoards)

        test.replace()

        // La base neuve, vide, a reçu le vocabulaire de base : son accueil, pas celui de l'ancienne.
        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertNotEquals("home", viewModel.state().board?.name)
        assertFalse(viewModel.state().board?.canGoBack == true)
        assertNull(viewModel.state().editor)
        assertTrue(viewModel.state().hasLostBoards)
    }

    @Test
    fun `a home opening that fails on a lost database is retried on the new one`() = runTest(dispatcher) {
        preferences.updateData { it.toMutablePreferences().apply { set(CORE_VOCABULARY_SEEDED, true) } }
        val lost = FakeBoardDao(boards, cells)
        val test = TestDatabases(lost, FakeBoardDao())
        // Au lancement, c'est la lecture de l'accueil qui voit la corruption : copiée, remplacée, puis l'erreur.
        lost.onCountBoards = {
            test.replace()
            throw SQLiteDatabaseCorruptException("database disk image is malformed")
        }
        val repository = BoardRepository(test.databases, preferences, context).also { it.fileDispatcher = dispatcher }

        val viewModel = BoardViewModel(repository, speaker, volume, arasaac, pictogramStore, photos, conjugations, onlineQuestions, SavedStateHandle()).also { it.elapsedRealtimeMs = { nowMs } }
        backgroundScope.launch { viewModel.uiState.collect {} }

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertTrue(viewModel.state().hasLostBoards)
    }

    @Test
    fun `a home opening that fails while the database is being copied waits for the new one`() = runTest(dispatcher) {
        preferences.updateData { it.toMutablePreferences().apply { set(CORE_VOCABULARY_SEEDED, true) } }
        val lost = FakeBoardDao(boards, cells)
        val test = TestDatabases(lost, FakeBoardDao())
        // L'erreur arrive pendant la copie : perdue, pas encore remplacée.
        lost.onCountBoards = {
            test.lose()
            throw SQLiteDatabaseCorruptException("database disk image is malformed")
        }
        val repository = BoardRepository(test.databases, preferences, context).also { it.fileDispatcher = dispatcher }
        val viewModel = BoardViewModel(repository, speaker, volume, arasaac, pictogramStore, photos, conjugations, onlineQuestions, SavedStateHandle()).also { it.elapsedRealtimeMs = { nowMs } }
        backgroundScope.launch { viewModel.uiState.collect {} }
        assertNull(viewModel.state().board)

        test.replace()

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertNotEquals("home", viewModel.state().board?.name)
        assertTrue(viewModel.state().hasLostBoards)
    }

    @Test
    fun `a long press on a verb opens its forms without speaking`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()

        viewModel.onCellLongClick(viewModel.cell("ai"))

        assertEquals("avoir", viewModel.state().verbForms?.forms?.infinitive)
        assertTrue(speaker.spoken.isEmpty())
        assertTrue(viewModel.state().message.isEmpty())
        // La grille d'en dessous reste celle d'où la page a été ouverte.
        assertEquals(3L, viewModel.state().board?.id)
    }

    @Test
    fun `a form is spoken and added as a verb with the picture of its cell, and the grid comes back`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("je")
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))

        viewModel.onVerbFormClick("ai eu")

        assertEquals(listOf("je", "ai eu"), speaker.spoken)
        // « j'ai eu » : la forme garde la catégorie verbe, sans quoi « je » ne s'élide pas.
        assertEquals(listOf("j'ai eu"), viewModel.messageTexts())
        assertEquals(listOf(listOf(10L, 80L)), viewModel.state().message.map { token -> token.pictures.map { (it as Picture.Pictogram).id } })
        assertNull(viewModel.state().verbForms)
        assertEquals(3L, viewModel.state().board?.id)
    }

    @Test
    fun `a form touched with no page open does nothing`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onVerbFormClick("ai eu")

        assertTrue(speaker.spoken.isEmpty())
        assertTrue(viewModel.state().message.isEmpty())
    }

    @Test
    fun `a long press on a verb outside the table speaks it like a tap`() = runTest(dispatcher) {
        // Grille 2 : « B », puis un verbe que la table ne connaît pas, à l'emplacement libre.
        val unknownVerb = CellEntity(id = 20, boardId = 2, row = 0, column = 1, label = "ubériser", linkedBoardId = null, pictogramId = null, category = "VERB")
        val viewModel = startViewModel(FakeBoardDao(boards, cells + unknownVerb))
        viewModel.tap("A")

        viewModel.onCellLongClick(viewModel.cell("ubériser"))

        assertNull(viewModel.state().verbForms)
        assertEquals(listOf("ubériser"), speaker.spoken)
        assertEquals(listOf("ubériser"), viewModel.messageTexts())
    }

    @Test
    fun `a long press on a word that is not a verb speaks it, even when it reads like a form`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        // « veux » est une forme de la table, mais sa case n'a pas la catégorie verbe.
        viewModel.onCellLongClick(viewModel.cell("veux"))

        assertNull(viewModel.state().verbForms)
        assertEquals(listOf("veux"), speaker.spoken)
    }

    @Test
    fun `a long press before the table is read speaks like a tap`() = runTest(dispatcher) {
        val viewModel = BoardViewModel(
            BoardRepository(FakeBoardDao(boards, cells), preferences, context).also { it.fileDispatcher = dispatcher },
            speaker, volume, arasaac, pictogramStore, photos, FakeConjugations(ConjugationTable.EMPTY), onlineQuestions, SavedStateHandle(),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.openVerbBoard()

        viewModel.onCellLongClick(viewModel.cell("ai"))

        assertNull(viewModel.state().verbForms)
        assertEquals(listOf("ai"), speaker.spoken)
    }

    @Test
    fun `a long press on a folder opens nothing`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.onCellLongClick(viewModel.cell("A"))

        assertNull(viewModel.state().verbForms)
        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
    }

    @Test
    fun `back closes the forms first, then goes up one board`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))
        assertNotNull(viewModel.state().verbForms)

        viewModel.onBack()

        assertNull(viewModel.state().verbForms)
        assertEquals(3L, viewModel.state().board?.id)

        viewModel.onBack()

        assertEquals(2L, viewModel.state().board?.id)
    }

    @Test
    fun `home closes the forms and goes back to the root board`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))
        assertNotNull(viewModel.state().verbForms)

        viewModel.onHome()

        assertNull(viewModel.state().verbForms)
        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
    }

    @Test
    fun `editing closes the forms, and a long press while editing opens nothing`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))
        assertNotNull(viewModel.state().verbForms)

        viewModel.startEditingAsCaregiver()

        assertNull(viewModel.state().verbForms)

        viewModel.onCellLongClick(viewModel.cell("ai"))

        assertNull(viewModel.state().verbForms)
        assertTrue(speaker.spoken.isEmpty())
    }

    @Test
    fun `a restore closes the forms`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val repository = BoardRepository(dao, preferences, context).also { it.fileDispatcher = dispatcher }
        val viewModel = BoardViewModel(repository, speaker, volume, arasaac, pictogramStore, photos, conjugations, onlineQuestions, SavedStateHandle()).also { it.elapsedRealtimeMs = { nowMs } }
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))
        assertNotNull(viewModel.state().verbForms)

        repository.replaceAll(BackupContent(dao.profiles.value, listOf(dao.boards.value[0].copy(name = "restored")), listOf(cells[0]), emptyList()), isSaved = true)

        assertEquals("restored", viewModel.state().board?.name)
        assertNull(viewModel.state().verbForms)
    }

    @Test
    fun `a typed word enters the sentence without picture nor category, is spoken, and the keyboard stays`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()

        viewModel.typeWord("chat", closesKeyboard = false)

        assertEquals(listOf("chat"), speaker.spoken)
        assertEquals(listOf("chat"), viewModel.messageTexts())
        assertTrue(viewModel.state().message.single().pictures.isEmpty())
        assertEquals(KeyboardInput(), viewModel.state().keyboard)
    }

    @Test
    fun `the word being typed is dropped when the keyboard closes, and comes back empty`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()
        viewModel.onKeyboardInput { KeyboardInput("cha") }

        viewModel.onKeyboardClick()
        viewModel.onKeyboardInput { KeyboardInput("chat") }
        viewModel.onKeyboardClick()

        assertEquals(KeyboardInput(), viewModel.state().keyboard)
    }

    @Test
    fun `two keys pressed before the page shows the first both reach the word`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()
        viewModel.onKeyboardInput { it.type('c') }
        viewModel.onTypedWord(closesKeyboard = false)

        viewModel.onKeyboardInput { it.type('a') }
        viewModel.onKeyboardInput { it.type('b') }

        assertEquals(KeyboardInput("ab"), viewModel.state().keyboard)
    }

    @Test
    fun `validating without a word sends nothing and keeps the keyboard`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()
        viewModel.onKeyboardInput { KeyboardInput("'") }

        viewModel.onTypedWord(closesKeyboard = true)

        assertTrue(viewModel.state().message.isEmpty())
        assertEquals(KeyboardInput("'"), viewModel.state().keyboard)
    }

    @Test
    fun `validating a typed word closes the keyboard on the same board`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()
        viewModel.onKeyboardClick()

        viewModel.typeWord("chat", closesKeyboard = true)

        assertEquals(listOf("chat"), viewModel.messageTexts())
        assertFalse(viewModel.state().isKeyboardOpen)
        assertEquals(3L, viewModel.state().board?.id)
    }

    @Test
    fun `a typed je is elided before a verb of the grid, a typed word never as a verb`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()
        viewModel.typeWord("je", closesKeyboard = true)
        viewModel.openVerbBoard()
        viewModel.tap("ai")
        viewModel.onKeyboardClick()
        viewModel.typeWord("je", closesKeyboard = false)
        viewModel.typeWord("aime", closesKeyboard = false)

        assertEquals(listOf("j'ai", "je", "aime"), viewModel.messageTexts())
    }

    @Test
    fun `a typed word with the keyboard closed does nothing`() = runTest(dispatcher) {
        val viewModel = startViewModel()

        viewModel.typeWord("chat", closesKeyboard = false)

        assertTrue(speaker.spoken.isEmpty())
        assertTrue(viewModel.state().message.isEmpty())
        assertNull(viewModel.state().keyboard)
    }

    @Test
    fun `the keyboard button opens the keyboard over the forms page, closing it, then closes the keyboard`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))
        assertNotNull(viewModel.state().verbForms)

        viewModel.onKeyboardClick()

        assertTrue(viewModel.state().isKeyboardOpen)
        assertNull(viewModel.state().verbForms)

        // A long press started just before the grid was hidden opens nothing under the keyboard.
        viewModel.onCellLongClick(viewModel.cell("ai"))
        assertNull(viewModel.state().verbForms)

        viewModel.onKeyboardClick()

        assertFalse(viewModel.state().isKeyboardOpen)
        assertEquals(3L, viewModel.state().board?.id)
    }

    @Test
    fun `back closes the keyboard first, even on the home board, without leaving the folder`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()
        // On the home board, back must stay in the app to close the keyboard.
        assertTrue(viewModel.state().canGoBack)
        viewModel.onBack()
        assertFalse(viewModel.state().isKeyboardOpen)
        viewModel.openVerbBoard()
        viewModel.onKeyboardClick()

        viewModel.onBack()

        assertFalse(viewModel.state().isKeyboardOpen)
        assertEquals(3L, viewModel.state().board?.id)
    }

    @Test
    fun `home closes the keyboard`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()
        viewModel.onKeyboardClick()

        viewModel.onHome()

        assertFalse(viewModel.state().isKeyboardOpen)
        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
    }

    @Test
    fun `home closes the keyboard opened on the home board, where the stack does not change`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()

        viewModel.onHome()

        assertFalse(viewModel.state().isKeyboardOpen)
    }

    @Test
    fun `choosing the tab of the shown screen closes the keyboard`() = runTest(dispatcher) {
        val viewModel = startViewModel(FakeBoardDao(screenBoards, screenCells))
        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)
        viewModel.onKeyboardClick()

        viewModel.onScreenChosen(BoardSize.LARGE_CELLS.homeBoardId)

        assertFalse(viewModel.state().isKeyboardOpen)
    }

    @Test
    fun `editing closes the keyboard, and the button opens nothing while editing`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.onKeyboardClick()

        viewModel.startEditingAsCaregiver()

        assertFalse(viewModel.state().isKeyboardOpen)

        viewModel.onKeyboardClick()

        assertFalse(viewModel.state().isKeyboardOpen)
    }

    @Test
    fun `a restore closes the keyboard`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val repository = BoardRepository(dao, preferences, context).also { it.fileDispatcher = dispatcher }
        val viewModel = BoardViewModel(repository, speaker, volume, arasaac, pictogramStore, photos, conjugations, onlineQuestions, SavedStateHandle()).also { it.elapsedRealtimeMs = { nowMs } }
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.onKeyboardClick()

        repository.replaceAll(BackupContent(dao.profiles.value, listOf(dao.boards.value[0].copy(name = "restored")), listOf(cells[0]), emptyList()), isSaved = true)

        assertEquals("restored", viewModel.state().board?.name)
        assertFalse(viewModel.state().isKeyboardOpen)
    }

    @Test
    fun `the keyboard closes when the board under it disappears`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.openVerbBoard()
        viewModel.onKeyboardClick()

        dao.boards.value = boards.filter { it.id != 3L }

        assertFalse(viewModel.state().isKeyboardOpen)
    }

    @Test
    fun `the keyboard closes when the home board under it is emptied and comes back with the same id`() = runTest(dispatcher) {
        val dao = FakeBoardDao()
        val viewModel = startViewModel(dao)
        viewModel.onKeyboardClick()

        dao.cells.value = emptyList()
        dao.boards.value = emptyList()

        assertEquals(HOME_BOARD_ID, viewModel.state().board?.id)
        assertFalse(viewModel.state().isKeyboardOpen)
    }

    @Test
    fun `a long click on a known verb opens its forms`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.openVerbBoard()

        viewModel.onCellLongClick(viewModel.cell("ai"))

        assertNotNull(viewModel.state().verbForms)
    }

    @Test
    fun `je is elided before a form of the page, never before its infinitive`() = runTest(dispatcher) {
        val viewModel = startViewModel()
        viewModel.tap("je")
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))
        viewModel.onVerbFormClick("avoir")
        viewModel.onHome()
        viewModel.tap("je")
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))
        viewModel.onVerbFormClick("avais")

        assertEquals(listOf("je", "avoir", "j'avais"), viewModel.messageTexts())
    }

    @Test
    fun `a conjugated word survives the process death as conjugated`() {
        val word = SentenceWord("ouvre", WordCategory.VERB, null, isConjugated = true)

        assertEquals(word, SavedWord.from(word).toSentenceWord())
    }

    @Test
    fun `a form of the page is marked conjugated, its infinitive is not`() = runTest(dispatcher) {
        val savedState = SavedStateHandle()
        val viewModel = startViewModel(savedState = savedState)
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))
        viewModel.onVerbFormClick("avais")
        viewModel.onCellLongClick(viewModel.cell("ai"))
        viewModel.onVerbFormClick("avoir")

        // La marque décide de « j'ouvre », « j'habite » : la terminaison seule ne le dit pas.
        val saved = checkNotNull(savedState.get<ArrayList<SavedWord>>(MESSAGE_KEY))
        assertEquals(listOf("avais" to true, "avoir" to false), saved.map { it.label to it.isConjugated })
    }

    @Test
    fun `a long press while another board loads opens nothing`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.openVerbBoard()
        val verb = viewModel.cell("ai")
        dao.areReadsHeld.value = true

        // La grille 3 est encore affichée, mais l'accueil est déjà demandé.
        viewModel.onHome()
        viewModel.onCellLongClick(verb)

        assertNull(viewModel.state().verbForms)
        assertTrue(speaker.spoken.isEmpty())
    }

    @Test
    fun `the forms close when the board under them disappears`() = runTest(dispatcher) {
        val dao = FakeBoardDao(boards, cells)
        val viewModel = startViewModel(dao)
        viewModel.openVerbBoard()
        viewModel.onCellLongClick(viewModel.cell("ai"))
        assertNotNull(viewModel.state().verbForms)

        dao.boards.value = boards.filter { it.id != 3L }

        assertNull(viewModel.state().verbForms)
        assertEquals(2L, viewModel.state().board?.id)
    }
}

/** Id 2, not 1: a mix-up with the first profile's or board's id would go unseen. */
internal const val SIGNED_IN_CAREGIVER_ID = 2L

internal fun BoardViewModel.startEditingAsCaregiver() {
    onCaregiverSignedIn(SIGNED_IN_CAREGIVER_ID)
    onStartEditing()
}

internal fun BoardViewModel.openSettingsAsCaregiver() {
    onCaregiverSignedIn(SIGNED_IN_CAREGIVER_ID)
    check(onSettingsRequested()) { "The settings did not open in the caregiver mode" }
}
