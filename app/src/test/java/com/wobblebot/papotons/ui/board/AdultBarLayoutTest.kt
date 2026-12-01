package com.wobblebot.papotons.ui.board

import org.junit.Assert.assertEquals
import org.junit.Test

private const val LEFT_RESERVE = 128
private const val RIGHT_RESERVE = 64

class AdultBarLayoutTest {
    @Test
    fun `on a 360 dp phone the tabs get the bar less both reserves`() {
        assertEquals(168, screenTabsRoom(barWidth = 360, leftReserve = LEFT_RESERVE, rightReserve = RIGHT_RESERVE))
    }

    @Test
    fun `a bar narrower than its reserves leaves no room rather than a negative one`() {
        assertEquals(0, screenTabsRoom(barWidth = 150, leftReserve = LEFT_RESERVE, rightReserve = RIGHT_RESERVE))
    }

    @Test
    fun `short tabs on a tablet are centred on the whole bar`() {
        assertEquals(562, screenTabsStart(barWidth = 1280, tabsWidth = 156, leftReserve = LEFT_RESERVE, rightReserve = RIGHT_RESERVE))
    }

    @Test
    fun `tabs too wide to be centred start right after the left reserve`() {
        assertEquals(LEFT_RESERVE, screenTabsStart(barWidth = 360, tabsWidth = 168, leftReserve = LEFT_RESERVE, rightReserve = RIGHT_RESERVE))
    }

    @Test
    fun `with the larger reserve on the right the tabs stop before it rather than be centred`() {
        assertEquals(82, screenTabsStart(barWidth = 360, tabsWidth = 150, leftReserve = RIGHT_RESERVE, rightReserve = LEFT_RESERVE))
    }
}
