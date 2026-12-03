package com.wobblebot.papotons.ui.settings

import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Screen
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreensPageTest {
    private val home = Screen(id = 1, name = "Accueil", size = BoardSize.LARGE_CELLS)
    private val house = Screen(id = 1000, name = "Maison", size = BoardSize.MEDIUM)
    private val before = listOf(home, house)
    private val after = listOf(house, home)

    @Test
    fun `the handles wait while a move is written`() {
        assertFalse(canMoveScreens(isWorking = true, orderBeforeMove = null, screens = before))
    }

    /** Un second glisser partirait des rangs d'avant si les poignées revenaient avant l'ordre relu. */
    @Test
    fun `after a move the handles wait for the new order`() {
        // A new list with the same order: the board re-emits it on every change, the handles must still wait.
        assertFalse(canMoveScreens(isWorking = false, orderBeforeMove = before, screens = before.toList()))
        assertTrue(canMoveScreens(isWorking = false, orderBeforeMove = before, screens = after))
    }

    @Test
    fun `the handles are there before any move`() {
        assertTrue(canMoveScreens(isWorking = false, orderBeforeMove = null, screens = before))
    }
}
