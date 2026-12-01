package com.wobblebot.papotons.ui.board

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R

private const val SCRIM_ALPHA = 0.32f
private val MENU_CORNER = 16.dp
private val MENU_ELEVATION = 3.dp
private val MENU_ENTRY_MIN_HEIGHT = 48.dp
private val MENU_ENTRY_PADDING = 16.dp
private val MENU_ENTRY_ICON_SPACING = 12.dp

/** What the scrim covers leaves TalkBack and the keyboard focus too: only the bottom bar and the menu answer. */
internal val CoveredByAdultMenu: Modifier = Modifier
    .clearAndSetSemantics {}
    .focusProperties { onEnter = { cancelFocusChange() } }
    .focusGroup()

/** The More button's description is also the menu's title: both name the entries it holds. */
@StringRes
internal fun adultMenuTitle(hasAppsEntry: Boolean): Int = if (hasAppsEntry) R.string.adult_bar_more_with_apps else R.string.adult_bar_more

/**
 * Over the top bar and the grid while the menu is open: it takes every touch and closes nothing, so
 * no entry of the menu ever stands where the child expects a cell that would answer.
 */
@Composable
internal fun AdultMenuScrim(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
            .pointerInput(Unit) {
                awaitEachGesture {
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            },
    )
}

/**
 * The More button's menu, above the bottom bar, its right edge on More's. It rests on the bar: an entry
 * added at the top moves none of the others.
 */
@Composable
internal fun AdultMenu(
    isLeaveGated: Boolean,
    /** `null`: no Apps entry (editing, no app, board still loading). */
    onAppsClick: (() -> Unit)?,
    onSettingsClick: () -> Unit,
    onLeaveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(adultMenuTitle(hasAppsEntry = onAppsClick != null))
    Surface(
        modifier = modifier.padding(BAR_PADDING).semantics {
            paneTitle = title
            // Drawn above the bar but read after it: TalkBack goes from More straight into its menu. The
            // index only sorts a traversal group, which a Surface is not.
            isTraversalGroup = true
            traversalIndex = 1f
        },
        shape = RoundedCornerShape(MENU_CORNER),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = MENU_ELEVATION,
    ) {
        Column(
            modifier = Modifier.padding(vertical = TARGET_SPACING).width(IntrinsicSize.Max),
            verticalArrangement = Arrangement.spacedBy(TARGET_SPACING),
        ) {
            // Keyboard and switch users land in the menu instead of searching for it.
            val firstEntry = remember { FocusRequester() }
            LaunchedEffect(firstEntry) { firstEntry.requestFocus() }
            // On top, far from Bureau: the only entry for the child.
            if (onAppsClick != null) {
                AdultMenuEntry(
                    icon = R.drawable.ic_apps,
                    label = stringResource(R.string.apps_page_title),
                    onClick = onAppsClick,
                    modifier = Modifier.focusRequester(firstEntry),
                )
            }
            AdultMenuEntry(
                icon = R.drawable.ic_settings,
                label = stringResource(R.string.settings_open),
                onClick = onSettingsClick,
                modifier = if (onAppsClick == null) Modifier.focusRequester(firstEntry) else Modifier,
            )
            val gatedState = stringResource(R.string.adult_bar_leave_gated_state)
            AdultMenuEntry(
                icon = R.drawable.ic_exit_to_app,
                label = stringResource(R.string.adult_bar_leave),
                onClick = onLeaveClick,
                // Greyed without going under 3:1: the gate shows, the icon stays readable for the adult.
                iconTint = if (isLeaveGated) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = if (isLeaveGated) Modifier.semantics { stateDescription = gatedState } else Modifier,
            )
        }
    }
}

@Composable
private fun AdultMenuEntry(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MENU_ENTRY_MIN_HEIGHT)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = MENU_ENTRY_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MENU_ENTRY_ICON_SPACING),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = iconTint)
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}
