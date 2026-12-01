package com.wobblebot.papotons.apps

import androidx.datastore.preferences.core.longPreferencesKey
import com.wobblebot.papotons.data.FakePreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

private const val DAY = 20_000L
private const val LEO = 1L
private const val ANNA = 2L
private const val GAME = "com.example.game"
private const val PAINT = "org.zebra.paint"

class AppUsageStoreTest {
    private val preferences = FakePreferences()
    private val store = AppUsageStore(preferences)

    private suspend fun usedMs(profileId: Long, packageName: String, today: Long = DAY) = store.usage(profileId).first().usedMs(packageName, today)

    @Test
    fun `a launch stopped early costs only what was used`() = runTest {
        val launch = AppLaunch(LEO, GAME, DAY)

        store.reserve(launch, durationMs = 15 * MILLIS_PER_MINUTE)
        store.refund(launch, unusedMs = 6 * MILLIS_PER_MINUTE)

        assertEquals(9 * MILLIS_PER_MINUTE, usedMs(LEO, GAME))
    }

    @Test
    fun `two launches the same day add up`() = runTest {
        store.reserve(AppLaunch(LEO, GAME, DAY), durationMs = 4 * MILLIS_PER_MINUTE)
        store.reserve(AppLaunch(LEO, GAME, DAY), durationMs = 3 * MILLIS_PER_MINUTE)

        assertEquals(7 * MILLIS_PER_MINUTE, usedMs(LEO, GAME))
    }

    @Test
    fun `each user and each app has its own count`() = runTest {
        store.reserve(AppLaunch(LEO, GAME, DAY), durationMs = 4 * MILLIS_PER_MINUTE)
        store.reserve(AppLaunch(ANNA, GAME, DAY), durationMs = 9 * MILLIS_PER_MINUTE)
        store.reserve(AppLaunch(LEO, PAINT, DAY), durationMs = 2 * MILLIS_PER_MINUTE)

        assertEquals(4 * MILLIS_PER_MINUTE, usedMs(LEO, GAME))
        assertEquals(9 * MILLIS_PER_MINUTE, usedMs(ANNA, GAME))
        assertEquals(2 * MILLIS_PER_MINUTE, usedMs(LEO, PAINT))
        assertEquals(0L, usedMs(ANNA, PAINT))
    }

    @Test
    fun `the time comes back the next day, without any write`() = runTest {
        store.reserve(AppLaunch(LEO, GAME, DAY), durationMs = 4 * MILLIS_PER_MINUTE)

        assertEquals(0L, usedMs(LEO, GAME, today = DAY + 1))
    }

    @Test
    fun `a new day erases the counts of the others, and only them`() = runTest {
        val foreignKey = longPreferencesKey("boards_lost_at")
        preferences.updateData { it.toMutablePreferences().apply { set(foreignKey, 42L) } }
        store.reserve(AppLaunch(ANNA, PAINT, DAY), durationMs = 9 * MILLIS_PER_MINUTE)

        store.reserve(AppLaunch(LEO, GAME, DAY + 1), durationMs = 2 * MILLIS_PER_MINUTE)

        assertEquals(0L, usedMs(ANNA, PAINT, today = DAY))
        assertEquals(emptyMap<String, Long>(), store.usage(ANNA).first().usedMsByPackage)
        assertEquals(2 * MILLIS_PER_MINUTE, usedMs(LEO, GAME, today = DAY + 1))
        assertEquals(42L, preferences.current[foreignKey])
    }

    @Test
    fun `nothing is given back once the day is over`() = runTest {
        val yesterday = AppLaunch(LEO, GAME, DAY)
        store.reserve(yesterday, durationMs = 15 * MILLIS_PER_MINUTE)
        store.reserve(AppLaunch(LEO, GAME, DAY + 1), durationMs = 3 * MILLIS_PER_MINUTE)

        store.refund(yesterday, unusedMs = 10 * MILLIS_PER_MINUTE)

        assertEquals(3 * MILLIS_PER_MINUTE, usedMs(LEO, GAME, today = DAY + 1))
    }

    @Test
    fun `a refund after a lost reservation never goes below nothing`() = runTest {
        store.reserve(AppLaunch(LEO, PAINT, DAY), durationMs = MILLIS_PER_MINUTE)

        store.refund(AppLaunch(LEO, GAME, DAY), unusedMs = 5 * MILLIS_PER_MINUTE)

        assertEquals(0L, usedMs(LEO, GAME))
    }

    @Test
    fun `a failed write changes nothing and does not throw`() = runTest {
        store.reserve(AppLaunch(LEO, GAME, DAY), durationMs = 4 * MILLIS_PER_MINUTE)
        preferences.writeFailure = IOException("disk full")

        store.reserve(AppLaunch(LEO, GAME, DAY), durationMs = 5 * MILLIS_PER_MINUTE)
        store.refund(AppLaunch(LEO, GAME, DAY), unusedMs = MILLIS_PER_MINUTE)

        preferences.writeFailure = null
        assertEquals(4 * MILLIS_PER_MINUTE, usedMs(LEO, GAME))
    }

    @Test
    fun `an unreadable file counts no time used, rather than blocking the apps`() = runTest {
        store.reserve(AppLaunch(LEO, GAME, DAY), durationMs = 4 * MILLIS_PER_MINUTE)
        preferences.readFailure = IOException("busy")

        assertEquals(AppUsage(), store.usage(LEO).first())
    }
}
