package com.wobblebot.papotons.print

import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.pdf.PrintedPdfDocument
import android.util.Log
import androidx.compose.ui.geometry.Size
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.ui.board.DisplayedBoard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream

private const val TAG = "BoardPrintAdapter"
private const val MILS_PER_INCH = 1000f

/**
 * One page, [board], redrawn on each write (preview, then print) for the paper the adult picked in
 * Android's print dialog. Images are decoded and the page drawn off the main thread.
 */
internal class BoardPrintAdapter(
    private val context: Context,
    private val board: DisplayedBoard,
    private val documentName: String,
    private val decode: suspend (Picture, Size) -> Bitmap?,
) : PrintDocumentAdapter() {
    private val scope = MainScope()
    private lateinit var attributes: PrintAttributes

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal.isCanceled) {
            callback.onLayoutCancelled()
            return
        }
        attributes = newAttributes
        val info = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(1)
            .build()
        callback.onLayoutFinished(info, newAttributes != oldAttributes)
    }

    override fun onWrite(pages: Array<out PageRange>, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal, callback: WriteResultCallback) {
        if (cancellationSignal.isCanceled) {
            callback.onWriteCancelled()
            return
        }
        val pageAttributes = attributes
        // Undispatched: a cancellation right after this call still finds the job running, so it answers.
        val job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            // Any failure, not only I/O: unanswered, the print dialog waits forever.
            val failure: Throwable? = try {
                val images = board.decodedImages(paperSize(pageAttributes), decode)
                withContext(Dispatchers.Default) { write(pageAttributes, images, destination) }
                null
            } catch (exception: CancellationException) {
                callback.onWriteCancelled()
                throw exception
            } catch (throwable: Throwable) {
                throwable
            }
            when {
                failure == null -> callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                // Once cancelled, the framework closes the destination and the write fails on it.
                cancellationSignal.isCanceled -> callback.onWriteCancelled()
                else -> {
                    Log.e(TAG, "The printed page could not be written", failure)
                    callback.onWriteFailed(context.getString(R.string.print_failed))
                }
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onFinish() {
        scope.cancel()
    }

    // The whole paper, not its printable area: a cell a little larger only keeps a few more pixels.
    private fun paperSize(pageAttributes: PrintAttributes): Size {
        val paper = checkNotNull(pageAttributes.mediaSize) { "No paper size to print on" }
        return Size(paper.widthMils * POINTS_PER_INCH / MILS_PER_INCH, paper.heightMils * POINTS_PER_INCH / MILS_PER_INCH)
    }

    private fun write(pageAttributes: PrintAttributes, images: Map<Picture, Bitmap>, destination: ParcelFileDescriptor) {
        val document = PrintedPdfDocument(context, pageAttributes)
        try {
            val page = document.startPage(0)
            // The canvas starts at the printable area's corner, inside the printer's own margins.
            val content = page.info.contentRect
            page.canvas.drawBoardPage(board, images, context.getString(R.string.about_arasaac_credit), Size(content.width().toFloat(), content.height().toFloat()))
            document.finishPage(page)
            // The print framework owns the descriptor: the stream is not closed here.
            document.writeTo(FileOutputStream(destination.fileDescriptor))
        } finally {
            document.close()
        }
    }
}
