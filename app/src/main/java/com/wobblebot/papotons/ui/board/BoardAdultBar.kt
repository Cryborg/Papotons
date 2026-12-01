package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.stateDescription
import com.wobblebot.papotons.ui.theme.CaregiverModeBackground
import com.wobblebot.papotons.ui.theme.CaregiverModeContent
import com.wobblebot.papotons.ui.theme.PapotonsLightColorScheme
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

/** The name opens the people list: however full the tabs, it keeps a whole target. */
private val PROFILE_NAME_MIN_WIDTH = 48.dp

/**
 * La barre du bas, loin des mots et des boutons de la phrase. À gauche, le prénom de l'utilisateur
 * ouvert, qui ouvre la liste des personnes (changer d'utilisateur, passer en mode accompagnant ou le
 * quitter), suivi du fil d'Ariane de la grille affichée (jamais cliquable, [boardPath]) et précédé,
 * hors édition et une fois la grille chargée, du bouton Clavier de l'enfant, loin des boutons des
 * adultes ; au centre, ses écrans quand il en a au moins deux ([ScreenTabs]) ; à droite, le
 * bouton Bureau et la roue dentée, toujours entiers.
 * En mode accompagnant, elle passe à l'ambre et la personne devient une clé : l'adulte voit qu'il
 * ne doit pas rendre la tablette ainsi.
 * Les écrans sont centrés sur la barre, quelle que soit la longueur du prénom : ils prennent au plus
 * la largeur que laissent les deux côtés à part égale, le prénom se coupe pour leur laisser la place.
 * Elle ne réserve pas la place de la barre de navigation du système, masquée : quand celle-ci revient
 * (glissement, modale, clavier), elle passe par-dessus au lieu de déplacer les cases. En écran partagé,
 * où Android ne la masque pas, l'écran lui réserve sa place.
 */
@Composable
fun BoardAdultBar(
    profileName: String?,
    isCaregiverMode: Boolean,
    onProfileClick: () -> Unit,
    /** Board names, from the screen to the shown board; empty until it is read. */
    boardPath: ImmutableList<String>,
    /** Le bouton Bureau passe par le contrôle des adultes : grisé, mais toujours touchable. */
    isLeaveGated: Boolean,
    onLeaveClick: () -> Unit,
    onSettingsClick: () -> Unit,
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
    val contentColor = if (isCaregiverMode) CaregiverModeContent else MaterialTheme.colorScheme.onSurfaceVariant
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isCaregiverMode) CaregiverModeBackground else MaterialTheme.colorScheme.surfaceVariant)
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .height(ADULT_BAR_THICKNESS),
        content = {
            // The amber is light whatever the theme: its tabs and keyboard take the light colours.
            MaterialTheme(colorScheme = if (isCaregiverMode) PapotonsLightColorScheme else MaterialTheme.colorScheme) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING)) {
                    if (onKeyboardClick != null) KeyboardButton(isKeyboardOpen, onKeyboardClick)
                    // Buttons go before the name: unweighted children are measured in order, so a button
                    // declared after the capped name could be squeezed. The path takes what is left.
                    ProfileName(
                        profileName,
                        isCaregiverMode,
                        contentColor,
                        onProfileClick,
                        Modifier.widthIn(
                            min = if (profileName != null) PROFILE_NAME_MIN_WIDTH else 0.dp,
                            max = PROFILE_NAME_MAX_WIDTH * LocalDensity.current.fontScale,
                        ),
                    )
                    if (boardPath.isNotEmpty()) BoardPath(boardPath, isAfterProfileName = profileName != null, contentColor, Modifier.weight(1f, fill = false))
                }
                if (screens.size > 1 && selectedScreenId != null) {
                    ScreenTabs(screens = screens, selectedId = selectedScreenId, onChosen = onScreenChosen)
                } else {
                    Box {}
                }
                AdultButtons(isLeaveGated, contentColor, onLeaveClick, onSettingsClick)
            }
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
        // la plus large des deux, plus un écart de cible (le dernier écran ne touche jamais le bouton
        // Bureau). À gauche, le Clavier compte même absent : les onglets ne bougent pas en édition.
        val leftMinimum = nameStart + (CHILD_BUTTON_MIN_WIDTH + TARGET_SPACING + PROFILE_NAME_MIN_WIDTH).roundToPx()
        val sideWidth = maxOf(buttons.width + buttonsEnd, leftMinimum) + TARGET_SPACING.roundToPx()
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

/**
 * Un seul arrêt pour TalkBack, avec son contexte, son mode et son action : « Utilisateur ouvert : Léo,
 * Mode utilisateur, bouton ». Région vivante : un changement de mode ou d'utilisateur s'annonce.
 */
@Composable
private fun ProfileName(
    profileName: String?,
    isCaregiverMode: Boolean,
    contentColor: Color,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nameDescription = profileName?.let { stringResource(R.string.adult_bar_profile_description, it) }
    val mode = stringResource(if (isCaregiverMode) R.string.caregiver_mode_on else R.string.caregiver_mode_off)
    val actionLabel = stringResource(if (isCaregiverMode) R.string.adult_bar_profile_caregiver_mode_action else R.string.adult_bar_profile_action)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxHeight()
            .clickable(enabled = profileName != null, onClickLabel = actionLabel, role = Role.Button, onClick = onProfileClick)
            .clearAndSetSemantics {
                if (nameDescription != null) {
                    contentDescription = nameDescription
                    stateDescription = mode
                    liveRegion = LiveRegionMode.Polite
                    role = Role.Button
                    onClick(label = actionLabel) { onProfileClick(); true }
                }
            },
    ) {
        if (profileName != null) {
            Icon(
                painter = painterResource(if (isCaregiverMode) R.drawable.ic_key else R.drawable.ic_person),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(NAME_ICON_SIZE),
            )
            Spacer(modifier = Modifier.width(NAME_ICON_SPACING))
            // Une ligne, coupée : la barre garde son épaisseur même à police agrandie.
            Text(
                text = profileName,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor,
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
private fun BoardPath(path: ImmutableList<String>, isAfterProfileName: Boolean, contentColor: Color, modifier: Modifier) {
    val names = path.map(::singleLine)
    val leading = if (isAfterProfileName) stringResource(R.string.adult_bar_path_leading) else ""
    val text = leading + names.joinToString(stringResource(R.string.adult_bar_path_separator))
    val description = stringResource(R.string.adult_bar_path_description, names.joinToString(stringResource(R.string.adult_bar_path_spoken_separator)))
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = contentColor,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.StartEllipsis,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    )
}

/** A line break in a name (imported backup) would show the start of the path instead of its end. */
internal fun singleLine(name: String): String = name.lines().joinToString(" ")

@Composable
private fun AdultButtons(isLeaveGated: Boolean, contentColor: Color, onLeaveClick: () -> Unit, onSettingsClick: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onLeaveClick) {
            Icon(
                painter = painterResource(R.drawable.ic_exit_to_app),
                contentDescription = stringResource(if (isLeaveGated) R.string.adult_bar_leave_gated else R.string.adult_bar_leave),
                // Grisé sans passer sous 3:1 : la protection se voit, l'icône reste lisible pour l'adulte.
                tint = if (isLeaveGated) MaterialTheme.colorScheme.outlineVariant else contentColor,
            )
        }
        IconButton(onClick = onSettingsClick) {
            Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_open), tint = contentColor)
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
