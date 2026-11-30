package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R

private val BANNER_SPACING = 8.dp
private const val BANNER_MAX_LINES = 2
private val BADGE_SPACING = 6.dp

/**
 * Largeur de bannière, à police normale, en dessous de laquelle « Sauvegarde » n'est plus qu'une
 * icône : écrit, il ne laisserait plus rien au titre (téléphone, police agrandie).
 */
private val WRITTEN_BACKUP_MIN_WIDTH = 360.dp

/**
 * « Terminer », seule sortie de l'édition, reste écrit tant qu'il laisse une cible au titre, seul accès
 * à l'édition d'un dossier : crayon, icône de sauvegarde, marges du bouton et espacements font la part
 * fixe ; le mot grandit avec la police.
 */
private val WRITTEN_DONE_FIXED_WIDTH = 160.dp
private val DONE_LABEL_WIDTH = 64.dp

/** En dessous, à police normale, le titre d'un dossier n'est plus que son crayon : le nom n'y serait plus lisible. */
private val WRITTEN_FOLDER_TITLE_MIN_WIDTH = 96.dp

/**
 * À la place de la phrase en édition, dans la même barre à hauteur fixe : rien ne bouge (invariant 3).
 * [hasMoveFailed] : un déplacement de case a échoué, dit à la place du titre (la barre ne grandit pas).
 * [folderName] : le dossier ouvert, `null` sur un écran ; [onEditFolder] l'ouvre dans l'éditeur.
 */
@Composable
fun EditBanner(
    onDone: () -> Unit,
    onBackup: () -> Unit,
    onEditFolder: () -> Unit,
    hasUnsavedChanges: Boolean,
    folderName: String?,
    hasMoveFailed: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        val fontScale = LocalDensity.current.fontScale
        BannerRow(
            onDone = onDone,
            onBackup = onBackup,
            onEditFolder = onEditFolder,
            hasUnsavedChanges = hasUnsavedChanges,
            folderName = folderName,
            isBackupWritten = maxWidth >= WRITTEN_BACKUP_MIN_WIDTH * fontScale,
            isDoneWritten = maxWidth >= WRITTEN_DONE_FIXED_WIDTH + DONE_LABEL_WIDTH * fontScale,
            hasMoveFailed = hasMoveFailed,
        )
    }
}

@Composable
private fun BannerRow(
    onDone: () -> Unit,
    onBackup: () -> Unit,
    onEditFolder: () -> Unit,
    hasUnsavedChanges: Boolean,
    folderName: String?,
    isBackupWritten: Boolean,
    isDoneWritten: Boolean,
    hasMoveFailed: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxHeight(),
        horizontalArrangement = Arrangement.spacedBy(BANNER_SPACING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Court : à police agrandie, une consigne longue se couperait. Annoncé à l'entrée en édition.
        when {
            // Annoncé tout de suite : le doigt vient de lâcher la case, rien n'a bougé.
            hasMoveFailed -> Text(
                text = stringResource(R.string.edit_move_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                maxLines = BANNER_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { liveRegion = LiveRegionMode.Assertive },
            )
            // À la place du titre, qui seul cède de la largeur : un bouton de plus affamerait la barre.
            folderName != null -> FolderTitle(folderName, onEditFolder, Modifier.weight(1f))
            else -> Text(
                text = stringResource(R.string.edit_banner),
                style = MaterialTheme.typography.titleMedium,
                maxLines = BANNER_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    },
            )
        }
        // Une pastille, et ses mots pour TalkBack : la couleur seule ne dit rien.
        val unsaved = stringResource(R.string.backup_unsaved_badge)
        if (isBackupWritten) {
            OutlinedButton(onClick = onBackup) {
                Text(stringResource(R.string.backup_open))
                if (hasUnsavedChanges) {
                    Spacer(modifier = Modifier.width(BADGE_SPACING))
                    Badge(modifier = Modifier.semantics { contentDescription = unsaved })
                }
            }
        } else {
            IconButton(onClick = onBackup) {
                BadgedBox(badge = { if (hasUnsavedChanges) Badge(modifier = Modifier.semantics { contentDescription = unsaved }) }) {
                    Icon(painterResource(R.drawable.ic_save), stringResource(R.string.backup_open))
                }
            }
        }
        if (isDoneWritten) {
            Button(onClick = onDone) {
                Text(stringResource(R.string.edit_done))
            }
        } else {
            FilledIconButton(onClick = onDone) {
                Icon(painterResource(R.drawable.ic_check), stringResource(R.string.edit_done))
            }
        }
    }
}

/** Dans un dossier, le titre est le dossier : un appui l'ouvre dans l'éditeur (nom, image, suppression). */
@Composable
private fun FolderTitle(folderName: String, onClick: () -> Unit, modifier: Modifier) {
    val description = stringResource(R.string.edit_folder_description, folderName)
    // Pas de liveRegion : le titre de la grille (paneTitle) annonce déjà le dossier à l'entrée.
    val folderSemantics = Modifier.semantics {
        contentDescription = description
        heading()
    }
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.CenterStart) {
        if (maxWidth >= WRITTEN_FOLDER_TITLE_MIN_WIDTH * LocalDensity.current.fontScale) {
            TextButton(onClick = onClick, modifier = folderSemantics) {
                Icon(painterResource(R.drawable.ic_edit), contentDescription = null)
                Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                // Une ligne : avec la marge du bouton, deux lignes à police agrandie dépasseraient la barre.
                Text(
                    text = folderName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        } else {
            IconButton(onClick = onClick, modifier = folderSemantics) {
                Icon(painterResource(R.drawable.ic_edit), contentDescription = null)
            }
        }
    }
}
