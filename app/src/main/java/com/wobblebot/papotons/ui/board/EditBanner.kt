package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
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

/**
 * « Terminer », the only visible way out of editing, stays written as long as it leaves room for a pencil (the
 * folder's title, or the screen's button beside « Terminer »): pencil, button margins and spacing make
 * the fixed part; the word grows with the font.
 */
private val WRITTEN_DONE_FIXED_WIDTH = 104.dp
private val DONE_LABEL_WIDTH = 64.dp

/** En dessous, à police normale, le titre d'un dossier n'est plus que son crayon : le nom n'y serait plus lisible. */
private val WRITTEN_FOLDER_TITLE_MIN_WIDTH = 96.dp

/**
 * À la place de la phrase en édition, dans la même barre à hauteur fixe : rien ne bouge (invariant 3).
 * [hasMoveFailed] : un déplacement de case a échoué, dit à la place du titre (la barre ne grandit pas).
 * [folderName] : le dossier ouvert, `null` sur un écran ; [onEditFolder] l'ouvre dans l'éditeur.
 * [screenName] : l'écran ouvert, `null` dans un dossier ; [onEditScreen] ouvre son nom et sa taille.
 */
@Composable
fun EditBanner(
    onDone: () -> Unit,
    onEditFolder: () -> Unit,
    folderName: String?,
    onEditScreen: () -> Unit,
    screenName: String?,
    hasMoveFailed: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
        val fontScale = LocalDensity.current.fontScale
        BannerRow(
            onDone = onDone,
            onEditFolder = onEditFolder,
            folderName = folderName,
            onEditScreen = onEditScreen,
            screenName = screenName,
            isDoneWritten = maxWidth >= WRITTEN_DONE_FIXED_WIDTH + DONE_LABEL_WIDTH * fontScale,
            hasMoveFailed = hasMoveFailed,
        )
    }
}

@Composable
private fun BannerRow(
    onDone: () -> Unit,
    onEditFolder: () -> Unit,
    folderName: String?,
    onEditScreen: () -> Unit,
    screenName: String?,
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
        // Pas dans un dossier : le crayon du titre y modifie déjà le dossier, deux crayons se confondraient.
        if (screenName != null) {
            IconButton(onClick = onEditScreen) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.screen_edit_description, screenName))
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
