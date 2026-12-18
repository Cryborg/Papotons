package com.wobblebot.papotons.apps

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R
import com.wobblebot.papotons.ui.board.BarMenu
import com.wobblebot.papotons.ui.board.BarMenuEntry
import com.wobblebot.papotons.ui.board.READ_BEFORE_THE_BAR

private val MENU_APP_ICON_SIZE = 32.dp

const val APPS_MENU_TEST_TAG = "apps_menu"

/**
 * The Apps button's menu, resting on the bottom bar, its left edge on the button's. One line per app:
 * its icon, its name and the time it has left today. An app that cannot open, or has no time left,
 * says so and does not answer.
 */
@Composable
fun AppsMenu(state: AppsUiState, onAppClick: (AppLink) -> Unit, modifier: Modifier = Modifier) {
    val availability = LocalAppAvailability.current
    BarMenu(title = stringResource(R.string.apps_menu_title), modifier = modifier, traversalIndex = READ_BEFORE_THE_BAR) { firstEntry ->
        val opens: (AppLink) -> Boolean = { availability(it) == AppAvailability.Available && canLaunchFor(state.remainingMs(it)) }
        // A disabled line takes no focus: the keyboard lands on the first app that opens.
        val focusedIndex = state.apps.indexOfFirst(opens).coerceAtLeast(0)
        state.apps.forEachIndexed { index, app ->
            val remainingMs = state.remainingMs(app)
            val isAvailable = availability(app) == AppAvailability.Available
            val hasTimeLeft = canLaunchFor(remainingMs)
            val status = when {
                !isAvailable -> stringResource(R.string.apps_menu_unavailable)
                !hasTimeLeft -> stringResource(R.string.apps_menu_no_time_left)
                else -> stringResource(R.string.apps_minutes_value, roundedUpMinutes(remainingMs))
            }
            BarMenuEntry(
                onClick = { onAppClick(app) },
                enabled = opens(app),
                modifier = if (index == focusedIndex) Modifier.focusRequester(firstEntry) else Modifier,
            ) {
                AppIcon(app.packageName, Modifier.size(MENU_APP_ICON_SIZE))
                // The status under the name: side by side, a long one left no room for the name at 200 %.
                Column(Modifier.weight(1f)) {
                    Text(
                        text = appName(app.packageName),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(text = status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
