package com.wobblebot.papotons.ui.edit

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.ui.board.CellEditorState
import com.wobblebot.papotons.ui.board.CellPicture
import com.wobblebot.papotons.ui.board.PhotoFailure
import com.wobblebot.papotons.ui.board.Pictogram
import com.wobblebot.papotons.ui.theme.LightCellColors

private val PICTURE_PREVIEW_SIZE = 96.dp

@Immutable
internal data class PictureActions(
    /** `null` when the device has no camera: the button is not offered. */
    val onTakePhoto: (() -> Unit)?,
    val onChoosePhoto: () -> Unit,
    val onSearchPictogram: () -> Unit,
    val onRemovePicture: () -> Unit,
)

/** [pictogramId] and [photoFile] come from the draft, which may differ from the saved cell. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PictureSection(state: CellEditorState, pictogramId: Long?, photoFile: String?, actions: PictureActions) {
    EditorSection(R.string.editor_pictogram) {
        PicturePreview(state, pictogramId, photoFile)
        if (state.isImportingPhoto) {
            // Preparing a photo can take a while: TalkBack must not stay silent.
            Text(stringResource(R.string.editor_photo_importing), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        state.photoFailure?.let { failure ->
            Text(
                stringResource(if (failure == PhotoFailure.NoPhotoApp) R.string.editor_photo_no_app else R.string.editor_photo_failed),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
            verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
        ) {
            val canPick = !state.isWriting && !state.isImportingPhoto
            actions.onTakePhoto?.let { onTakePhoto ->
                OutlinedButton(onClick = onTakePhoto, enabled = canPick) { Text(stringResource(R.string.editor_take_photo)) }
            }
            OutlinedButton(onClick = actions.onChoosePhoto, enabled = canPick) { Text(stringResource(R.string.editor_choose_photo)) }
            OutlinedButton(onClick = actions.onSearchPictogram, enabled = canPick) {
                Text(stringResource(R.string.editor_search_pictogram))
            }
            // Also shown during an import: it is the way out of an image that never loads.
            if (pictogramId != null || photoFile != null || state.isImportingPhoto) {
                TextButton(onClick = actions.onRemovePicture, enabled = !state.isWriting) {
                    Text(stringResource(R.string.editor_remove_pictogram))
                }
            }
        }
    }
}

@Composable
private fun PicturePreview(state: CellEditorState, pictogramId: Long?, photoFile: String?) {
    // Named so that TalkBack confirms a photo or a pictogram is in place once the import is over.
    val photoPreview = stringResource(R.string.editor_preview_photo)
    val pictogramPreview = stringResource(R.string.editor_preview_pictogram)
    val chosen = state.chosenPictogram
    if (photoFile == null && pictogramId == null) {
        Text(stringResource(R.string.editor_no_pictogram))
        return
    }
    // A picture on light, as in its cell: the black lines of a pictogram vanish on the dark editor.
    LightCellColors {
        Surface(modifier = Modifier.size(PICTURE_PREVIEW_SIZE), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
            when {
                photoFile != null -> CellPicture(Picture.Photo(photoFile), Modifier.fillMaxSize().semantics { contentDescription = photoPreview })
                // Not stored on the device yet: show the search result's image.
                chosen != null && chosen.id == pictogramId -> Image(bitmap = chosen.image, contentDescription = pictogramPreview, modifier = Modifier.fillMaxSize())
                pictogramId != null -> Pictogram(pictogramId, Modifier.fillMaxSize().semantics { contentDescription = pictogramPreview })
            }
        }
    }
}
