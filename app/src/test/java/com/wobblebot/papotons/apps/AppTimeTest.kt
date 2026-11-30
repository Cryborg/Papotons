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
    fun `in edit mode the tap opens the editor, even for an unavailable app`() {
        assertEquals(AppTap.OpenEditor, appTapDecision(isEditing = true, isBoardLoading = true, AppAvailability.NotInstalled, isSessionRunning = true))
    }

    @Test
    fun `an available app launches when nothing else is going on`() {
        assertEquals(AppTap.Launch, appTapDecision(isEditing = false, isBoardLoading = false, AppAvailability.Available, isSessionRunning = false))
    }

    @Test
    fun `a tap is ignored while a board loads, a session runs, or the app is unavailable`() {
        assertEquals(AppTap.Ignore, appTapDecision(isEditing = false, isBoardLoading = true, AppAvailability.Available, isSessionRunning = false))
        assertEquals(AppTap.Ignore, appTapDecision(isEditing = false, isBoardLoading = false, AppAvailability.Available, isSessionRunning = true))
        assertEquals(AppTap.Ignore, appTapDecision(isEditing = false, isBoardLoading = false, AppAvailability.ReturnNotAllowed, isSessionRunning = false))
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
    fun `an app needs a package name and minutes in bounds, never on a folder`() {
        assertTrue(isValidApp(null, null, linkedBoardId = 3))
        assertTrue(isValidApp("com.example.game", 60, linkedBoardId = null))
        assertTrue(isValidApp("com.example.game", 1, linkedBoardId = null))
        assertFalse(isValidApp("com.example.game", 61, linkedBoardId = null))
        assertFalse(isValidApp("com.example.game", 0, linkedBoardId = null))
        assertFalse(isValidApp("com.example.game", null, linkedBoardId = null))
        assertFalse(isValidApp(null, 15, linkedBoardId = null))
        assertFalse(isValidApp("com.example.game", 15, linkedBoardId = 3))
        assertFalse(isValidApp("game", 15, linkedBoardId = null))
        assertFalse(isValidApp("com.example.game'; --", 15, linkedBoardId = null))
        assertFalse(isValidApp("a." + "b".repeat(254), 15, linkedBoardId = null))
    }
}
