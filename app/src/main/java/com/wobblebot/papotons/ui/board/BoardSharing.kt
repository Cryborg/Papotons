package com.wobblebot.papotons.ui.board

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.wobblebot.papotons.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val TAG = "BoardSharing"
private const val PDF_MIME_TYPE = "application/pdf"

/**
 * "Share" in Settings: the page written as a PDF off the main thread, then Android's share sheet. Once
 * the file is ready, the sheet waits for the app to be back in front, then opens only if the caregiver
 * mode still is ([isCaregiverMode]); otherwise the share is dropped. No `FLAG_ACTIVITY_NEW_TASK`: when
 * pinned, the sheet opens in Papotons' task. A tap while writing, or while the sheet opens
 * ([isOtherAppOpen]), is ignored: two sheets would pile up.
 */
@Composable
internal fun rememberBoardShare(
    writeSharedPdf: suspend (DisplayedBoard) -> Uri,
    isCaregiverMode: () -> Boolean,
    isOtherAppOpen: () -> Boolean,
    onOtherAppOpened: () -> Unit,
): (DisplayedBoard) -> Unit {
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val chooserTitle = stringResource(R.string.share_chooser_title)
    val currentIsCaregiverMode by rememberUpdatedState(isCaregiverMode)
    val currentIsOtherAppOpen by rememberUpdatedState(isOtherAppOpen)
    val currentOnOtherAppOpened by rememberUpdatedState(onOtherAppOpened)
    val currentWrite by rememberUpdatedState(writeSharedPdf)
    return remember(activity, lifecycle, scope, chooserTitle) {
        var isWriting = false
        share@{ board ->
            if (activity == null || isWriting || currentIsOtherAppOpen()) {
                Log.i(TAG, "Share tap ignored: a page is being written or the share sheet is open")
                return@share
            }
            isWriting = true
            scope.launch {
                val uri = try {
                    currentWrite(board)
                } catch (exception: CancellationException) {
                    Log.i(TAG, "Share dropped: the screen was recreated while the page was written")
                    throw exception
                } catch (throwable: Throwable) {
                    // Any failure, not only I/O: the adult must know nothing will open. The class only:
                    // a file message would carry the board name.
                    Log.e(TAG, "The shared page could not be written: ${throwable.javaClass.simpleName}")
                    Toast.makeText(activity, R.string.share_failed, Toast.LENGTH_LONG).show()
                    null
                } finally {
                    isWriting = false
                }
                if (uri == null) return@launch
                // A passing pause (notification shade, call) waits; a real departure has ended the mode by then.
                lifecycle.withResumed {
                    if (!currentIsCaregiverMode()) {
                        Log.i(TAG, "Share sheet not opened: the adult left while the page was written")
                        return@withResumed
                    }
                    val send = Intent(Intent.ACTION_SEND)
                        .setType(PDF_MIME_TYPE)
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    try {
                        activity.startActivity(Intent.createChooser(send, chooserTitle))
                        currentOnOtherAppOpened()
                    } catch (exception: ActivityNotFoundException) {
                        Log.w(TAG, "No share sheet", exception)
                        Toast.makeText(activity, R.string.share_no_app, Toast.LENGTH_LONG).show()
                    } catch (exception: RuntimeException) {
                        // A refused start (SecurityException...) must not crash the app the child speaks with.
                        Log.e(TAG, "The share sheet could not open: ${exception.javaClass.simpleName}")
                        Toast.makeText(activity, R.string.share_no_app, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }
}
