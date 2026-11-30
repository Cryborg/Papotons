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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wobblebot.papotons.R
import kotlinx.coroutines.launch
import java.io.IOException

private const val TAG = "BoardSharing"
private const val PDF_MIME_TYPE = "application/pdf"

/**
 * « Partager » des Réglages : la page écrite en PDF hors du fil principal, puis le sélecteur de partage
 * d'Android. Une fois le fichier prêt, le sélecteur ne s'ouvre que si l'adulte est toujours là (écran au
 * premier plan, [isCaregiverMode]) ; sinon le partage est abandonné. Sans `FLAG_ACTIVITY_NEW_TASK` :
 * sous épinglage, le sélecteur s'ouvre dans la tâche de Papotons. Un second appui pendant l'écriture
 * est ignoré.
 */
@Composable
internal fun rememberBoardShare(
    writeSharedPdf: suspend (DisplayedBoard) -> Uri,
    isCaregiverMode: () -> Boolean,
    onOtherAppOpened: () -> Unit,
): (DisplayedBoard) -> Unit {
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val chooserTitle = stringResource(R.string.share_chooser_title)
    val currentIsCaregiverMode by rememberUpdatedState(isCaregiverMode)
    val currentOnOtherAppOpened by rememberUpdatedState(onOtherAppOpened)
    val currentWrite by rememberUpdatedState(writeSharedPdf)
    return remember(activity, lifecycle, scope, chooserTitle) {
        var isWriting = false
        share@{ board ->
            if (activity == null || isWriting) return@share
            isWriting = true
            scope.launch {
                val uri = try {
                    currentWrite(board)
                } catch (exception: IOException) {
                    Log.e(TAG, "The shared page could not be written", exception)
                    Toast.makeText(activity, R.string.share_failed, Toast.LENGTH_LONG).show()
                    null
                } finally {
                    isWriting = false
                }
                if (uri == null) return@launch
                if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || !currentIsCaregiverMode()) {
                    Log.i(TAG, "Share sheet not opened: the adult left while the page was written")
                    return@launch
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
                }
            }
        }
    }
}
