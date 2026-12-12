package com.wobblebot.papotons.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import com.wobblebot.papotons.domain.takeWhole
import com.wobblebot.papotons.ui.board.GridGeometry
import com.wobblebot.papotons.ui.board.GridSlot
import com.wobblebot.papotons.ui.board.LABEL_WEIGHT
import com.wobblebot.papotons.ui.board.PICTOGRAM_WEIGHT
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

// Lengths in PDF points (1/72 inch).
private const val PAGE_MARGIN = 28f
private const val TITLE_HEIGHT = 36f
private const val FOOTER_HEIGHT = 32f
private const val CELL_SPACING = 6f
private const val CELL_PADDING = 4f

internal const val POINTS_PER_INCH = 72f

/** Sharp on paper; beyond, a grid full of photos runs a modest tablet out of memory. */
private const val PRINTED_PIXELS_PER_INCH = 300f

/** ISO A4, rounded to whole points: what `PdfDocument` takes. */
private const val A4_SHORT_SIDE = 595
private const val A4_LONG_SIDE = 842

/** Beyond, a receiving app may cut the name; the document name is cut first, the time stays. */
private const val SHARED_NAME_MAX_LENGTH = 80
private const val PDF_EXTENSION = ".pdf"
private val SHARED_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH'h'mm ss's'")

/** Refused in a file name by Android or by the FAT of a memory card or a computer. */
private val FILE_NAME_FORBIDDEN = Regex("""[\\/:*?"<>|\p{Cntrl}]+""")

/** Where the title, each cell of a [GridGeometry] grid and the footer fall on a printed page. */
internal data class PrintedPage(val title: Rect, val footer: Rect, val gridOrigin: Offset, val grid: GridGeometry) {
    fun cell(row: Int, column: Int): Rect = Rect(gridOrigin + grid.originOf(GridSlot(row, column)), grid.cellSize)
}

/** The page for a [rowCount] × [columnCount] grid, in a drawable area of [contentSize]. */
internal fun printedPage(contentSize: Size, rowCount: Int, columnCount: Int): PrintedPage {
    val inner = Rect(Offset.Zero, contentSize).deflate(PAGE_MARGIN)
    val title = Rect(inner.left, inner.top, inner.right, inner.top + TITLE_HEIGHT)
    val footer = Rect(inner.left, inner.bottom - FOOTER_HEIGHT, inner.right, inner.bottom)
    val gridArea = Rect(inner.left, title.bottom, inner.right, footer.top)
    return PrintedPage(title, footer, gridArea.topLeft, GridGeometry(gridArea.size, rowCount, columnCount, padding = 0f, spacing = CELL_SPACING))
}

/** The picture's share of a cell, above its label: the screen's shares (`CellFace`). */
internal fun pictureArea(cell: Rect): Rect {
    val content = cell.deflate(CELL_PADDING)
    return Rect(content.left, content.top, content.right, pictureBottom(content))
}

/** Below the picture, or the whole cell for a text-only cell. */
internal fun labelArea(cell: Rect, hasPicture: Boolean): Rect {
    val content = cell.deflate(CELL_PADDING)
    return if (hasPicture) Rect(content.left, pictureBottom(content), content.right, content.bottom) else content
}

private fun pictureBottom(content: Rect) = content.top + content.height * PICTOGRAM_WEIGHT / (PICTOGRAM_WEIGHT + LABEL_WEIGHT)

/** [imageSize] scaled to fit [box] without distortion, centered in it. */
internal fun fitCentered(box: Rect, imageSize: Size): Rect {
    val scale = minOf(box.width / imageSize.width, box.height / imageSize.height)
    val fitted = imageSize * scale
    return Rect(box.center - Offset(fitted.width / 2, fitted.height / 2), fitted)
}

/**
 * The `inSampleSize` that still gives [PRINTED_PIXELS_PER_INCH] to an image of [imageSize] fitted in a
 * [pictureArea] of points: the largest power of two (the decoder rounds down to one), at least 1.
 */
internal fun printSampleSize(imageSize: IntSize, pictureArea: Size): Int {
    val fitted = fitCentered(Rect(Offset.Zero, pictureArea), imageSize.toSize()).size
    val neededWidth = fitted.width * PRINTED_PIXELS_PER_INCH / POINTS_PER_INCH
    var sampleSize = 1
    while (sampleSize * 2 <= imageSize.width && imageSize.width / (sampleSize * 2) >= neededWidth) sampleSize *= 2
    return sampleSize
}

/** Landscape when the grid is wider than tall: the paper keeps the tablet's shape. */
internal fun prefersLandscape(rowCount: Int, columnCount: Int): Boolean = columnCount > rowCount

/** The shared PDF's page, in points: A4 shaped like the grid, as the print dialog would preselect. */
internal fun sharedPageSize(rowCount: Int, columnCount: Int): IntSize =
    if (prefersLandscape(rowCount, columnCount)) IntSize(A4_LONG_SIDE, A4_SHORT_SIDE) else IntSize(A4_SHORT_SIDE, A4_LONG_SIDE)

/**
 * The shared file's name, which the receiving app shows (mail attachment, saved file): [documentName]
 * and the time, so that each share has its own file. Only characters every file system takes.
 */
internal fun sharedPdfFileName(documentName: String, time: LocalDateTime): String {
    // Counted in UTF-16 units, not code points: 80 emojis would pass the 255 bytes of a file name.
    val name = documentName.replace(FILE_NAME_FORBIDDEN, " ").trim().takeWhole(SHARED_NAME_MAX_LENGTH).trim()
    return "$name ${SHARED_TIME_FORMAT.format(time)}$PDF_EXTENSION".trim()
}
