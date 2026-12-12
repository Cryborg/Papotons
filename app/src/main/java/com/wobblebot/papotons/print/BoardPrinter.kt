package com.wobblebot.papotons.print

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Log
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import androidx.core.content.FileProvider
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.photo.CELL_PHOTOS_DIRECTORY
import com.wobblebot.papotons.data.photo.fileProviderAuthority
import com.wobblebot.papotons.data.pictogram.PictogramImages
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.ui.board.DisplayedBoard
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "BoardPrinter"

/** In the cache, exposed by `res/xml/file_paths.xml`. */
private const val SHARED_DIRECTORY = "shared"

/** Older shared files are deleted at the next share: an app that reads its copy later than that loses it. */
private const val SHARED_FILE_MAX_AGE_MS = 60 * 60 * 1000L
private const val SHARED_PAGE_NUMBER = 1

/**
 * Prints a grid through Android's print service (a printer, or "Save as PDF"), or writes it as a PDF
 * for Android's share sheet: the app only writes the page, nothing leaves it on its own (invariant 1).
 */
@Singleton
class BoardPrinter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val pictogramImages: PictogramImages,
) {
    private val photosDirectory = File(context.filesDir, CELL_PHOTOS_DIRECTORY)

    /** Opens the print dialog for [board] over [activity], on A4 shaped like the grid; `false` if it could not open. */
    fun print(activity: Activity, board: DisplayedBoard): Boolean {
        val printManager = activity.getSystemService(PrintManager::class.java)
        if (printManager == null) {
            Log.w(TAG, "No print service on this device")
            return false
        }
        val isLandscape = prefersLandscape(rowCount = board.grid.size, columnCount = board.grid.firstOrNull()?.size ?: 0)
        val paper = if (isLandscape) PrintAttributes.MediaSize.ISO_A4.asLandscape() else PrintAttributes.MediaSize.ISO_A4.asPortrait()
        val documentName = context.getString(R.string.print_document_name, board.name)
        val job = printManager.print(documentName, BoardPrintAdapter(context, board, documentName, ::decode), PrintAttributes.Builder().setMediaSize(paper).build())
        if (job == null) Log.w(TAG, "The print dialog did not open")
        return job != null
    }

    /**
     * The printed page of [board] as a PDF of its own in the cache, readable through the app's
     * `FileProvider`. Throws when the file cannot be written, leaving no partial file.
     */
    suspend fun writeSharedPdf(board: DisplayedBoard): Uri {
        val pageSize = sharedPageSize(rowCount = board.grid.size, columnCount = board.grid.firstOrNull()?.size ?: 0)
        val images = board.decodedImages(Size(pageSize.width.toFloat(), pageSize.height.toFloat()), ::decode)
        val documentName = context.getString(R.string.print_document_name, board.name)
        val credit = context.getString(R.string.about_arasaac_credit)
        val file = withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, SHARED_DIRECTORY)
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("The shared directory could not be created")
            deleteOldSharedFiles(directory)
            val file = File(directory, sharedPdfFileName(documentName, LocalDateTime.now()))
            val document = PdfDocument()
            var isWritten = false
            try {
                val page = document.startPage(PdfDocument.PageInfo.Builder(pageSize.width, pageSize.height, SHARED_PAGE_NUMBER).create())
                page.canvas.drawBoardPage(board, images, credit, Size(pageSize.width.toFloat(), pageSize.height.toFloat()))
                document.finishPage(page)
                file.outputStream().use(document::writeTo)
                isWritten = true
            } finally {
                document.close()
                // Whatever the failure: a partial file is never shared.
                if (!isWritten && file.exists() && !file.delete()) Log.w(TAG, "A partial shared file could not be deleted")
            }
            file
        }
        return FileProvider.getUriForFile(context, fileProviderAuthority(context), file)
    }

    private fun deleteOldSharedFiles(directory: File) {
        val oldest = System.currentTimeMillis() - SHARED_FILE_MAX_AGE_MS
        directory.listFiles()?.filter { it.lastModified() < oldest }?.forEach { old ->
            if (!old.delete()) Log.w(TAG, "An old shared file could not be deleted")
        }
    }

    /**
     * Only the pixels the paper shows in a [pictureArea] of points ([printSampleSize]): every image of
     * a full grid decoded in full ran a modest tablet out of memory. Missing or unreadable: `null`, and
     * the cell prints without it.
     */
    private suspend fun decode(picture: Picture, pictureArea: Size): Bitmap? {
        val stream = try {
            open(picture)
        } catch (exception: IOException) {
            // The class only: the message holds the file's path, and logs never name a photo (CellPhotos).
            Log.w(TAG, "${describe(picture)} could not be opened: ${exception.javaClass.simpleName}")
            return null
        }
        if (stream == null) {
            Log.w(TAG, "${describe(picture)} is not on the device")
            return null
        }
        return stream.use { input ->
            withContext(Dispatchers.IO) {
                try {
                    val bytes = input.readBytes()
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val options = BitmapFactory.Options().apply { inSampleSize = printSampleSize(IntSize(bounds.outWidth, bounds.outHeight), pictureArea) }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options).also { if (it == null) Log.w(TAG, "${describe(picture)} is unreadable") }
                } catch (exception: IOException) {
                    Log.w(TAG, "${describe(picture)} could not be read: ${exception.javaClass.simpleName}")
                    null
                } catch (exception: RuntimeException) {
                    Log.w(TAG, "${describe(picture)} could not be decoded: ${exception.javaClass.simpleName}")
                    null
                } catch (error: OutOfMemoryError) {
                    Log.w(TAG, "No memory to decode ${describe(picture)}")
                    null
                }
            }
        }
    }

    private suspend fun open(picture: Picture): InputStream? = when (picture) {
        is Picture.Pictogram -> pictogramImages.open(picture.id)
        is Picture.Photo -> withContext(Dispatchers.IO) { File(photosDirectory, picture.fileName).takeIf(File::isFile)?.inputStream() }
    }

    private fun describe(picture: Picture): String = when (picture) {
        is Picture.Pictogram -> "Pictogram ${picture.id}"
        is Picture.Photo -> "A cell photo"
    }
}

/**
 * Each picture of the board decoded once, for the picture area of its cells on a page of [pageSize]
 * points; the ones [decode] could not read are left out.
 */
internal suspend fun DisplayedBoard.decodedImages(pageSize: Size, decode: suspend (Picture, Size) -> Bitmap?): Map<Picture, Bitmap> {
    val pictureSize = pictureArea(printedPage(pageSize, grid.size, grid.firstOrNull()?.size ?: 0).cell(0, 0)).size
    return grid.flatten().mapNotNull { it?.picture }.distinct()
        .mapNotNull { picture -> decode(picture, pictureSize)?.let { picture to it } }
        .toMap()
}
