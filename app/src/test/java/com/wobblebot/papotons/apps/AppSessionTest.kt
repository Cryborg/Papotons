package com.wobblebot.papotons.apps

import com.wobblebot.papotons.data.FakePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import java.io.IOException

private const val START = 1_000_000L
private val LAUNCH = AppLaunch(profileId = 1, packageName = "com.example.game", day = 20_000)

@OptIn(ExperimentalCoroutinesApi::class)
class AppSessionTest {
    private val preferences = FakePreferences()
    private val store = AppUsageStore(preferences)
    // After setMain: the session's scope reads the main dispatcher when it is built.
    private val session by lazy { AppSession(store) }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private suspend fun usedMs() = store.usage(LAUNCH.profileId).first().usedMs(LAUNCH.packageName, LAUNCH.day)

    @Test
    fun `a second start while a session runs is refused, keeps the first deadline and counts nothing more`() = runTest {
        assertTrue(session.start(LAUNCH, durationMs = 5 * MILLIS_PER_MINUTE, nowMs = START))
        assertFalse(session.start(LAUNCH, durationMs = 60 * MILLIS_PER_MINUTE, nowMs = START + 1))
        assertEquals(START + 5 * MILLIS_PER_MINUTE, session.timer.value?.deadlineMs)
        assertEquals(5 * MILLIS_PER_MINUTE, usedMs())
        session.stop(START)
        assertNull(session.timer.value)
        assertTrue(session.start(LAUNCH, durationMs = 60 * MILLIS_PER_MINUTE, nowMs = START))
    }

    @Test
    fun `the whole time is counted at the launch, the unused part comes back at the stop`() = runTest {
        session.start(LAUNCH, durationMs = 15 * MILLIS_PER_MINUTE, nowMs = START)

        assertEquals(15 * MILLIS_PER_MINUTE, usedMs())

        session.stop(nowMs = START + 4 * MILLIS_PER_MINUTE)

        assertEquals(4 * MILLIS_PER_MINUTE, usedMs())
    }

    @Test
    fun `a launch that fails at once costs nothing`() = runTest {
        session.start(LAUNCH, durationMs = 15 * MILLIS_PER_MINUTE, nowMs = START)
        session.stop(nowMs = START)

        assertEquals(0L, usedMs())
    }

    @Test
    fun `a second stop gives nothing back twice`() = runTest {
        session.start(LAUNCH, durationMs = 15 * MILLIS_PER_MINUTE, nowMs = START)
        session.stop(nowMs = START + 4 * MILLIS_PER_MINUTE)
        session.stop(nowMs = START + 4 * MILLIS_PER_MINUTE)

        assertEquals(4 * MILLIS_PER_MINUTE, usedMs())
    }

    @Test
    fun `a session stopped past its deadline keeps the whole time`() = runTest {
        session.start(LAUNCH, durationMs = 15 * MILLIS_PER_MINUTE, nowMs = START)
        session.stop(nowMs = START + 20 * MILLIS_PER_MINUTE)

        assertEquals(15 * MILLIS_PER_MINUTE, usedMs())
    }

    /** Six minutes counted by an earlier launch stay counted when the next reservation is lost. */
    @Test
    fun `a launch whose reservation failed gives nothing back`() = runTest {
        session.start(LAUNCH, durationMs = 6 * MILLIS_PER_MINUTE, nowMs = START)
        session.stop(nowMs = START + 6 * MILLIS_PER_MINUTE)
        preferences.writeFailure = IOException("disk full")
        session.start(LAUNCH, durationMs = 4 * MILLIS_PER_MINUTE, nowMs = START)
        preferences.writeFailure = null

        session.stop(nowMs = START + MILLIS_PER_MINUTE)

        assertEquals(6 * MILLIS_PER_MINUTE, usedMs())
    }
}
