package com.wobblebot.papotons.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.withTranslation
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.ui.board.DisplayedBoard
import com.wobblebot.papotons.ui.board.cellBackground
import com.wobblebot.papotons.ui.theme.PapotonsLightColorScheme

// Sizes in PDF points (1/72 inch).
private const val TITLE_TEXT_SIZE = 20f
private const val FOOTER_TEXT_SIZE = 7f
private const val LABEL_MAX_TEXT_SIZE = 16f
private const val TEXT_ONLY_LABEL_MAX_TEXT_SIZE = 24f
private const val LABEL_MIN_TEXT_SIZE = 6f
private const val TEXT_SIZE_STEP = 0.5f
// Font size over line height: a size that fills its box would touch the cell's edges.
private const val TEXT_HEIGHT_SHARE = 0.75f
private const val CELL_CORNER_RADIUS = 6f
private const val CELL_BORDER_WIDTH = 0.75f
private const val FOLDER_BORDER_WIDTH = 2.5f

/**
 * Draws [board] on a page of [size]: its name, every slot at its stored position (an empty one as a
 * bare outline), and [credit] at the foot. A cell whose picture is missing from [images] keeps the
 * room of its picture, empty, as on screen before decoding.
 */
internal fun Canvas.drawBoardPage(board: DisplayedBoard, images: Map<Picture, Bitmap>, credit: String, size: Size) {
    val rowCount = board.grid.size
    val columnCount = board.grid.firstOrNull()?.size ?: 0
    val page = printedPage(size, rowCount, columnCount)
    val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = PapotonsLightColorScheme.onSurface.toArgb() }
    drawFittedLine(board.name, page.title, TITLE_TEXT_SIZE, TextPaint(textPaint).apply { typeface = Typeface.DEFAULT_BOLD }, Paint.Align.LEFT)
    for ((row, cells) in board.grid.withIndex()) {
        for ((column, cell) in cells.withIndex()) {
            val box = page.cell(row, column)
            if (cell == null) drawEmptySlot(box) else drawCell(cell, box, cell.picture?.let(images::get), textPaint)
        }
    }
    drawFooter(credit, page.footer, TextPaint(textPaint).apply { textSize = FOOTER_TEXT_SIZE })
}

private fun Canvas.drawEmptySlot(box: Rect) {
    drawOutline(box, CELL_BORDER_WIDTH, PapotonsLightColorScheme.outlineVariant.toArgb())
}

private fun Canvas.drawCell(cell: Cell, box: Rect, image: Bitmap?, textPaint: TextPaint) {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cellBackground(cell, PapotonsLightColorScheme).toArgb() }
    drawRoundRect(box.toAndroidRectF(), CELL_CORNER_RADIUS, CELL_CORNER_RADIUS, fill)
    val isFolder = cell.linkedBoardId != null
    drawOutline(box, if (isFolder) FOLDER_BORDER_WIDTH else CELL_BORDER_WIDTH, PapotonsLightColorScheme.outline.toArgb())
    if (image != null) {
        val target = fitCentered(pictureArea(box), Size(image.width.toFloat(), image.height.toFloat()))
        drawBitmap(image, null, target.toAndroidRectF(), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    val hasPicture = cell.picture != null
    drawFittedLine(cell.label, labelArea(box, hasPicture), if (hasPicture) LABEL_MAX_TEXT_SIZE else TEXT_ONLY_LABEL_MAX_TEXT_SIZE, textPaint, Paint.Align.CENTER)
}

/** Inside [box]: a thick folder border must not eat into the next cell. */
private fun Canvas.drawOutline(box: Rect, width: Float, color: Int) {
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        this.color = color
    }
    drawRoundRect(box.deflate(width / 2).toAndroidRectF(), CELL_CORNER_RADIUS, CELL_CORNER_RADIUS, stroke)
}

/** One line, shrunk to fit [box] down to a floor, then cut with an ellipsis. */
private fun Canvas.drawFittedLine(text: String, box: Rect, maxTextSize: Float, paint: TextPaint, align: Paint.Align) {
    val linePaint = TextPaint(paint).apply {
        textAlign = align
        textSize = minOf(maxTextSize, box.height * TEXT_HEIGHT_SHARE)
        while (textSize > LABEL_MIN_TEXT_SIZE && measureText(text) > box.width) textSize -= TEXT_SIZE_STEP
    }
    val shown = TextUtils.ellipsize(text, linePaint, box.width, TextUtils.TruncateAt.END).toString()
    val x = if (align == Paint.Align.CENTER) box.center.x else box.left
    val baseline = box.center.y - (linePaint.descent() + linePaint.ascent()) / 2
    drawText(shown, x, baseline, linePaint)
}

/** Wrapped, never cut: the license asks for the whole credit. */
private fun Canvas.drawFooter(credit: String, box: Rect, paint: TextPaint) {
    val layout = StaticLayout.Builder.obtain(credit, 0, credit.length, paint, box.width.toInt().coerceAtLeast(0))
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .build()
    withTranslation(box.left, box.bottom - layout.height) { layout.draw(this) }
}
