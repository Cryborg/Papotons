package com.wobblebot.papotons.apps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.wobblebot.papotons.R
import com.wobblebot.papotons.ui.board.BOARD_CARD_BORDER_WIDTH
import com.wobblebot.papotons.ui.board.BoardCardShape
import com.wobblebot.papotons.ui.board.CELL_SPACING
import com.wobblebot.papotons.ui.board.CellFace
import com.wobblebot.papotons.ui.board.GRID_PADDING
import com.wobblebot.papotons.ui.board.LocalAppAvailability
import com.wobblebot.papotons.ui.board.LocalAppLabels
import kotlinx.collections.immutable.ImmutableList

const val APPS_PAGE_TEST_TAG = "apps_page"

/** The launcher's name, or the package of an app that is no longer installed. */
@Composable
internal fun appName(packageName: String): String = LocalAppLabels.current(packageName) ?: packageName

/**
 * The user's apps, in place of the grid, in the order of their list, row by row. An unavailable tile
 * carries its mark and does not open.
 */
@Composable
fun AppsPage(apps: ImmutableList<AppLink>, onAppClick: (AppLink) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(GRID_PADDING),
        verticalArrangement = Arrangement.spacedBy(CELL_SPACING),
    ) {
        for (row in 0 until APPS_PAGE_ROWS) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CELL_SPACING)) {
                for (column in 0 until APPS_PAGE_COLUMNS) {
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        apps.getOrNull(row * APPS_PAGE_COLUMNS + column)?.let { app -> AppTile(app, onClick = { onAppClick(app) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTile(app: AppLink, onClick: () -> Unit) {
    val name = appName(app.packageName)
    val isAvailable = LocalAppAvailability.current(app) == AppAvailability.Available
    val unavailableDescription = stringResource(R.string.apps_tile_unavailable_description, name)
    Surface(
        onClick = onClick,
        enabled = isAvailable,
        modifier = Modifier
            .fillMaxSize()
            // Surface(onClick) sets no role: TalkBack would not say "button".
            .semantics {
                role = Role.Button
                if (!isAvailable) contentDescription = unavailableDescription
            },
        shape = BoardCardShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(BOARD_CARD_BORDER_WIDTH, MaterialTheme.colorScheme.outline),
    ) {
        CellFace(name, picture = null, app = app)
    }
}
