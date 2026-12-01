package com.wobblebot.papotons.apps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTimeTest {
    private val start = 1_000_000L
    private val timer = appTimer(start, durationMs = 4 * MILLIS_PER_MINUTE)

    @Test
    fun `the deadline is the given time after the start`() {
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
    fun `an available app launches when no session runs and time is left`() {
        assertTrue(canLaunchApp(AppAvailability.Available, isSessionRunning = false, remainingMs = MILLIS_PER_MINUTE))
    }

    @Test
    fun `an app never launches while a session runs`() {
        assertFalse(canLaunchApp(AppAvailability.Available, isSessionRunning = true, remainingMs = MILLIS_PER_MINUTE))
    }

    @Test
    fun `an unavailable app never launches, whatever the reason`() {
        AppAvailability.entries.filter { it != AppAvailability.Available }.forEach { reason ->
            assertFalse(reason.name, canLaunchApp(reason, isSessionRunning = false, remainingMs = MILLIS_PER_MINUTE))
        }
    }

    @Test
    fun `an app no longer launches with less than a minute left today`() {
        assertFalse(canLaunchApp(AppAvailability.Available, isSessionRunning = false, remainingMs = MILLIS_PER_MINUTE - 1))
    }

    @Test
    fun `the time left is the daily time minus what was used, never below nothing`() {
        assertEquals(11 * MILLIS_PER_MINUTE, remainingMs(minutes = 15, usedMs = 4 * MILLIS_PER_MINUTE))
        assertEquals(0L, remainingMs(minutes = 15, usedMs = 20 * MILLIS_PER_MINUTE))
    }

    @Test
    fun `the time left shows rounded up`() {
        assertEquals(1, roundedUpMinutes(1))
        assertEquals(1, roundedUpMinutes(MILLIS_PER_MINUTE))
        assertEquals(2, roundedUpMinutes(MILLIS_PER_MINUTE + 1))
        assertEquals(0, roundedUpMinutes(0))
    }

    @Test
    fun `the apps button shows outside edit mode, once a board is loaded, with at least one app`() {
        assertTrue(isAppsButtonShown(isEditing = false, isBoardLoaded = true, hasApps = true))
    }

    @Test
    fun `the apps button is hidden in edit mode`() {
        assertFalse(isAppsButtonShown(isEditing = true, isBoardLoaded = true, hasApps = true))
    }

    @Test
    fun `the apps button is hidden before the first board`() {
        assertFalse(isAppsButtonShown(isEditing = false, isBoardLoaded = false, hasApps = true))
    }

    @Test
    fun `the apps button is hidden without any app`() {
        assertFalse(isAppsButtonShown(isEditing = false, isBoardLoaded = true, hasApps = false))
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
