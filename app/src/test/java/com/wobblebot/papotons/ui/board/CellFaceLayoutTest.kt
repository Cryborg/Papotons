package com.wobblebot.papotons.ui.board

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CellFaceLayoutTest {
    @Test
    fun `a cell twice as wide as tall puts its picture beside the label, not above`() {
        assertTrue(cellFaceLayout(DpSize(80.dp, 40.dp)).isWide)
        assertFalse(cellFaceLayout(DpSize(79.dp, 40.dp)).isWide)
    }

    @Test
    fun `the home cells of a landscape tablet keep their picture above the label`() {
        // 1280 × 800 dp moins la barre d'état, accueil 7 × 8, barres de 104 et 48 dp : cases d'environ 151 × 80 dp.
        assertFalse(cellFaceLayout(DpSize(151.dp, 80.dp)).isWide)
    }

    @Test
    fun `a grid not measured yet is not wide`() {
        assertFalse(cellFaceLayout(DpSize(0.dp, 0.dp)).isWide)
    }

    @Test
    fun `a low or narrow cell gives its margin to its content`() {
        val regular = cellFaceLayout(DpSize(56.dp, 56.dp)).contentPadding
        val low = cellFaceLayout(DpSize(100.dp, 55.dp)).contentPadding
        val narrow = cellFaceLayout(DpSize(55.dp, 100.dp)).contentPadding
        assertTrue(low < regular)
        assertTrue(narrow < regular)
    }

    @Test
    fun `a window lower than 480 dp gets the compact child bar`() {
        assertTrue(isCompactHeight(479.dp))
        assertFalse(isCompactHeight(480.dp))
    }
}
