package com.wobblebot.papotons.ui.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wobblebot.papotons.R
import com.wobblebot.papotons.apps.InstalledApp
import com.wobblebot.papotons.domain.AppLink
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.FolderChoice
import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.domain.takeWhole
import com.wobblebot.papotons.speech.SpeechStatus
import com.wobblebot.papotons.ui.DialogSystemBars
import com.wobblebot.papotons.ui.board.CellEditorState
import com.wobblebot.papotons.ui.board.EditFailure
import com.wobblebot.papotons.ui.board.EditTarget
import com.wobblebot.papotons.ui.board.TopBarAlert
import com.wobblebot.papotons.ui.board.visibleAlerts
import com.wobblebot.papotons.ui.theme.wordCategoryBackground
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private val EDITOR_PADDING = 16.dp
private val SECTION_SPACING = 16.dp
internal val EDITOR_ITEM_SPACING = 8.dp
private val CATEGORY_SWATCH_SIZE = 16.dp
/** A Material button is only 40 dp tall: the listen button keeps a full target. */
private val LISTEN_BUTTON_MIN_HEIGHT = 48.dp
private const val MAX_SPOKEN_TEXT_LENGTH = 200

/** Bien en dessous de ce qu'une sauvegarde accepte : un texte collé ne doit jamais rendre l'export impossible. */
private const val MAX_LABEL_LENGTH = 200

private val WHITESPACE_RUN = Regex("\\s+")

private val NEW_CELL_KIND_LABELS = persistentListOf(
    NewCellKind.Word to R.string.editor_kind_word,
    NewCellKind.Folder to R.string.editor_kind_folder,
    NewCellKind.App to R.string.editor_kind_app,
)

/**
 * L'éditeur d'une case, en plein écran. Le brouillon survit à la rotation (`rememberSaveable`), rangé
 * sous l'ouverture (`state.openingId`) : après la mort du processus, il n'est jamais repris par
 * l'éditeur d'une autre case. Son ouverture, elle, vient du ViewModel (jamais restaurée hors du
 * mode accompagnant).
 */
@Composable
fun CellEditorDialog(
    state: CellEditorState,
    onSave: (CellContent, asFolder: Boolean) -> Unit,
    onDelete: () -> Unit,
    onSearchPictogram: (query: String) -> Unit,
    onRemovePictogram: () -> Unit,
    onFolderChosen: (FolderChoice?) -> Unit,
    /** `null` : l'appareil n'a pas d'appareil photo, le bouton n'est pas proposé. */
    onTakePhoto: (() -> Unit)?,
    onChoosePhoto: () -> Unit,
    onClose: () -> Unit,
    apps: EditorApps,
    speech: EditorSpeech,
) {
    key(state.openingId) {
        CellEditor(state, onSave, onDelete, onSearchPictogram, onRemovePictogram, onFolderChosen, onTakePhoto, onChoosePhoto, onClose, apps, speech)
    }
}

/** Ce que l'éditeur d'une case Appli demande à l'appareil : la liste des applis, l'autorisation de revenir. */
class EditorApps(
    val loadApps: suspend () -> ImmutableList<InstalledApp>,
    val canDrawOverlays: Boolean,
    val onAllowOverlay: () -> Unit,
)

/** Ce que l'éditeur d'une case Mot demande à la voix : faire entendre la case, et ce qui l'en empêcherait. */
class EditorSpeech(
    val status: SpeechStatus,
    val isMuted: Boolean,
    val onListen: (spoken: String) -> Unit,
)

/** Ce que la case dira : son texte parlé, ou son libellé s'il est vide, espaces ramenés comme à l'enregistrement. */
internal fun spokenTextOf(label: String, spokenText: String): String = spokenText.collapseSpaces().ifEmpty { label.collapseSpaces() }

/** Le texte parlé gardé par la case : `null` quand il est vide ou égal au libellé, la case dit alors son libellé. */
internal fun savedSpokenText(label: String, spokenText: String): String? = spokenTextOf(label, spokenText).takeIf { it != label.collapseSpaces() }

private fun String.collapseSpaces(): String = trim().replace(WHITESPACE_RUN, " ")

/** Le genre d'une nouvelle case ; une case existante garde le sien. */
private enum class NewCellKind { Word, Folder, App }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CellEditor(
    state: CellEditorState,
    onSave: (CellContent, asFolder: Boolean) -> Unit,
    onDelete: () -> Unit,
    onSearchPictogram: (query: String) -> Unit,
    onRemovePictogram: () -> Unit,
    onFolderChosen: (FolderChoice?) -> Unit,
    onTakePhoto: (() -> Unit)?,
    onChoosePhoto: () -> Unit,
    onClose: () -> Unit,
    apps: EditorApps,
    speech: EditorSpeech,
) {
    val existing = (state.target as? EditTarget.ExistingCell)?.cell
    var label by rememberSaveable { mutableStateOf(existing?.label.orEmpty()) }
    var pictogramId by rememberSaveable { mutableStateOf(existing?.pictogramId) }
    var categoryName by rememberSaveable { mutableStateOf(existing?.category?.name) }
    var photoFile by rememberSaveable { mutableStateOf(existing?.photoFile) }
    var spokenText by rememberSaveable { mutableStateOf(existing?.spokenText.orEmpty()) }
    var newKind by rememberSaveable { mutableStateOf(NewCellKind.Word) }
    var appPackage by rememberSaveable { mutableStateOf(existing?.app?.packageName) }
    var appMinutes by rememberSaveable { mutableIntStateOf(existing?.app?.minutes ?: DEFAULT_APP_MINUTES) }
    // Le nom de l'appli choisie avant : un libellé qui le vaut encore suit le changement d'appli.
    var previousAppLabel by rememberSaveable { mutableStateOf<String?>(null) }
    var isAppPickerOpen by rememberSaveable { mutableStateOf(false) }
    var isLabelMissing by rememberSaveable { mutableStateOf(false) }
    var isAppMissing by rememberSaveable { mutableStateOf(false) }
    var isDeleteConfirmOpen by rememberSaveable { mutableStateOf(false) }
    val isFolder = existing?.linkedBoardId != null || (existing == null && newKind == NewCellKind.Folder)
    val isApp = existing?.app != null || (existing == null && newKind == NewCellKind.App)
    val labelFocus = remember { FocusRequester() }
    val chosen = state.chosenPictogram
    LaunchedEffect(chosen) {
        if (chosen != null) {
            pictogramId = chosen.id
            photoFile = null
        }
    }
    val chosenPhoto = state.chosenPhoto
    LaunchedEffect(chosenPhoto) {
        if (chosenPhoto != null) {
            photoFile = chosenPhoto
            pictogramId = null
        }
    }
    val pictureActions = remember(onTakePhoto, onChoosePhoto, onSearchPictogram, onRemovePictogram) {
        PictureActions(
            onTakePhoto = onTakePhoto,
            onChoosePhoto = onChoosePhoto,
            onSearchPictogram = { onSearchPictogram(label.trim()) },
            onRemovePicture = {
                pictogramId = null
                photoFile = null
                onRemovePictogram()
            },
        )
    }

    Dialog(
        onDismissRequest = onClose,
        // Bord à bord : safeDrawingPadding tient lui-même compte des barres et du clavier.
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        DialogSystemBars()
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(EDITOR_PADDING),
                verticalArrangement = Arrangement.spacedBy(SECTION_SPACING),
            ) {
                Text(
                    text = stringResource(if (existing == null) R.string.editor_new_title else R.string.editor_edit_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                OutlinedTextField(
                    value = label,
                    // Une ligne : la case ne coupe ses mots qu'aux espaces.
                    onValueChange = { typed ->
                        label = typed.replace('\n', ' ').takeWhole(MAX_LABEL_LENGTH)
                        isLabelMissing = false
                    },
                    label = { Text(stringResource(R.string.editor_label)) },
                    singleLine = true,
                    isError = isLabelMissing,
                    supportingText = if (isLabelMissing) {
                        { Text(stringResource(R.string.editor_label_required), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(labelFocus),
                )
                if (existing == null) {
                    EditorSection(R.string.editor_kind) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
                            verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
                        ) {
                            for ((kind, text) in NEW_CELL_KIND_LABELS) {
                                FilterChip(selected = newKind == kind, onClick = { newKind = kind }, label = { Text(stringResource(text)) })
                            }
                        }
                    }
                }
                if (existing == null && newKind == NewCellKind.Folder && state.folderChoices.isNotEmpty()) {
                    FolderChoiceSection(state.folderChoices, state.chosenFolder, enabled = !state.isWriting) { choice ->
                        // Dans le geste, jamais dans un effet : un effet réécraserait le brouillon à chaque rotation.
                        if (choice != null) {
                            label = choice.name
                            pictogramId = choice.pictogramId
                            categoryName = choice.category?.name
                            photoFile = null
                            isLabelMissing = false
                        }
                        onFolderChosen(choice)
                    }
                }
                if (isApp) {
                    val appActions = remember(apps) {
                        AppSectionActions(
                            onChooseApp = { isAppPickerOpen = true },
                            onMinutesChange = { appMinutes = it },
                            onAllowOverlay = apps.onAllowOverlay,
                        )
                    }
                    AppSection(appPackage, appMinutes, isAppMissing, apps.canDrawOverlays, appActions)
                }
                // Un dossier et une case Appli ne parlent pas.
                if (!isFolder && !isApp) {
                    OutlinedTextField(
                        value = spokenText,
                        onValueChange = { typed -> spokenText = typed.replace('\n', ' ').takeWhole(MAX_SPOKEN_TEXT_LENGTH) },
                        label = { Text(stringResource(R.string.editor_spoken_text)) },
                        supportingText = { Text(stringResource(R.string.editor_spoken_text_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ListenButton(spokenTextOf(label, spokenText), speech)
                }
                PictureSection(state, pictogramId, photoFile, pictureActions)
                CategoryPicker(categoryName, onCategoryChange = { categoryName = it })
                if (state.isSharedFolder) Text(stringResource(R.string.editor_folder_shared))
                state.failure?.let { failure ->
                    Text(
                        stringResource(if (failure == EditFailure.Storage) R.string.editor_failed_storage else R.string.editor_failed_conflict),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
                    verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
                ) {
                    if (existing != null) {
                        TextButton(onClick = { isDeleteConfirmOpen = true }, enabled = !state.isWriting && !state.isImportingPhoto) {
                            Text(stringResource(R.string.editor_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = onClose, enabled = !state.isWriting) { Text(stringResource(R.string.editor_cancel)) }
                    Button(
                        onClick = {
                            val trimmed = label.collapseSpaces()
                            isLabelMissing = trimmed.isEmpty()
                            val app = appPackage?.takeIf { isApp }?.let { AppLink(it, appMinutes) }
                            isAppMissing = isApp && app == null
                            if (isLabelMissing) {
                                labelFocus.requestFocus()
                            } else if (!isAppMissing) {
                                val spoken = savedSpokenText(label, spokenText).takeIf { !isFolder && !isApp }
                                onSave(CellContent(trimmed, pictogramId, WordCategory.fromStoredName(categoryName), photoFile, spoken, app), isFolder)
                            }
                        },
                        enabled = !state.isWriting && !state.isImportingPhoto,
                    ) {
                        Text(stringResource(R.string.editor_save))
                    }
                }
            }
        }
    }
    if (isAppPickerOpen) {
        AppPickerDialog(
            loadApps = apps.loadApps,
            onChoose = { chosen ->
                val chosenLabel = chosen.label.takeWhole(MAX_LABEL_LENGTH)
                if (label.isBlank() || label == previousAppLabel) {
                    label = chosenLabel
                    isLabelMissing = false
                }
                previousAppLabel = chosenLabel
                appPackage = chosen.packageName
                isAppMissing = false
                isAppPickerOpen = false
            },
            onClose = { isAppPickerOpen = false },
        )
    }
    if (isDeleteConfirmOpen && existing != null) {
        DeleteConfirmDialog(
            label = existing.label,
            isFolder = existing.linkedBoardId != null,
            isSharedFolder = state.isSharedFolder,
            onConfirm = {
                isDeleteConfirmOpen = false
                onDelete()
            },
            onDismiss = { isDeleteConfirmOpen = false },
        )
    }
}

/** Fait entendre [spoken] sans rien enregistrer ; grisé tant qu'il est vide. Ce qui empêcherait de l'entendre se dit dessous. */
@Composable
private fun ListenButton(spoken: String, speech: EditorSpeech) {
    Column(verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING)) {
        val description = stringResource(R.string.editor_listen_description)
        OutlinedButton(
            onClick = { speech.onListen(spoken) },
            enabled = spoken.isNotEmpty(),
            modifier = Modifier
                .heightIn(min = LISTEN_BUTTON_MIN_HEIGHT)
                .semantics { contentDescription = description },
        ) {
            Icon(painterResource(R.drawable.ic_play_arrow), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.editor_listen))
        }
        listenWarning(speech.status, speech.isMuted)?.let { warning ->
            Text(
                stringResource(warning),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}

/** La cause la plus importante, dans l'ordre de l'alerte de la grille. */
@StringRes
private fun listenWarning(status: SpeechStatus, isMuted: Boolean): Int? =
    when (visibleAlerts(isBarWide = false, status, isMuted, hasLostBoards = false).firstOrNull()) {
        TopBarAlert.Speech -> if (status == SpeechStatus.LanguageMissing) R.string.editor_listen_language_missing else R.string.editor_listen_unavailable
        TopBarAlert.Muted -> R.string.editor_listen_muted
        TopBarAlert.LostBoards, null -> null
    }

@Composable
private fun DeleteConfirmDialog(label: String, isFolder: Boolean, isSharedFolder: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val confirmText = when {
        !isFolder -> R.string.editor_delete_word_confirm
        isSharedFolder -> R.string.editor_delete_shared_folder_confirm
        else -> R.string.editor_delete_folder_confirm
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = false),
        text = { Text(stringResource(confirmText, label)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.editor_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_cancel)) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryPicker(categoryName: String?, onCategoryChange: (String?) -> Unit) {
    EditorSection(R.string.editor_category) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
            verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
        ) {
            FilterChip(
                selected = categoryName == null,
                onClick = { onCategoryChange(null) },
                label = { Text(stringResource(R.string.editor_category_none)) },
            )
            for (category in WordCategory.entries) {
                FilterChip(
                    selected = categoryName == category.name,
                    onClick = { onCategoryChange(category.name) },
                    label = { Text(stringResource(category.displayName())) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(CATEGORY_SWATCH_SIZE)
                                .background(wordCategoryBackground(category), CircleShape),
                        )
                    },
                )
            }
        }
    }
}

@Composable
internal fun EditorSection(@StringRes title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        content()
    }
}

@StringRes
private fun WordCategory.displayName(): Int = when (this) {
    WordCategory.PEOPLE -> R.string.category_people
    WordCategory.VERB -> R.string.category_verb
    WordCategory.DESCRIPTOR -> R.string.category_descriptor
    WordCategory.NOUN -> R.string.category_noun
    WordCategory.SOCIAL -> R.string.category_social
    WordCategory.QUESTION -> R.string.category_question
    WordCategory.NEGATION -> R.string.category_negation
    WordCategory.LITTLE_WORD -> R.string.category_little_word
}
