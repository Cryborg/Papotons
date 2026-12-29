package com.wobblebot.papotons.ui.settings

import android.content.Context
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.board.deviceResources
import com.wobblebot.papotons.data.board.TABLET_SMALLEST_WIDTH_DP
import com.wobblebot.papotons.data.profile.FIRST_PROFILE_ID
import com.wobblebot.papotons.data.profile.MAX_PROFILES
import com.wobblebot.papotons.data.profile.ProfileEntity
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.HOME_BOARD_ID
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import com.wobblebot.papotons.ui.board.FakePhotoStore
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException

private const val ANNA_PHOTO = "0a1b2c3d-0000-4000-8000-00000000000a.jpg"
private const val LEO_PHOTO = "0a1b2c3d-0000-4000-8000-00000000000b.jpg"

@OptIn(ExperimentalCoroutinesApi::class)
class ProfilesViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val preferences = FakePreferences()
    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { resources } returns deviceResources(TABLET_SMALLEST_WIDTH_DP)
        every { filesDir } answers { File("build/tmp/no-files") }
    }
    private val dao = FakeBoardDao()
    private val repository = BoardRepository(dao, preferences, context)
    private val photos = FakePhotoStore()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(): ProfilesViewModel = ProfilesViewModel(repository, photos).also { viewModel ->
        backgroundScope.launch { viewModel.uiState.collect {} }
    }

    /** Léo (ouvert, avec une photo) et Anna (avec une photo). */
    private suspend fun leoAndAnna(): Long {
        repository.ensureHomeBoard()
        val anna = repository.createProfile("Anna")
        val annaHome = dao.boards.value.single { it.profileId == anna && it.coreBoardId == HOME_BOARD_ID }.id
        repository.addWord(annaHome, 6, 7, CellContent("Mamie", null, null, ANNA_PHOTO, null))
        repository.addWord(HOME_BOARD_ID, 6, 7, CellContent("Papi", null, null, LEO_PHOTO, null))
        return anna
    }

    @Test
    fun `deleting a profile deletes its photos, and only after the database`() = runTest(dispatcher) {
        val anna = leoAndAnna()
        val viewModel = viewModel()

        viewModel.onDelete(anna)

        assertEquals(listOf(ANNA_PHOTO), photos.deleted)
        assertEquals(listOf(FIRST_PROFILE_ID), viewModel.uiState.value.profiles.map { it.id })
        assertNull(viewModel.uiState.value.failure)
    }

    @Test
    fun `a refused deletion deletes no photo and says so`() = runTest(dispatcher) {
        leoAndAnna()
        val viewModel = viewModel()
        dao.boards.value = dao.boards.value.filter { it.profileId == FIRST_PROFILE_ID }

        // Anna n'a plus de grille : Léo est le dernier qui en a.
        viewModel.onDelete(FIRST_PROFILE_ID)

        assertTrue(photos.deleted.isEmpty())
        assertEquals(ProfileFailure.NotDeleted, viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isWorking)
    }

    @Test
    fun `touching the open profile changes nothing`() = runTest(dispatcher) {
        leoAndAnna()
        val viewModel = viewModel()
        val switches = repository.profileSwitches.value

        viewModel.onSwitch(FIRST_PROFILE_ID)

        assertEquals(switches, repository.profileSwitches.value)
    }

    @Test
    fun `touching another profile opens it`() = runTest(dispatcher) {
        val anna = leoAndAnna()
        val viewModel = viewModel()

        viewModel.onSwitch(anna)

        assertEquals(anna, viewModel.uiState.value.openProfileId)
    }

    @Test
    fun `a failed switch is shown, then forgotten when the settings open again`() = runTest(dispatcher) {
        val anna = leoAndAnna()
        val viewModel = viewModel()
        preferences.writeFailure = IOException("disk full")

        viewModel.onSwitch(anna)

        assertEquals(ProfileFailure.NotSwitched, viewModel.uiState.value.failure)
        assertEquals(FIRST_PROFILE_ID, viewModel.uiState.value.openProfileId)
        viewModel.onShown()
        assertNull(viewModel.uiState.value.failure)
    }

    @Test
    fun `the exit lock is saved, and a refused write is reported`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val viewModel = viewModel()

        viewModel.onExitLockChanged(FIRST_PROFILE_ID, isLocked = false)
        assertFalse(viewModel.uiState.value.profiles.single().isExitLocked)

        viewModel.onExitLockChanged(42, isLocked = true)
        assertEquals(ProfileFailure.ExitLockNotSaved, viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isWorking)
    }

    /** Two users: an option written to every user, or to the other option's column, shows. */
    @Test
    fun `each sentence option is saved for its user alone, and a refused write is reported under its switch`() = runTest(dispatcher) {
        val anna = leoAndAnna()
        val viewModel = viewModel()

        viewModel.onClearsSentenceChanged(anna, isOn = true)
        viewModel.onReturnsHomeChanged(FIRST_PROFILE_ID, isOn = true)
        // On for both: written to the column of another option, it would turn that option on too.
        listOf(FIRST_PROFILE_ID, anna).forEach { viewModel.onVerbAgreementChanged(it, isOn = true) }

        val byId = viewModel.uiState.value.profiles.associateBy { it.id }
        assertEquals(listOf(false, true), listOf(FIRST_PROFILE_ID, anna).map { byId.getValue(it).clearsSentenceAfterSpeaking })
        assertEquals(listOf(true, false), listOf(FIRST_PROFILE_ID, anna).map { byId.getValue(it).returnsHomeAfterFolderWord })
        assertEquals(listOf(true, true), listOf(FIRST_PROFILE_ID, anna).map { byId.getValue(it).agreesVerbsWithSubject })
        viewModel.onClearsSentenceChanged(42, isOn = false)
        assertEquals(ProfileFailure.SentenceClearingNotSaved, viewModel.uiState.value.failure)
        viewModel.onReturnsHomeChanged(42, isOn = false)
        assertEquals(ProfileFailure.HomeReturnNotSaved, viewModel.uiState.value.failure)
        viewModel.onVerbAgreementChanged(42, isOn = false)
        assertEquals(ProfileFailure.VerbAgreementNotSaved, viewModel.uiState.value.failure)
    }

    @Test
    fun `the voice is saved for its profile only, and a refused write is reported`() = runTest(dispatcher) {
        val anna = leoAndAnna()
        val viewModel = viewModel()

        viewModel.onVoiceChosen(anna, "fr-fr-x-abc")
        assertEquals(listOf(null, "fr-fr-x-abc"), viewModel.uiState.value.profiles.map { it.voiceName })

        viewModel.onVoiceChosen(42, null)
        assertEquals(ProfileFailure.VoiceNotSaved, viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isWorking)
    }

    @Test
    fun `the speed is saved for its profile only, and a refused write is reported`() = runTest(dispatcher) {
        val anna = leoAndAnna()
        val viewModel = viewModel()

        viewModel.onSpeechRateChosen(anna, SpeechRate.FAST)
        assertEquals(listOf(SpeechRate.NORMAL, SpeechRate.FAST), viewModel.uiState.value.profiles.map { it.speechRate })

        viewModel.onSpeechRateChosen(42, SpeechRate.SLOW)
        assertEquals(ProfileFailure.SpeechRateNotSaved, viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isWorking)
    }

    @Test
    fun `the theme is saved for its profile only, a refused write is reported, the saved one again writes nothing`() = runTest(dispatcher) {
        val anna = leoAndAnna()
        val viewModel = viewModel()

        viewModel.onThemeChosen(anna, ThemeChoice.DARK)
        assertEquals(listOf(ThemeChoice.LIGHT, ThemeChoice.DARK), viewModel.uiState.value.profiles.map { it.theme })

        viewModel.onThemeChosen(42, ThemeChoice.SYSTEM)
        assertEquals(ProfileFailure.ThemeNotSaved, viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isWorking)

        val (_, count) = repository.snapshot()
        repository.markSaved(count)
        viewModel.onThemeChosen(anna, ThemeChoice.DARK)
        viewModel.onThemeChosen(FIRST_PROFILE_ID, ThemeChoice.LIGHT)
        assertFalse(repository.observeUnsavedChanges().first())
    }

    /** Toucher la vitesse déjà cochée ne doit pas allumer « non sauvegardé ». */
    @Test
    fun `choosing the saved speed again writes nothing`() = runTest(dispatcher) {
        val anna = leoAndAnna()
        val viewModel = viewModel()
        viewModel.onSpeechRateChosen(anna, SpeechRate.FAST)
        val (_, count) = repository.snapshot()
        repository.markSaved(count)

        viewModel.onSpeechRateChosen(anna, SpeechRate.FAST)
        viewModel.onSpeechRateChosen(FIRST_PROFILE_ID, SpeechRate.NORMAL)

        assertFalse(repository.observeUnsavedChanges().first())
    }

    /** Toucher la voix déjà cochée ne doit pas allumer « non sauvegardé ». */
    @Test
    fun `choosing the saved voice again writes nothing`() = runTest(dispatcher) {
        val anna = leoAndAnna()
        val viewModel = viewModel()
        viewModel.onVoiceChosen(anna, "fr-fr-x-abc")
        val (_, count) = repository.snapshot()
        repository.markSaved(count)

        viewModel.onVoiceChosen(anna, "fr-fr-x-abc")
        viewModel.onVoiceChosen(FIRST_PROFILE_ID, null)

        assertFalse(repository.observeUnsavedChanges().first())
    }

    @Test
    fun `a name the repository refuses is reported, not a crash`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val viewModel = viewModel()

        viewModel.onCreate(" ")

        assertEquals(ProfileFailure.NotCreated, viewModel.uiState.value.failure)
        assertEquals(1, viewModel.uiState.value.profiles.size)
    }

    @Test
    fun `a profile beyond the limit is refused as one too many`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        dao.profiles.value += (1 until MAX_PROFILES).map { ProfileEntity(FIRST_PROFILE_ID + it, "Utilisateur $it", startBoardId = null) }
        val viewModel = viewModel()

        viewModel.onCreate("Anna")

        assertEquals(ProfileFailure.TooMany, viewModel.uiState.value.failure)
        assertEquals(MAX_PROFILES, viewModel.uiState.value.profiles.size)
    }

    @Test
    fun `a created profile is listed`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val viewModel = viewModel()

        viewModel.onCreate("Anna")

        assertEquals(listOf("label${R.string.profile_default_name}", "Anna"), viewModel.uiState.value.profiles.map { it.name })
    }
}
