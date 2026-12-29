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
        assertEquals(BoardSize.SMALL_CELLS, BoardSize.ofHome(9, 10))
        assertEquals(BoardSize.TINY_CELLS, BoardSize.ofHome(11, 12))
        assertNull(BoardSize.ofHome(6, 5))
        assertNull(BoardSize.ofHome(4, 6))
    }

    @Test
    fun `a new user starts on the medium size below 600 dp, on the standard one from there`() {
        assertEquals(BoardSize.MEDIUM, BoardSize.forNewProfile(599))
        assertEquals(BoardSize.STANDARD, BoardSize.forNewProfile(600))
    }

    /** Décision du 2026-12-04 : les tailles denses n'ont pas de vocabulaire de base, et leurs dossiers ont les dimensions de l'écran. */
    @Test
    fun `the dense sizes have no core vocabulary and folders as big as their home`() {
        assertEquals(setOf(BoardSize.SMALL_CELLS, BoardSize.TINY_CELLS), BoardSize.entries.filter { it.homeBoardId == null }.toSet())
        for (size in listOf(BoardSize.SMALL_CELLS, BoardSize.TINY_CELLS)) {
            assertEquals("$size", size.homeRowCount to size.homeColumnCount, size.folderRowCount to size.folderColumnCount)
        }
    }

    /** Sinon deux tailles se confondraient à la lecture. */
    @Test
    fun `no two sizes share their home dimensions`() {
        val dimensions = BoardSize.entries.map { it.homeRowCount to it.homeColumnCount }

        assertEquals(dimensions.size, dimensions.toSet().size)
    }
}
