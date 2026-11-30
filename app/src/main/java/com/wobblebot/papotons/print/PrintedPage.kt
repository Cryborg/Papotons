package com.wobblebot.papotons.print

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.wobblebot.papotons.ui.board.GridGeometry
import com.wobblebot.papotons.ui.board.GridSlot
import com.wobblebot.papotons.ui.board.LABEL_WEIGHT
import com.wobblebot.papotons.ui.board.PICTOGRAM_WEIGHT

// Lengths in PDF points (1/72 inch).
private const val PAGE_MARGIN = 28f
private const val TITLE_HEIGHT = 36f
private const val FOOTER_HEIGHT = 32f
private const val CELL_SPACING = 6f
private const val CELL_PADDING = 4f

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

/** Landscape when the grid is wider than tall: the paper keeps the tablet's shape. */
internal fun prefersLandscape(rowCount: Int, columnCount: Int): Boolean = columnCount > rowCount
