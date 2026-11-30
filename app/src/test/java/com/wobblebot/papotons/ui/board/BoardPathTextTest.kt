package com.wobblebot.papotons.ui.board

import org.junit.Assert.assertEquals
import org.junit.Test

class BoardPathTextTest {
    @Test
    fun `a line break in a name becomes a space, so that the end of the path stays on the line`() {
        assertEquals("Fruits du jardin", singleLine("Fruits du\r\njardin"))
    }

    @Test
    fun `a name on one line is kept as it is`() {
        assertEquals("Fruits rouges", singleLine("Fruits rouges"))
    }
}
