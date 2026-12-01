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
    fun `the arrows wait while a move is written`() {
        assertFalse(canMoveScreens(isWorking = true, failure = null, orderBeforeMove = null, screens = before))
        assertFalse(canMoveScreens(isWorking = true, failure = ScreenFailure.NotMoved, orderBeforeMove = before, screens = before))
    }

    /** Un double appui sur « Monter » tomberait sur la ligne voisine si les flèches revenaient avant l'ordre relu. */
    @Test
    fun `after a move the arrows wait for the new order`() {
        // A new list with the same order: the board re-emits it on every change, the arrows must still wait.
        assertFalse(canMoveScreens(isWorking = false, failure = null, orderBeforeMove = before, screens = before.toList()))
        assertTrue(canMoveScreens(isWorking = false, failure = null, orderBeforeMove = before, screens = after))
    }

    @Test
    fun `a failed move gives the arrows back although the order did not change`() {
        assertTrue(canMoveScreens(isWorking = false, failure = ScreenFailure.NotMoved, orderBeforeMove = before, screens = before))
    }

    @Test
    fun `the arrows are there before any move`() {
        assertTrue(canMoveScreens(isWorking = false, failure = null, orderBeforeMove = null, screens = before))
    }
}
