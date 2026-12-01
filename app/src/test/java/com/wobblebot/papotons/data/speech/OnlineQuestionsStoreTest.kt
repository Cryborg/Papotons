package com.wobblebot.papotons.data.speech

import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.PREFERENCES_READ_RETRY_DELAY_MS
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class OnlineQuestionsStoreTest {
    @Test
    fun `off until turned on, then on`() = runTest {
        val store = OnlineQuestionsStore(FakePreferences())

        assertFalse(store.isEnabled.first())
        assertTrue(store.setEnabled(true))

        assertTrue(store.isEnabled.first())
    }

    @Test
    fun `turned off again, it is off`() = runTest {
        val store = OnlineQuestionsStore(FakePreferences())
        store.setEnabled(true)

        assertTrue(store.setEnabled(false))

        assertFalse(store.isEnabled.first())
    }

    @Test
    fun `a failed write turning it off leaves it on`() = runTest {
        val preferences = FakePreferences()
        val store = OnlineQuestionsStore(preferences)
        store.setEnabled(true)
        preferences.writeFailure = IOException("disk full")

        assertFalse(store.setEnabled(false))

        assertTrue(store.isEnabled.first())
    }

    @Test
    fun `an unreadable file keeps questions on the device until it reads again`() = runTest {
        val preferences = FakePreferences()
        val store = OnlineQuestionsStore(preferences)
        store.setEnabled(true)
        preferences.readFailure = IOException("busy")
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.isEnabled.toList(seen) }

        assertEquals(listOf(false), seen)

        preferences.readFailure = null
        advanceTimeBy(PREFERENCES_READ_RETRY_DELAY_MS + 1)

        assertEquals(listOf(false, true), seen)
    }

    @Test
    fun `a failed write says so and changes nothing`() = runTest {
        val preferences = FakePreferences()
        val store = OnlineQuestionsStore(preferences)
        preferences.writeFailure = IOException("disk full")

        assertFalse(store.setEnabled(true))

        assertFalse(store.isEnabled.first())
    }
}
