package com.wobblebot.papotons.ui.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wobblebot.papotons.R
import com.wobblebot.papotons.apps.AppAvailability
import com.wobblebot.papotons.apps.InstalledApp
import com.wobblebot.papotons.domain.AppLink
import com.wobblebot.papotons.domain.DEFAULT_APP_MINUTES
import com.wobblebot.papotons.domain.MAX_APPS_PER_PROFILE
import com.wobblebot.papotons.domain.ONE_HOUR_MINUTES
import com.wobblebot.papotons.ui.DialogSystemBars
import com.wobblebot.papotons.ui.board.AppIcon
import com.wobblebot.papotons.ui.board.AppsFailure
import com.wobblebot.papotons.ui.board.AppsUiState
import com.wobblebot.papotons.ui.board.LocalAppAvailability
import com.wobblebot.papotons.ui.board.appName
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** Always a time: no keyboard nor value to check, 48 dp targets. */
private val APP_MINUTES_CHOICES = persistentListOf(5, 10, DEFAULT_APP_MINUTES, 20, 30, 45, ONE_HOUR_MINUTES)
private val APP_ICON_SIZE = 40.dp
private val APP_ROW_MIN_HEIGHT = 56.dp
private val ITEM_SPACING = 8.dp

@Immutable
data class AppsSettingsActions(
    /** The launcher's apps, read off the main thread. */
    val loadApps: suspend () -> ImmutableList<InstalledApp>,
    val onAdd: (packageName: String) -> Unit,
    val onMinutesChosen: (app: AppLink, minutes: Int) -> Unit,
    val onRemove: (packageName: String) -> Unit,
    /** Opens Android's "display over other apps" page. */
    val onAllowOverlay: () -> Unit,
)

/**
 * The apps the open user's child launches from the More menu, in the order of their page: one card per
 * app (its time, removing it), then adding one, up to [MAX_APPS_PER_PROFILE].
 */
@Composable
fun AppsSettingsPage(profileName: String, state: AppsUiState, canDrawOverlays: Boolean, actions: AppsSettingsActions) {
    var isPickerOpen by rememberSaveable { mutableStateOf(false) }
    PageExplanation(stringResource(R.string.apps_explanation, profileName))
    if (!canDrawOverlays) OverlayPermissionCard(actions.onAllowOverlay)
    for (app in state.apps) {
        AppCard(app, isEnabled = !state.isWorking, actions)
    }
    val isFull = state.apps.size >= MAX_APPS_PER_PROFILE
    AddButton(stringResource(R.string.apps_add), enabled = !state.isWorking && !isFull, onClick = { isPickerOpen = true })
    if (isFull) PageExplanation(pluralStringResource(R.plurals.apps_full, MAX_APPS_PER_PROFILE, MAX_APPS_PER_PROFILE))
    if (state.failure == AppsFailure.NotSaved) FailureText(stringResource(R.string.apps_not_saved))
    if (isPickerOpen) {
        val chosen = state.apps.map { it.packageName }.toSet()
        AppPickerDialog(
            loadApps = { actions.loadApps().filterNot { it.packageName in chosen }.toImmutableList() },
            onChoose = { app ->
                isPickerOpen = false
                actions.onAdd(app.packageName)
            },
            onClose = { isPickerOpen = false },
        )
    }
}

@Composable
private fun OverlayPermissionCard(onAllowOverlay: () -> Unit) {
    SettingsCard {
        Column(
            modifier = Modifier.padding(horizontal = ROW_HORIZONTAL_PADDING, vertical = ROW_VERTICAL_PADDING),
            verticalArrangement = Arrangement.spacedBy(ITEM_SPACING),
        ) {
            Text(stringResource(R.string.apps_permission))
            Button(onClick = onAllowOverlay) { Text(stringResource(R.string.apps_permission_button)) }
            Text(stringResource(R.string.apps_permission_fallback, stringResource(R.string.adult_bar_leave)), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppCard(app: AppLink, isEnabled: Boolean, actions: AppsSettingsActions) {
    val name = appName(app.packageName)
    SettingsCard {
        Column(
            modifier = Modifier.padding(horizontal = ROW_HORIZONTAL_PADDING, vertical = ROW_VERTICAL_PADDING),
            verticalArrangement = Arrangement.spacedBy(ITEM_SPACING),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ROW_ICON_SPACING)) {
                AppIcon(app.packageName, Modifier.size(APP_ICON_SIZE))
                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                val removeDescription = stringResource(R.string.apps_remove_description, name)
                TextButton(
                    onClick = { actions.onRemove(app.packageName) },
                    enabled = isEnabled,
                    modifier = Modifier.semantics { contentDescription = removeDescription },
                ) {
                    Text(stringResource(R.string.apps_remove))
                }
            }
            when (LocalAppAvailability.current(app)) {
                AppAvailability.NotInstalled -> UnavailableReason(R.string.apps_not_installed)
                AppAvailability.KioskLocked -> UnavailableReason(R.string.apps_kiosk)
                // The permission card, at the top of the page, already says it.
                AppAvailability.Available, AppAvailability.ReturnNotAllowed -> Unit
            }
            // Read before its chips: without the app's name, three cards read the same seven times.
            val minutesDescription = stringResource(R.string.apps_minutes_description, name)
            Text(
                stringResource(R.string.apps_minutes),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.semantics { contentDescription = minutesDescription },
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(ITEM_SPACING),
                verticalArrangement = Arrangement.spacedBy(ITEM_SPACING),
            ) {
                for (choice in APP_MINUTES_CHOICES) {
                    FilterChip(
                        selected = app.minutes == choice,
                        onClick = { actions.onMinutesChosen(app, choice) },
                        enabled = isEnabled,
                        label = {
                            Text(if (choice == ONE_HOUR_MINUTES) stringResource(R.string.apps_one_hour) else stringResource(R.string.apps_minutes_value, choice))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun UnavailableReason(@StringRes text: Int) {
    Text(stringResource(text), color = MaterialTheme.colorScheme.error)
}

/** The launcher's apps, full screen; read off the main thread when it opens. */
@Composable
private fun AppPickerDialog(loadApps: suspend () -> ImmutableList<InstalledApp>, onChoose: (InstalledApp) -> Unit, onClose: () -> Unit) {
    val apps by produceState<ImmutableList<InstalledApp>?>(initialValue = null) { value = loadApps() }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        DialogSystemBars()
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.safeDrawingPadding().padding(PAGE_PADDING)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.app_picker_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    TextButton(onClick = onClose) { Text(stringResource(R.string.app_picker_close)) }
                }
                val loaded = apps
                when {
                    loaded == null -> Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(ITEM_SPACING, Alignment.CenterVertically),
                    ) {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.app_picker_loading))
                    }
                    loaded.isEmpty() -> Text(stringResource(R.string.app_picker_empty))
                    else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(loaded, key = { it.packageName }) { app -> AppRow(app, onClick = { onChoose(app) }) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = APP_ROW_MIN_HEIGHT)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PAGE_PADDING),
    ) {
        AppIcon(app.packageName, Modifier.size(APP_ICON_SIZE))
        Text(app.label, style = MaterialTheme.typography.bodyLarge)
    }
}
