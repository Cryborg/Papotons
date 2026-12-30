package com.wobblebot.papotons.ui.board

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.alpha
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
import com.wobblebot.papotons.ui.theme.DISABLED_ALPHA

private const val SCRIM_ALPHA = 0.32f
private val MENU_CORNER = 16.dp
private val MENU_ELEVATION = 3.dp
internal val MENU_ENTRY_MIN_HEIGHT = 48.dp
internal val MENU_ENTRY_PADDING = 16.dp
private val MENU_ENTRY_ICON_SPACING = 12.dp

/** What the scrim covers leaves TalkBack and the keyboard focus too: only what it leaves uncovered answers. */
internal val CoveredByBarMenu: Modifier = Modifier
    .clearAndSetSemantics {}
    .focusProperties { onEnter = { cancelFocusChange() } }
    .focusGroup()

/**
 * Over what the menu covers while it is open: it takes every touch, so no cell under it ever answers.
 * [onTouched] runs once the finger is lifted, never on the press: the touch never reaches what the
 * scrim leaves behind. A bar menu keeps the no-op default (its entries stand where the child expects a cell).
 */
@Composable
internal fun BarMenuScrim(modifier: Modifier = Modifier, onTouched: () -> Unit = {}) {
    val currentOnTouched by rememberUpdatedState(onTouched)
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
            .pointerInput(Unit) {
                awaitEachGesture {
                    // A mouse passing over the scrim sends events without any press.
                    awaitFirstDown(requireUnconsumed = false).consume()
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    currentOnTouched()
                }
            },
    )
}

/**
 * The More button's menu, above the bottom bar, its right edge on More's. It rests on the bar: an entry
 * added at the top moves none of the others.
 */
@Composable
internal fun AdultMenu(isLeaveGated: Boolean, onSettingsClick: () -> Unit, onLeaveClick: () -> Unit, modifier: Modifier = Modifier) {
    BarMenu(title = stringResource(R.string.adult_bar_more), modifier = modifier) { firstEntry ->
        AdultMenuEntry(
            icon = R.drawable.ic_settings,
            label = stringResource(R.string.settings_open),
            onClick = onSettingsClick,
            modifier = Modifier.focusRequester(firstEntry),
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

/** TalkBack reads a menu opened from the bar's last button after the bar: from the button straight into it. */
internal const val READ_AFTER_THE_BAR = 1f

/** TalkBack reads a menu opened from the bar's first button before the bar, instead of after all of it. */
internal const val READ_BEFORE_THE_BAR = -1f

/** TalkBack reads a menu where it stands, between the bar it opened from and what follows. */
internal const val READ_IN_PLACE = 0f

/**
 * A menu of a bar, resting against the bar it opened from, above the scrim. It scrolls when the window is too low for
 * its entries. [content] receives the focus requester of its first entry to attach where the keyboard
 * and switch users should land, instead of searching for the menu. [traversalIndex]: where TalkBack
 * reads it, the parts it covers being hidden from it meanwhile.
 */
@Composable
internal fun BarMenu(
    title: String,
    modifier: Modifier = Modifier,
    traversalIndex: Float = READ_AFTER_THE_BAR,
    content: @Composable ColumnScope.(firstEntry: FocusRequester) -> Unit,
) {
    Surface(
        modifier = modifier.padding(BAR_PADDING).semantics {
            paneTitle = title
            // The index only sorts a traversal group, which a Surface is not.
            isTraversalGroup = true
            this.traversalIndex = traversalIndex
        },
        shape = RoundedCornerShape(MENU_CORNER),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = MENU_ELEVATION,
    ) {
        val firstEntry = remember { FocusRequester() }
        LaunchedEffect(firstEntry) { firstEntry.requestFocus() }
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .verticalScroll(rememberScrollState())
                .padding(vertical = TARGET_SPACING),
            verticalArrangement = Arrangement.spacedBy(TARGET_SPACING),
        ) {
            content(firstEntry)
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
    BarMenuEntry(onClick = onClick, modifier = modifier) {
        Icon(painterResource(icon), contentDescription = null, tint = iconTint)
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** One line of a [BarMenu], the whole line a target; greyed and silent when [enabled] is false. */
@Composable
internal fun BarMenuEntry(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = MENU_ENTRY_MIN_HEIGHT)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .padding(horizontal = MENU_ENTRY_PADDING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MENU_ENTRY_ICON_SPACING),
        content = content,
    )
}
