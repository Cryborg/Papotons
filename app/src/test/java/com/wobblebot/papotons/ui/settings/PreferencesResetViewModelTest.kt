package com.wobblebot.papotons.ui.settings

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.PREFERENCES_RESET
import com.wobblebot.papotons.data.PreferencesReset
import com.wobblebot.papotons.data.PreferencesResetRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesResetViewModelTest {
    private val settings = FakePreferences(mutablePreferencesOf(PREFERENCES_RESET to true))
    private val caregivers = FakePreferences(mutablePreferencesOf(PREFERENCES_RESET to true))
    private val viewModel by lazy { PreferencesResetViewModel(PreferencesResetRepository(settings, caregivers)) }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `each acknowledgement removes the notice shown, one after the other`() = runTest {
        backgroundScope.launch { viewModel.reset.collect {} }
        runCurrent()
        assertEquals(PreferencesReset.Caregivers, viewModel.reset.value)

        viewModel.onAcknowledge(PreferencesReset.Caregivers)
        assertEquals(PreferencesReset.Settings, viewModel.reset.value)

        viewModel.onAcknowledge(PreferencesReset.Settings)
        assertEquals(PreferencesReset.None, viewModel.reset.value)
    }

    @Test
    fun `the notice acknowledged is the one drawn, not the one now current`() = runTest {
        backgroundScope.launch { viewModel.reset.collect {} }
        runCurrent()

        viewModel.onAcknowledge(PreferencesReset.Settings)

        assertEquals(PreferencesReset.Caregivers, viewModel.reset.value)
        assertNull(settings.current[PREFERENCES_RESET])
        assertEquals(true, caregivers.current[PREFERENCES_RESET])
    }

    @Test
    fun `a failed acknowledgement keeps the notice`() = runTest {
        backgroundScope.launch { viewModel.reset.collect {} }
        runCurrent()
        caregivers.writeFailure = IOException("full")

        viewModel.onAcknowledge(PreferencesReset.Caregivers)

        assertEquals(PreferencesReset.Caregivers, viewModel.reset.value)
    }
}
