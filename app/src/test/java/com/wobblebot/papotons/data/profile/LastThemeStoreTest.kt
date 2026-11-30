package com.wobblebot.papotons.data.profile

import com.wobblebot.papotons.data.FakePreferences
import com.wobblebot.papotons.domain.ThemeChoice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class LastThemeStoreTest {
    @Test
    fun `the last theme written is read back, nothing before any`() = runTest {
        val store = LastThemeStore(FakePreferences())
        assertNull(store.read())

        store.write(ThemeChoice.SYSTEM)

        assertEquals(ThemeChoice.SYSTEM, store.read())
    }

    @Test
    fun `an unreadable or slow store reads nothing and never throws, a failed write changes nothing`() = runTest {
        val preferences = FakePreferences()
        val store = LastThemeStore(preferences)
        store.write(ThemeChoice.DARK)

        preferences.readFailure = IOException("busy")
        assertNull(store.read())
        preferences.readFailure = IllegalStateException("corrupted")
        assertNull(store.read())

        preferences.readFailure = null
        preferences.readGate = CompletableDeferred()
        val slowRead = async { store.read() }
        advanceTimeBy(LAST_THEME_READ_TIMEOUT_MS - 1)
        assertFalse(slowRead.isCompleted)
        advanceTimeBy(2)
        assertNull(slowRead.await())

        preferences.readGate = null
        preferences.writeFailure = IOException("disk full")
        store.write(ThemeChoice.SYSTEM)
        assertEquals(ThemeChoice.DARK, store.read())
    }
}
