package com.wobblebot.papotons.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val FILE_NAME_MAX_BYTES = 255

class PrintedPageTest {
    @Test
    fun `a wide grid prints in landscape, a tall one in portrait`() {
        assertTrue(prefersLandscape(rowCount = 3, columnCount = 4))
        assertFalse(prefersLandscape(rowCount = 4, columnCount = 3))
        assertFalse(prefersLandscape(rowCount = 3, columnCount = 3))
    }

    /**
     * 200 × 300 points, 2 rows × 3 columns: 28 of margin, a 36 title, a 32 footer, 6 between cells,
     * so cells of 44 × 85. Exact values: a lost margin, gap or footer moves them.
     */
    @Test
    fun `the title, every cell and the footer fall at their place`() {
        val page = printedPage(Size(200f, 300f), rowCount = 2, columnCount = 3)
        assertEquals(Rect(28f, 28f, 172f, 64f), page.title)
        assertEquals(Rect(28f, 240f, 172f, 272f), page.footer)
        assertEquals(Rect(28f, 64f, 72f, 149f), page.cell(0, 0))
        // Column 2 across, row 1 down: a swap of rows and columns lands elsewhere.
        assertEquals(Rect(128f, 155f, 172f, 240f), page.cell(1, 2))
    }

    @Test
    fun `the picture sits above the label, the label alone takes the whole cell`() {
        val cell = Rect(Offset(0f, 0f), Size(100f, 100f))
        val picture = pictureArea(cell)
        val label = labelArea(cell, hasPicture = true)
        assertEquals(picture.bottom, label.top, 0.01f)
        assertTrue(picture.height > 2 * label.height)
        assertEquals(Rect(picture.left, picture.top, picture.right, label.bottom), labelArea(cell, hasPicture = false))
    }

    @Test
    fun `a fitted image keeps its proportions, centered`() {
        val box = Rect(Offset(10f, 20f), Size(100f, 100f))
        assertEquals(Rect(Offset(10f, 45f), Size(100f, 50f)), fitCentered(box, Size(200f, 100f)))
        assertEquals(Rect(Offset(35f, 20f), Size(50f, 100f)), fitCentered(box, Size(30f, 60f)))
    }

    @Test
    fun `the shared page is A4, turned like the grid`() {
        assertEquals(IntSize(842, 595), sharedPageSize(rowCount = 3, columnCount = 4))
        assertEquals(IntSize(595, 842), sharedPageSize(rowCount = 4, columnCount = 3))
    }

    /** Asymmetric time (month 11, day 30, 14 h 05 min 09 s): a swapped field shows. */
    @Test
    fun `each shared file has the board's name and the time, without characters a file system refuses`() {
        val time = LocalDateTime.of(2026, 11, 30, 14, 5, 9)
        assertEquals("Papotons Maison 2026-11-30 14h05 09s.pdf", sharedPdfFileName("Papotons Maison", time))
        assertEquals("Papotons Moi toi 2026-11-30 14h05 09s.pdf", sharedPdfFileName("Papotons Moi/toi", time))
        assertEquals("Papotons a b 2026-11-30 14h05 09s.pdf", sharedPdfFileName("Papotons a:*?\"<>|\\b", time))
    }

    @Test
    fun `a very long board name is cut, never the time`() {
        val name = sharedPdfFileName("Papotons " + "x".repeat(200), LocalDateTime.of(2026, 11, 30, 14, 5, 9))
        assertEquals("Papotons " + "x".repeat(71) + " 2026-11-30 14h05 09s.pdf", name)
    }

    @Test
    fun `the cut never leaves half a surrogate pair`() {
        val name = sharedPdfFileName("x".repeat(79) + "🍓🍓", LocalDateTime.of(2026, 11, 30, 14, 5, 9))
        assertEquals("x".repeat(79) + " 2026-11-30 14h05 09s.pdf", name)
    }

    @Test
    fun `a name of emojis stays within the 255 bytes of a file name`() {
        val name = sharedPdfFileName("Papotons " + "🍓".repeat(200), LocalDateTime.of(2026, 11, 30, 14, 5, 9))
        assertTrue(name.encodeToByteArray().size <= FILE_NAME_MAX_BYTES)
    }

    @Test
    fun `a name made only of refused characters leaves the time alone, without a leading space`() {
        assertEquals("2026-11-30 14h05 09s.pdf", sharedPdfFileName("/:*", LocalDateTime.of(2026, 11, 30, 14, 5, 9)))
    }
}
