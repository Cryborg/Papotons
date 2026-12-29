package com.wobblebot.papotons.keyboard

import android.content.Context
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.FakeBoardDao
import com.wobblebot.papotons.data.board.TABLET_SMALLEST_WIDTH_DP
import com.wobblebot.papotons.data.board.deviceResources
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class KeyboardViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val context = mockk<Context> {
        every { getString(any()) } answers { "label${firstArg<Int>()}" }
        every { resources } returns deviceResources(TABLET_SMALLEST_WIDTH_DP)
        every { filesDir } answers { File("build/tmp/no-files") }
    }
    private val preferences = FakePreferences()
    private val repository = BoardRepository(FakeBoardDao(), preferences, context).also { it.fileDispatcher = dispatcher }
    private val store = KeyboardLayoutStore(preferences)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the layout follows the open user`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val anna = repository.createProfile("Anna")
        val first = checkNotNull(repository.openProfileId.value)
        store.setLayout(first, KeyboardLayout.ALPHABETICAL)
        val viewModel = KeyboardViewModel(repository, store)
        backgroundScope.launch { viewModel.layout.collect {} }

        assertEquals(KeyboardLayout.ALPHABETICAL, viewModel.layout.value)

        repository.switchProfile(anna)

        assertEquals(KeyboardLayout.AZERTY, viewModel.layout.value)
    }

    @Test
    fun `the switch key writes the other layout for the open user only, once even when tapped twice`() = runTest(dispatcher) {
        repository.ensureHomeBoard()
        val anna = repository.createProfile("Anna")
        val first = checkNotNull(repository.openProfileId.value)
        repository.switchProfile(anna)
        val viewModel = KeyboardViewModel(repository, store)
        backgroundScope.launch { viewModel.layout.collect {} }

        // Both taps read the layout shown before the first write.
        viewModel.onSwitchLayout(KeyboardLayout.AZERTY)
        viewModel.onSwitchLayout(KeyboardLayout.AZERTY)

        assertEquals(KeyboardLayout.ALPHABETICAL, viewModel.layout.value)
        assertEquals(KeyboardLayout.AZERTY, store.layout(first).first())
    }
}
