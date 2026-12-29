package com.wobblebot.papotons.ui.theme

import android.content.Context
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.board.TABLET_SMALLEST_WIDTH_DP
import com.wobblebot.papotons.data.board.deviceResources
import com.wobblebot.papotons.data.profile.LAST_THEME_READ_TIMEOUT_MS
import com.wobblebot.papotons.data.profile.LastThemeStore
import com.wobblebot.papotons.domain.Profile
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.ThemeChoice
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException

/** Read through `.value` without any collector, as the launch splash does. */
@OptIn(ExperimentalCoroutinesApi::class)
class ThemeViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { resources } returns deviceResources(TABLET_SMALLEST_WIDTH_DP)
        every { filesDir } answers { File("build/tmp/no-files") }
    }
    private val repository = BoardRepository(FakeBoardDao(), FakePreferences(), context)

    // Apart from the repository's: a slow read here must not hold the base back.
    private val themePreferences = FakePreferences()
    private val lastThemeStore = LastThemeStore(themePreferences)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the retained theme shows until the open user is read, whose theme is then shown and retained`() = runTest(dispatcher) {
        lastThemeStore.write(ThemeChoice.DARK)
        val viewModel = ThemeViewModel(repository, lastThemeStore)

        assertEquals(ThemeChoice.DARK, viewModel.theme.value)

        repository.ensureHomeBoard()

        assertEquals(ThemeChoice.LIGHT, viewModel.theme.value)
        assertEquals(ThemeChoice.LIGHT, lastThemeStore.read())
    }

    @Test
    fun `the theme follows the open user, and their own theme changes`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val anna = repository.createProfile("Anna")
        repository.setTheme(anna, ThemeChoice.SYSTEM)
        val viewModel = ThemeViewModel(repository, lastThemeStore)
        assertEquals(ThemeChoice.LIGHT, viewModel.theme.value)

        repository.switchProfile(anna)
        assertEquals(ThemeChoice.SYSTEM, viewModel.theme.value)

        repository.setTheme(anna, ThemeChoice.DARK)
        assertEquals(ThemeChoice.DARK, viewModel.theme.value)
        assertEquals(ThemeChoice.DARK, lastThemeStore.read())
    }

    @Test
    fun `nothing is shown before the retained theme is read, then light if it is too slow`() = runTest(dispatcher) {
        themePreferences.readGate = CompletableDeferred()
        val viewModel = ThemeViewModel(repository, lastThemeStore)

        assertNull(viewModel.theme.value)

        advanceTimeBy(LAST_THEME_READ_TIMEOUT_MS + 1)

        assertEquals(ThemeChoice.LIGHT, viewModel.theme.value)
    }

    @Test
    fun `a retained theme that could not be read is rewritten with the open user's, even light`() = runTest(dispatcher) {
        lastThemeStore.write(ThemeChoice.DARK)
        themePreferences.readGate = CompletableDeferred()
        val viewModel = ThemeViewModel(repository, lastThemeStore)
        advanceTimeBy(LAST_THEME_READ_TIMEOUT_MS + 1)
        themePreferences.readGate = null

        repository.ensureHomeBoard()

        assertEquals(ThemeChoice.LIGHT, viewModel.theme.value)
        assertEquals(ThemeChoice.LIGHT, lastThemeStore.read())
    }

    @Test
    fun `an open user missing from the list keeps the theme shown`() = runTest(dispatcher) {
        val profiles = MutableStateFlow(listOf(Profile(1, "Léo", isExitLocked = false, voiceName = null, SpeechRate.NORMAL, ThemeChoice.DARK, clearsSentenceAfterSpeaking = false, returnsHomeAfterFolderWord = false, agreesVerbsWithSubject = false)))
        val fakeRepository = mockk<BoardRepository> {
            every { observeProfiles() } returns profiles
            every { openProfileId } returns MutableStateFlow(1L)
        }
        val viewModel = ThemeViewModel(fakeRepository, lastThemeStore)
        assertEquals(ThemeChoice.DARK, viewModel.theme.value)

        profiles.value = emptyList()

        assertEquals(ThemeChoice.DARK, viewModel.theme.value)
    }

    @Test
    fun `an unreadable base keeps the retained theme, without crashing`() = runTest(dispatcher) {
        lastThemeStore.write(ThemeChoice.DARK)
        val brokenRepository = mockk<BoardRepository> {
            every { observeProfiles() } returns flow { throw IOException("unreadable") }
            every { openProfileId } returns MutableStateFlow(1L)
        }

        val viewModel = ThemeViewModel(brokenRepository, lastThemeStore)

        assertEquals(ThemeChoice.DARK, viewModel.theme.value)
    }
}
