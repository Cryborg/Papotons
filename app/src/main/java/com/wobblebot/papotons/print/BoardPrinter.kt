package com.wobblebot.papotons.print

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Log
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.photo.CELL_PHOTOS_DIRECTORY
import com.wobblebot.papotons.data.pictogram.PictogramImages
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.ui.board.DisplayedBoard
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "BoardPrinter"

/**
 * Prints a grid through Android's print service (a printer, or "Save as PDF"): the app only writes
 * the page, nothing leaves it on its own (invariant 1).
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
     * Full resolution, not the halved display copy: the paper is sharper than the screen. Every image
     * on the device was checked at 1024 px at most when written. Missing or unreadable: `null`, and
     * the cell prints without it.
     */
    private suspend fun decode(picture: Picture): Bitmap? {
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
                    BitmapFactory.decodeStream(input).also { if (it == null) Log.w(TAG, "${describe(picture)} is unreadable") }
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
