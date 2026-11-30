package com.wobblebot.papotons.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.FolderChoice
import kotlinx.collections.immutable.ImmutableList

/** « Quel dossier ? » : un nouveau, ou un dossier existant ([choices]) que la case ouvrira tel quel ; [chosen] `null` : un nouveau. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FolderChoiceSection(
    choices: ImmutableList<FolderChoice>,
    chosen: FolderChoice?,
    enabled: Boolean,
    onChoose: (FolderChoice?) -> Unit,
) {
    EditorSection(R.string.editor_folder_which) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
            verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
        ) {
            FilterChip(
                selected = chosen == null,
                onClick = { onChoose(null) },
                enabled = enabled,
                label = { Text(stringResource(R.string.editor_folder_new)) },
            )
            for (choice in choices) {
                FilterChip(
                    selected = chosen?.boardId == choice.boardId,
                    onClick = { onChoose(choice) },
                    enabled = enabled,
                    label = { Text(choiceLabel(choice)) },
                )
            }
        }
        if (chosen != null) {
            // The label, picture and category above just changed: TalkBack must say what the choice means.
            Text(stringResource(R.string.editor_folder_same_everywhere, chosen.name), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun choiceLabel(choice: FolderChoice): String {
    val screens = choice.screenNames.joinToString(separator = stringResource(R.string.names_separator))
    return if (choice.isOtherSize) {
        stringResource(R.string.editor_folder_existing_other_size, choice.name, screens, choice.rowCount, choice.columnCount)
    } else {
        stringResource(R.string.editor_folder_existing, choice.name, screens)
    }
}
