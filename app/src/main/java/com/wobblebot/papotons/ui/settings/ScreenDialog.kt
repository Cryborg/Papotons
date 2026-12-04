package com.wobblebot.papotons.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.wobblebot.papotons.R
import com.wobblebot.papotons.data.profile.normalizedProfileName
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Screen
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap

private val FIELD_SPACING = 8.dp

/** Ce que la modale d'écran crée ou modifie. */
sealed interface ScreenDialogTarget {
    /** Un nouvel écran, taille présélectionnée [initialSize]. */
    data class New(val initialSize: BoardSize) : ScreenDialogTarget

    /**
     * [size] `null`: unknown size, none checked. [blockedSizes]: the sizes where it would not fit, `null` while
     * they are read (none can be chosen yet).
     */
    data class Existing(val name: String, val size: BoardSize?, val blockedSizes: ImmutableMap<BoardSize, String>?) : ScreenDialogTarget
}

/**
 * Créer un écran vide (nom, taille) ou en modifier un (nom, taille). Rien n'est sauvé (`remember`), comme la modale des utilisateurs : une
 * rotation la ferme, et aucun brouillon ne revient après la mort du processus. Le corps défile : nom,
 * tailles et clavier ouvert sur un téléphone couché ne tiennent pas d'un coup.
 */
@Composable
fun ScreenDialog(
    target: ScreenDialogTarget,
    onSave: (name: String, size: BoardSize?) -> Unit,
    onClose: () -> Unit,
) {
    val existing = target as? ScreenDialogTarget.Existing
    val focusManager = LocalFocusManager.current
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var size by remember {
        mutableStateOf(
            when (target) {
                is ScreenDialogTarget.New -> target.initialSize
                is ScreenDialogTarget.Existing -> target.size
            }
        )
    }
    var isNameMissing by remember { mutableStateOf(false) }
    val save = {
        val normalized = normalizedProfileName(name)
        isNameMissing = normalized.isEmpty()
        if (!isNameMissing) onSave(normalized, size)
    }
    AlertDialog(
        onDismissRequest = onClose,
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(if (existing == null) R.string.screen_new_title else R.string.screen_edit_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(FIELD_SPACING), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (existing == null) Text(stringResource(R.string.screen_new_explanation), style = MaterialTheme.typography.bodyMedium)
                NameField(
                    name = name,
                    onNameChange = {
                        name = it
                        isNameMissing = false
                    },
                    label = stringResource(R.string.screen_name),
                    missingMessage = stringResource(R.string.screen_name_missing),
                    isMissing = isNameMissing,
                    capitalization = KeyboardCapitalization.Sentences,
                    // À la création, Entrée ferme le clavier et découvre les tailles : rien n'est créé sans les avoir vues.
                    onDone = if (existing != null) save else { { focusManager.clearFocus() } },
                )
                Text(stringResource(R.string.settings_board_size), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                if (existing == null) {
                    BoardSizeChoice(selected = size, onChosen = { size = it })
                } else {
                    Text(stringResource(R.string.screen_size_explanation), style = MaterialTheme.typography.bodyMedium)
                    BoardSizeChoice(
                        selected = size,
                        onChosen = { size = it },
                        blocked = existing.blockedSizes ?: persistentMapOf(),
                        isEnabled = existing.blockedSizes != null,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = save) { Text(stringResource(if (existing == null) R.string.screen_create else R.string.screen_save)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.screen_cancel)) }
        },
    )
}

/**
 * Name and size of [screen], from the Settings or the edit banner; the sizes where it would not fit are greyed
 * once read. [onEdit] runs only when something changed, [size] `null` when the size stays.
 */
@Composable
internal fun EditScreenDialog(
    screen: Screen,
    onEdit: (screenId: Long, name: String, size: BoardSize?) -> Unit,
    loadBlockedSizes: suspend (screenId: Long) -> Map<BoardSize, String>,
    onClose: () -> Unit,
) {
    val blockedSizes by produceState<ImmutableMap<BoardSize, String>?>(null) {
        value = loadBlockedSizes(screen.id).filterKeys { it != screen.size }.toImmutableMap()
    }
    ScreenDialog(
        target = ScreenDialogTarget.Existing(screen.name, screen.size, blockedSizes),
        onSave = { name, size ->
            onClose()
            val newSize = size?.takeIf { it != screen.size }
            if (name != screen.name || newSize != null) onEdit(screen.id, name, newSize)
        },
        onClose = onClose,
    )
}

@Preview
@Composable
private fun NewScreenDialogPreview() {
    ScreenDialog(target = ScreenDialogTarget.New(BoardSize.STANDARD), onSave = { _, _ -> }, onClose = {})
}
