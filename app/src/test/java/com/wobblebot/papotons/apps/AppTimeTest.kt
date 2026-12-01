package com.wobblebot.papotons.apps

import com.wobblebot.papotons.domain.isValidApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTimeTest {
    private val start = 1_000_000L
    private val timer = appTimer(start, minutes = 4)

    @Test
    fun `the deadline is the chosen minutes after the start`() {
        assertEquals(start + 4 * MILLIS_PER_MINUTE, timer.deadlineMs)
    }

    @Test
    fun `time is over at the deadline, not a millisecond before`() {
        assertFalse(timer.isOver(timer.deadlineMs - 1))
        assertTrue(timer.isOver(timer.deadlineMs))
    }

    @Test
    fun `minutes left are rounded up until the last second`() {
        assertEquals(4, timer.minutesLeft(start))
        assertEquals(3, timer.minutesLeft(start + MILLIS_PER_MINUTE))
        assertEquals(3, timer.minutesLeft(start + MILLIS_PER_MINUTE + 1_000))
        assertEquals(1, timer.minutesLeft(timer.deadlineMs - 1))
        assertEquals(0, timer.minutesLeft(timer.deadlineMs))
        assertEquals(0, timer.minutesLeft(timer.deadlineMs + MILLIS_PER_MINUTE))
    }

    @Test
    fun `the ring empties with the time and stays within its bounds`() {
        assertEquals(1f, timer.remainingFraction(start), 0f)
        assertEquals(0.75f, timer.remainingFraction(start + MILLIS_PER_MINUTE), 0.0001f)
        assertEquals(0f, timer.remainingFraction(timer.deadlineMs + 1), 0f)
        assertEquals(1f, timer.remainingFraction(start - 1), 0f)
    }

    @Test
    fun `a kiosk lock wins over every other reason`() {
        assertEquals(AppAvailability.KioskLocked, appAvailability(isInstalled = false, canDrawOverlays = false, isKioskLocked = true))
    }

    @Test
    fun `an app no longer installed is unavailable even with the permission`() {
        assertEquals(AppAvailability.NotInstalled, appAvailability(isInstalled = false, canDrawOverlays = true, isKioskLocked = false))
    }

    @Test
    fun `without the overlay permission, Papotons could not come back`() {
        assertEquals(AppAvailability.ReturnNotAllowed, appAvailability(isInstalled = true, canDrawOverlays = false, isKioskLocked = false))
    }

    @Test
    fun `an installed app with the permission is available`() {
        assertEquals(AppAvailability.Available, appAvailability(isInstalled = true, canDrawOverlays = true, isKioskLocked = false))
    }

    @Test
    fun `an available app launches when no session runs`() {
        assertTrue(canLaunchApp(AppAvailability.Available, isSessionRunning = false))
    }

    @Test
    fun `an app never launches while a session runs`() {
        assertFalse(canLaunchApp(AppAvailability.Available, isSessionRunning = true))
    }

    @Test
    fun `an unavailable app never launches, whatever the reason`() {
        AppAvailability.entries.filter { it != AppAvailability.Available }.forEach { reason ->
            assertFalse(reason.name, canLaunchApp(reason, isSessionRunning = false))
        }
    }

    @Test
    fun `the apps entry shows outside edit mode, once a board is loaded, with at least one app`() {
        assertTrue(isAppsEntryShown(isEditing = false, isBoardLoaded = true, hasApps = true))
    }

    @Test
    fun `the apps entry is hidden in edit mode`() {
        assertFalse(isAppsEntryShown(isEditing = true, isBoardLoaded = true, hasApps = true))
    }

    @Test
    fun `the apps entry is hidden before the first board`() {
        assertFalse(isAppsEntryShown(isEditing = false, isBoardLoaded = false, hasApps = true))
    }

    @Test
    fun `the apps entry is hidden without any app`() {
        assertFalse(isAppsEntryShown(isEditing = false, isBoardLoaded = true, hasApps = false))
    }

    @Test
    fun `a second start while a session runs is refused and keeps the first deadline`() {
        val session = AppSession()
        assertTrue(session.start(minutes = 5, nowMs = start))
        assertFalse(session.start(minutes = 60, nowMs = start + 1))
        assertEquals(start + 5 * MILLIS_PER_MINUTE, session.timer.value?.deadlineMs)
        session.stop()
        assertNull(session.timer.value)
        assertTrue(session.start(minutes = 60, nowMs = start))
    }

    @Test
    fun `an app needs a well formed package name and minutes in bounds`() {
        assertTrue(isValidApp("com.example.game", 60))
        assertTrue(isValidApp("com.example.game", 1))
        assertFalse(isValidApp("com.example.game", 61))
        assertFalse(isValidApp("com.example.game", 0))
        assertFalse(isValidApp("game", 15))
        assertFalse(isValidApp("com.example.game'; --", 15))
        assertTrue(isValidApp("a." + "b".repeat(253), 15))
        assertFalse(isValidApp("a." + "b".repeat(254), 15))
    }
}
