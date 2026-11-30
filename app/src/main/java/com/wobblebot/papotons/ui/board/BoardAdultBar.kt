package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.Layout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R
import kotlinx.collections.immutable.ImmutableList
import com.wobblebot.papotons.domain.Screen

/**
 * Épaisseur fixe, la cible minimale et pas plus, comme la hauteur de la barre du haut : ce qui s'y
 * ajoutera plus tard ne doit jamais déplacer la grille. Après publication, la changer déplacerait
 * toutes les cases à l'écran (invariant 3).
 */
private val ADULT_BAR_THICKNESS = 48.dp
private val BAR_PADDING = 8.dp
private val NAME_START_PADDING = 16.dp
private val NAME_ICON_SIZE = 18.dp
private val NAME_ICON_SPACING = 6.dp

/** At the normal font size, multiplied by the font scale; past it, the name is cut to leave room to the path. */
internal val PROFILE_NAME_MAX_WIDTH = 120.dp

/**
 * La barre du bas, loin des mots et des boutons de la phrase. À gauche, le prénom de l'utilisateur
 * ouvert (pour savoir sur quelles grilles on est, jamais cliquable), suivi du fil d'Ariane de la
 * grille affichée (jamais cliquable non plus, [boardPath]) et précédé, hors édition et une fois
 * la grille chargée, du bouton Clavier de l'enfant, loin des boutons des adultes, et en édition du
 * bouton Imprimer ; au centre, ses écrans quand il en a au moins deux ([ScreenTabs]) ; à droite, le
 * bouton Bureau et la roue dentée, toujours entiers.
 * Les écrans sont centrés sur la barre, quelle que soit la longueur du prénom : ils prennent au plus
 * la largeur que laissent les deux côtés à part égale, le prénom se coupe pour leur laisser la place.
 * Elle ne réserve pas la place de la barre de navigation du système, masquée : quand celle-ci revient
 * (glissement, modale, clavier), elle passe par-dessus au lieu de déplacer les cases. En écran partagé,
 * où Android ne la masque pas, l'écran lui réserve sa place.
 */
@Composable
fun BoardAdultBar(
    profileName: String?,
    /** Board names, from the screen to the shown board; empty until it is read. */
    boardPath: ImmutableList<String>,
    /** Le bouton Bureau passe par le contrôle des adultes : grisé, mais toujours touchable. */
    isLeaveGated: Boolean,
    onLeaveClick: () -> Unit,
    onSettingsClick: () -> Unit,
    /** The print button shows only when set: in editing, behind the adults' gate. */
    onPrintClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** Les écrans de l'utilisateur ; affichés à partir de deux. */
    screens: ImmutableList<Screen>,
    /** L'écran ouvert (le bas de la pile), marqué au centre. */
    selectedScreenId: Long?,
    onScreenChosen: (Long) -> Unit,
    /** The child's keyboard button shows only when set: never in editing nor while the grid loads. */
    onKeyboardClick: (() -> Unit)? = null,
    isKeyboardOpen: Boolean = false,
) {
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .height(ADULT_BAR_THICKNESS),
        content = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING)) {
                if (onKeyboardClick != null) KeyboardButton(isKeyboardOpen, onKeyboardClick)
                if (onPrintClick != null) {
                    IconButton(onClick = onPrintClick) {
                        Icon(painterResource(R.drawable.ic_print), stringResource(R.string.print_open), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // Buttons go before the name: unweighted children are measured in order, so a button
                // declared after the capped name could be squeezed. The path takes what is left.
                ProfileName(profileName, Modifier.widthIn(max = PROFILE_NAME_MAX_WIDTH * LocalDensity.current.fontScale))
                if (boardPath.isNotEmpty()) BoardPath(boardPath, isAfterProfileName = profileName != null, Modifier.weight(1f, fill = false))
            }
            if (screens.size > 1 && selectedScreenId != null) {
                ScreenTabs(screens = screens, selectedId = selectedScreenId, onChosen = onScreenChosen)
            } else {
                Box {}
            }
            AdultButtons(isLeaveGated, onLeaveClick, onSettingsClick)
        },
    ) { measurables, constraints ->
        val (nameMeasurable, screensMeasurable, buttonsMeasurable) = measurables
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val nameStart = NAME_START_PADDING.roundToPx()
        val buttonsEnd = BAR_PADDING.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val buttons = buttonsMeasurable.measure(loose)
        // Centrés sur la barre entière (ses marges sont inégales) : autant de place de chaque côté,
        // celle des boutons, de leur marge et d'un écart de cible au moins (le dernier écran ne touche
        // jamais le bouton Bureau).
        val sideWidth = buttons.width + buttonsEnd + TARGET_SPACING.roundToPx()
        val screensPlaceable = screensMeasurable.measure(loose.copy(maxWidth = (width - 2 * sideWidth).coerceAtLeast(0)))
        val screensX = (width - screensPlaceable.width) / 2
        // Le même écart de cible que les boutons : le prénom coupé ne touche pas le premier onglet.
        val nameEnd = if (screensPlaceable.width > 0) screensX - TARGET_SPACING.roundToPx() else width - sideWidth
        val name = nameMeasurable.measure(loose.copy(maxWidth = (nameEnd - nameStart).coerceAtLeast(0)))
        layout(width, height) {
            name.placeRelative(nameStart, (height - name.height) / 2)
            screensPlaceable.placeRelative(screensX, (height - screensPlaceable.height) / 2)
            buttons.placeRelative(width - buttons.width - buttonsEnd, (height - buttons.height) / 2)
        }
    }
}

/** Un seul arrêt pour TalkBack, avec son contexte : « Utilisateur ouvert : Léo ». */
@Composable
private fun ProfileName(profileName: String?, modifier: Modifier = Modifier) {
    val nameDescription = profileName?.let { stringResource(R.string.adult_bar_profile_description, it) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.clearAndSetSemantics { if (nameDescription != null) contentDescription = nameDescription },
    ) {
        if (profileName != null) {
            Icon(
                painter = painterResource(R.drawable.ic_person),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(NAME_ICON_SIZE),
            )
            Spacer(modifier = Modifier.width(NAME_ICON_SPACING))
            // Une ligne, coupée : la barre garde son épaisseur même à police agrandie.
            Text(
                text = profileName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Cut at its start: the shown board is what one looks for. A single TalkBack stop, read without the
 * shown separator.
 */
@Composable
private fun BoardPath(path: ImmutableList<String>, isAfterProfileName: Boolean, modifier: Modifier) {
    val names = path.map(::singleLine)
    val leading = if (isAfterProfileName) stringResource(R.string.adult_bar_path_leading) else ""
    val text = leading + names.joinToString(stringResource(R.string.adult_bar_path_separator))
    val description = stringResource(R.string.adult_bar_path_description, names.joinToString(stringResource(R.string.adult_bar_path_spoken_separator)))
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.StartEllipsis,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    )
}

/** A line break in a name (imported backup) would show the start of the path instead of its end. */
internal fun singleLine(name: String): String = name.lines().joinToString(" ")

@Composable
private fun AdultButtons(isLeaveGated: Boolean, onLeaveClick: () -> Unit, onSettingsClick: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onLeaveClick) {
            Icon(
                painter = painterResource(R.drawable.ic_exit_to_app),
                contentDescription = stringResource(if (isLeaveGated) R.string.adult_bar_leave_gated else R.string.adult_bar_leave),
                // Grisé sans passer sous 3:1 : la protection se voit, l'icône reste lisible pour l'adulte.
                tint = if (isLeaveGated) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onSettingsClick) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_open), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Drawn like a screen tab: filled while the keyboard is open, outlined otherwise; the whole card is the target. */
@Composable
private fun KeyboardButton(isOpen: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(if (isOpen) R.string.keyboard_close else R.string.keyboard_open)
    Surface(
        onClick = onClick,
        shape = BoardCardShape,
        color = if (isOpen) colors.primary else colors.surface,
        contentColor = if (isOpen) colors.onPrimary else colors.onSurface,
        border = if (isOpen) null else BorderStroke(BOARD_CARD_BORDER_WIDTH, colors.outline),
        modifier = Modifier
            .fillMaxHeight()
            .width(CHILD_BUTTON_MIN_WIDTH)
            // `Surface(onClick)` sets no role: TalkBack must say "button".
            .semantics { role = Role.Button },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_keyboard), contentDescription = description)
        }
    }
}
