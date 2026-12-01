package com.wobblebot.papotons.ui.board

import androidx.annotation.DrawableRes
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
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
internal val BAR_PADDING = 8.dp
private val NAME_START_PADDING = 16.dp
private val NAME_ICON_SIZE = 18.dp
private val NAME_ICON_SPACING = 6.dp

/** At the normal font size, multiplied by the font scale; past it, the name is cut to leave room to the path. */
internal val PROFILE_NAME_MAX_WIDTH = 120.dp

/** The same, in caregiver mode, where the caregiver's name comes before the child's. */
private val CAREGIVER_NAMES_MAX_WIDTH = 200.dp

/** The name opens the people list: however full the tabs, it keeps a whole target. */
private val PROFILE_NAME_MIN_WIDTH = 48.dp
private val PROFILE_NAME_TEXT_MIN_WIDTH = 32.dp

/**
 * The bottom bar, away from the words and buttons of the sentence. On the left, the open user's name
 * (after the caregiver's in caregiver mode), which opens the people list (switch user, enter or leave
 * caregiver mode), followed by the path of the shown board (never clickable, [boardPath]) and preceded,
 * outside editing and once the board is loaded, by the child's Apps button (when they have apps) and
 * Keyboard button; in the middle, the child's screens from two, or from one with the « + » of caregiver
 * mode ([ScreenTabs]); on the right, the More button, which opens the adults' menu ([AdultMenu], drawn
 * by the screen).
 * In caregiver mode it turns amber and the person becomes a key: the adult sees the tablet must not be
 * handed back like this.
 * The tabs' place is computed, never from the name or the path: centred on the bar while they fit,
 * else right after the left reserve ([screenTabsStart]).
 * It does not reserve the hidden system navigation bar: when that comes back (swipe, dialog, keyboard)
 * it draws over the bar instead of moving the cells. In split screen, where Android does not hide it,
 * the screen reserves its place.
 */
@Composable
fun BoardAdultBar(
    profileName: String?,
    isCaregiverMode: Boolean,
    onProfileClick: () -> Unit,
    /** Who opened the caregiver mode; `null` by the calculation, or not read yet. */
    caregiverName: String? = null,
    /** Board names, from the screen to the shown board; empty until it is read. */
    boardPath: ImmutableList<String>,
    isAdultMenuOpen: Boolean,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** The user's screens; shown from two, or from one with [onAddScreen]. */
    screens: ImmutableList<Screen>,
    /** L'écran ouvert (le bas de la pile), marqué au centre. */
    selectedScreenId: Long?,
    onScreenChosen: (Long) -> Unit,
    /** Caregiver mode only: « + » after the tabs, which creates a screen. */
    onAddScreen: (() -> Unit)? = null,
    /** The child's keyboard button shows only when set: never in editing nor while the grid loads. */
    onKeyboardClick: (() -> Unit)? = null,
    isKeyboardOpen: Boolean = false,
    /** The user has apps: the Apps button has its place, even while hidden in editing. */
    hasApps: Boolean = false,
    /** The Apps button, left of the keyboard, shows only when set. */
    onAppsClick: (() -> Unit)? = null,
    isAppsMenuOpen: Boolean = false,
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
                    if (onAppsClick != null) AppsButton(isAppsMenuOpen, onAppsClick)
                    if (onKeyboardClick != null) KeyboardButton(isKeyboardOpen, onKeyboardClick)
                    // Buttons go before the name: unweighted children are measured in order, so a button
                    // declared after the capped name could be squeezed. The path takes what is left.
                    ProfileName(
                        profileName,
                        isCaregiverMode,
                        caregiverName,
                        contentColor,
                        onProfileClick,
                        Modifier.widthIn(
                            min = if (profileName != null) PROFILE_NAME_MIN_WIDTH else 0.dp,
                            max = (if (isCaregiverMode) CAREGIVER_NAMES_MAX_WIDTH else PROFILE_NAME_MAX_WIDTH) * LocalDensity.current.fontScale,
                        ),
                    )
                    if (boardPath.isNotEmpty()) BoardPath(boardPath, isAfterProfileName = profileName != null, contentColor, Modifier.weight(1f, fill = false))
                }
                val hasTabs = screens.size > 1 || (onAddScreen != null && screens.isNotEmpty())
                if (hasTabs && selectedScreenId != null) {
                    ScreenTabs(screens = screens, selectedId = selectedScreenId, onChosen = onScreenChosen, onAdd = onAddScreen)
                } else {
                    Box {}
                }
                MoreButton(isAdultMenuOpen, contentColor, onMoreClick)
            }
        },
    ) { measurables, constraints ->
        val (nameMeasurable, screensMeasurable, moreMeasurable) = measurables
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val nameStart = NAME_START_PADDING.roundToPx()
        val moreEnd = BAR_PADDING.roundToPx()
        val spacing = TARGET_SPACING.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val more = moreMeasurable.measure(loose)
        // The keyboard counts even when absent, and Apps as soon as the user has some: the tabs do not
        // move when editing starts.
        val appsReserve = if (hasApps) CHILD_BUTTON_MIN_WIDTH + TARGET_SPACING else 0.dp
        val leftReserve = nameStart + (appsReserve + CHILD_BUTTON_MIN_WIDTH + TARGET_SPACING + PROFILE_NAME_MIN_WIDTH + TARGET_SPACING).roundToPx()
        val rightReserve = spacing + more.width + moreEnd
        val screensPlaceable = screensMeasurable.measure(loose.copy(maxWidth = screenTabsRoom(width, leftReserve, rightReserve)))
        // The « + » hangs after the tabs: entering caregiver mode does not move them.
        val addReserve = if (onAddScreen != null && screensPlaceable.width > 0) (CHILD_BUTTON_MIN_WIDTH + TARGET_SPACING).roundToPx() else 0
        val screensX = screenTabsStart(width, screensPlaceable.width - addReserve, leftReserve, rightReserve + addReserve)
        val nameEnd = if (screensPlaceable.width > 0) screensX - spacing else width - rightReserve
        val name = nameMeasurable.measure(loose.copy(maxWidth = (nameEnd - nameStart).coerceAtLeast(0)))
        layout(width, height) {
            name.placeRelative(nameStart, (height - name.height) / 2)
            screensPlaceable.placeRelative(screensX, (height - screensPlaceable.height) / 2)
            more.placeRelative(width - more.width - moreEnd, (height - more.height) / 2)
        }
    }
}

/** Room left to the screen tabs between the reserved sides, in pixels. */
internal fun screenTabsRoom(barWidth: Int, leftReserve: Int, rightReserve: Int): Int =
    (barWidth - leftReserve - rightReserve).coerceAtLeast(0)

/**
 * Centred on the whole bar (its margins differ) while they fit, else against the nearer reserve, never
 * inside either.
 */
internal fun screenTabsStart(barWidth: Int, tabsWidth: Int, leftReserve: Int, rightReserve: Int): Int =
    minOf(maxOf(leftReserve, (barWidth - tabsWidth) / 2), barWidth - rightReserve - tabsWidth)

/**
 * A single stop for TalkBack, with its context, mode and action: « Utilisateur ouvert : Léo,
 * Mode utilisateur, bouton ». Live region: a change of mode or user is announced.
 * In caregiver mode, the caregiver comes first: « Marie · Léo ».
 */
@Composable
private fun ProfileName(
    profileName: String?,
    isCaregiverMode: Boolean,
    caregiverName: String?,
    contentColor: Color,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val caregiver = caregiverName ?: stringResource(R.string.adult_bar_caregiver_unnamed)
    val shownName = profileName?.let { if (isCaregiverMode) stringResource(R.string.adult_bar_caregiver_and_profile, caregiver, it) else it }
    // Opened by the calculation, no caregiver to name: the mode, read next, says it already.
    val nameDescription = profileName?.let {
        if (isCaregiverMode && caregiverName != null) {
            stringResource(R.string.adult_bar_caregiver_description, caregiverName, it)
        } else {
            stringResource(R.string.adult_bar_profile_description, it)
        }
    }
    val mode = stringResource(if (isCaregiverMode) R.string.caregiver_mode_on else R.string.caregiver_mode_off)
    val actionLabel = stringResource(if (isCaregiverMode) R.string.adult_bar_profile_caregiver_mode_action else R.string.adult_bar_profile_action)
    Layout(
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
        content = {
            if (shownName != null) {
                Icon(
                    painter = painterResource(if (isCaregiverMode) R.drawable.ic_key else R.drawable.ic_person),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(NAME_ICON_SIZE),
                )
                // One line, cut: the bar keeps its thickness even with a larger font.
                Text(
                    text = shownName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val icon = measurables.getOrNull(0)?.measure(loose)
        val iconWidth = icon?.width ?: 0
        val textStart = iconWidth + NAME_ICON_SPACING.roundToPx()
        val textRoom = constraints.maxWidth - textStart
        // A few letters and an ellipsis say nothing: the icon alone, read in full by TalkBack.
        val text = measurables.getOrNull(1)
            ?.takeIf { textRoom >= PROFILE_NAME_TEXT_MIN_WIDTH.roundToPx() }
            ?.measure(loose.copy(maxWidth = textRoom))
        val width = constraints.constrainWidth(if (text != null) textStart + text.width else iconWidth)
        val height = constraints.maxHeight
        layout(width, height) {
            if (text == null) {
                icon?.placeRelative((width - iconWidth) / 2, (height - icon.height) / 2)
            } else {
                icon?.placeRelative(0, (height - icon.height) / 2)
                text.placeRelative(textStart, (height - text.height) / 2)
            }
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
private fun MoreButton(isMenuOpen: Boolean, contentColor: Color, onClick: () -> Unit) {
    val state = stringResource(if (isMenuOpen) R.string.adult_bar_more_expanded else R.string.adult_bar_more_collapsed)
    IconButton(onClick = onClick, modifier = Modifier.semantics { stateDescription = state }) {
        Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.adult_bar_more), tint = contentColor)
    }
}

@Composable
private fun AppsButton(isOpen: Boolean, onClick: () -> Unit) {
    BarCardButton(R.drawable.ic_apps, stringResource(if (isOpen) R.string.apps_close else R.string.apps_open), isOpen, onClick)
}

@Composable
private fun KeyboardButton(isOpen: Boolean, onClick: () -> Unit) {
    BarCardButton(R.drawable.ic_keyboard, stringResource(if (isOpen) R.string.keyboard_close else R.string.keyboard_open), isOpen, onClick)
}

/** Drawn like a screen tab: filled while what it opens is open, outlined otherwise; the whole card is the target. */
@Composable
internal fun BarCardButton(@DrawableRes icon: Int, description: String, isOpen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = BoardCardShape,
        color = if (isOpen) colors.primary else colors.surface,
        contentColor = if (isOpen) colors.onPrimary else colors.onSurface,
        border = if (isOpen) null else BorderStroke(BOARD_CARD_BORDER_WIDTH, colors.outline),
        modifier = modifier
            .fillMaxHeight()
            .width(CHILD_BUTTON_MIN_WIDTH)
            // `Surface(onClick)` sets no role: TalkBack must say "button".
            .semantics { role = Role.Button },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = description)
        }
    }
}
