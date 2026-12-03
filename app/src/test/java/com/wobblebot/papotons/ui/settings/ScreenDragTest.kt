package com.wobblebot.papotons.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenDragTest {
    /** Hauteurs inégales : une ligne passe sa voisine à la moitié de LA VOISINE, pas de la sienne. */
    private val heights = listOf(48, 96, 48)

    @Test
    fun `a row stays on its rank until it covers half its neighbor`() {
        assertEquals(0, dropIndex(heights, fromIndex = 0, offset = 0f))
        assertEquals(0, dropIndex(heights, fromIndex = 0, offset = 47f))
        assertEquals(1, dropIndex(heights, fromIndex = 0, offset = 48f))
        assertEquals(2, dropIndex(heights, fromIndex = 0, offset = 96f + 24f))
        assertEquals(1, dropIndex(heights, fromIndex = 0, offset = 96f + 23f))
    }

    @Test
    fun `a row dragged up passes its neighbors the same way`() {
        assertEquals(2, dropIndex(heights, fromIndex = 2, offset = -47f))
        assertEquals(1, dropIndex(heights, fromIndex = 2, offset = -48f))
        assertEquals(0, dropIndex(heights, fromIndex = 2, offset = -96f - 24f))
    }

    @Test
    fun `a drag past either end stops on the end`() {
        assertEquals(2, dropIndex(heights, fromIndex = 0, offset = 10_000f))
        assertEquals(0, dropIndex(heights, fromIndex = 2, offset = -10_000f))
    }

    /** Lâchée sur un autre rang, la ligne garde son décalage tant que le nouvel ordre n'est pas relu, puis plus du tout. */
    @Test
    fun `a dropped row keeps its offset only while the new order is awaited`() {
        val drag = ScreenDrag()
        drag.start(screenId = 7)
        drag.offset = 60f

        assertEquals(60f, drag.offsetOf(7, isAwaitingOrder = false))
        assertEquals(0f, drag.offsetOf(8, isAwaitingOrder = false))

        drag.isDropped = true
        assertEquals(60f, drag.offsetOf(7, isAwaitingOrder = true))
        assertEquals(0f, drag.offsetOf(7, isAwaitingOrder = false))
    }
}
