package com.wobblebot.papotons.data.keyboard

import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.data.PREFERENCES_READ_RETRY_DELAY_MS
import com.wobblebot.papotons.domain.KeyboardLayout
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class KeyboardLayoutStoreTest {
    @Test
    fun `each user keeps their own layout, a new one starts in AZERTY`() = runTest {
        val store = KeyboardLayoutStore(FakePreferences())

        store.setLayout(profileId = 1, KeyboardLayout.ALPHABETICAL)

        assertEquals(KeyboardLayout.ALPHABETICAL, store.layout(1).first())
        assertEquals(KeyboardLayout.AZERTY, store.layout(2).first())
    }

    @Test
    fun `an unreadable file lets the child type in the default layout, then the chosen one comes back`() = runTest {
        val preferences = FakePreferences()
        val store = KeyboardLayoutStore(preferences)
        store.setLayout(profileId = 1, KeyboardLayout.ALPHABETICAL)
        preferences.readFailure = IOException("busy")
        val shown = mutableListOf<KeyboardLayout>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { store.layout(1).toList(shown) }

        assertEquals(listOf(KeyboardLayout.AZERTY), shown)

        preferences.readFailure = null
        advanceTimeBy(PREFERENCES_READ_RETRY_DELAY_MS + 1)

        assertEquals(listOf(KeyboardLayout.AZERTY, KeyboardLayout.ALPHABETICAL), shown)
    }

    @Test
    fun `a failed write changes nothing and does not throw`() = runTest {
        val preferences = FakePreferences()
        val store = KeyboardLayoutStore(preferences)
        store.setLayout(profileId = 1, KeyboardLayout.ALPHABETICAL)
        preferences.writeFailure = IOException("disk full")

        store.setLayout(profileId = 1, KeyboardLayout.AZERTY)

        assertEquals(KeyboardLayout.ALPHABETICAL, store.layout(1).first())
    }
}
