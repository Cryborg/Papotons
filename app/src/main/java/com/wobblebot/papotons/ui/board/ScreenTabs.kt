package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.Screen
import kotlinx.collections.immutable.ImmutableList

/** Au-delà, un nom long finit par des points de suspension : les autres écrans restent en vue. */
private val TAB_MAX_WIDTH = 200.dp
private val TAB_HORIZONTAL_PADDING = 16.dp

/**
 * The child's screens, in the bottom bar ([BoardAdultBar] places them): touching one opens that
 * screen. The open screen's ([selectedId], even from one of its folders) is filled, the others are
 * outlined. Each chip is its whole target, across the bar's full thickness, [TARGET_SPACING] from the
 * next; the row scrolls when they do not fit, and always brings the open screen into view (zoom,
 * enlarged font); a long name ends with an ellipsis. [onAdd], in caregiver mode, ends the row
 * with « + ».
 */
@Composable
fun ScreenTabs(
    screens: ImmutableList<Screen>,
    selectedId: Long,
    onChosen: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onAdd: (() -> Unit)? = null,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxHeight()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
    ) {
        for (screen in screens) {
            ScreenTab(screen.name, isSelected = screen.id == selectedId, onClick = { onChosen(screen.id) })
        }
        if (onAdd != null) BarCardButton(R.drawable.ic_add, stringResource(R.string.screen_add), isOpen = false, onClick = onAdd)
    }
}

@Composable
private fun ScreenTab(name: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val viewRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(isSelected) { if (isSelected) viewRequester.bringIntoView() }
    // La pastille est la cible, ni plus ni moins : on voit où l'appui compte.
    Surface(
        shape = BoardCardShape,
        color = if (isSelected) colors.primary else colors.surface,
        contentColor = if (isSelected) colors.onPrimary else colors.onSurface,
        border = if (isSelected) null else BorderStroke(BOARD_CARD_BORDER_WIDTH, colors.outline),
        modifier = Modifier
            .bringIntoViewRequester(viewRequester)
            .fillMaxHeight()
            .widthIn(min = CHILD_BUTTON_MIN_WIDTH, max = TAB_MAX_WIDTH)
            .clip(BoardCardShape)
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = TAB_HORIZONTAL_PADDING)) {
            // Une ligne : la barre garde son épaisseur même à police agrandie.
            Text(text = name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
