package com.wobblebot.papotons.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BoardSizeTest {
    @Test
    fun `a screen's size is read from its rows then its columns`() {
        assertEquals(BoardSize.LARGE_CELLS, BoardSize.ofHome(3, 4))
        assertEquals(BoardSize.MEDIUM, BoardSize.ofHome(5, 6))
        assertEquals(BoardSize.STANDARD, BoardSize.ofHome(7, 8))
        assertNull(BoardSize.ofHome(6, 5))
        assertNull(BoardSize.ofHome(4, 6))
    }

    /** Sinon deux tailles se confondraient à la lecture (une taille plus dense est prévue, MVP-13). */
    @Test
    fun `no two sizes share their home dimensions`() {
        val dimensions = BoardSize.entries.map { it.homeRowCount to it.homeColumnCount }

        assertEquals(dimensions.size, dimensions.toSet().size)
    }
}
