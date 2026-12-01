package com.wobblebot.papotons.ui.edit

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wobblebot.papotons.R
import com.wobblebot.papotons.apps.AppAvailability
import com.wobblebot.papotons.apps.InstalledApp
import com.wobblebot.papotons.domain.AppLink
import com.wobblebot.papotons.ui.DialogSystemBars
import com.wobblebot.papotons.ui.board.LocalAppAvailability
import com.wobblebot.papotons.ui.board.LocalAppIconLoader
import com.wobblebot.papotons.ui.board.LocalAppIcons
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Toujours un temps : pas de clavier ni de valeur à valider, des cibles de 48 dp. */
private val APP_MINUTES_CHOICES = persistentListOf(5, 10, 15, 20, 30, 45, 60)
internal const val DEFAULT_APP_MINUTES = 15
private const val ONE_HOUR_MINUTES = 60
private val APP_ICON_SIZE = 40.dp
private val APP_ROW_MIN_HEIGHT = 56.dp
private val PICKER_PADDING = 16.dp

/** Ce que la section Appli de l'éditeur montre et ce qu'elle demande. */
internal class AppSectionActions(
    val onChooseApp: () -> Unit,
    val onMinutesChange: (Int) -> Unit,
    val onAllowOverlay: () -> Unit,
)

/** La section d'une case Appli : l'appli choisie, son temps, et ce qui l'empêcherait de s'ouvrir. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppSection(packageName: String?, minutes: Int, isAppMissing: Boolean, canDrawOverlays: Boolean, actions: AppSectionActions) {
    EditorSection(R.string.editor_app) {
        OutlinedButton(onClick = actions.onChooseApp) {
            Text(stringResource(if (packageName == null) R.string.editor_app_choose else R.string.editor_app_change))
        }
        if (isAppMissing) {
            Text(
                stringResource(R.string.editor_app_required),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        if (packageName != null) {
            when (LocalAppAvailability.current(AppLink(packageName, minutes))) {
                AppAvailability.NotInstalled -> UnavailableReason(R.string.editor_app_not_installed)
                AppAvailability.KioskLocked -> UnavailableReason(R.string.editor_app_kiosk)
                AppAvailability.Available, AppAvailability.ReturnNotAllowed -> Unit
            }
        }
    }
    EditorSection(R.string.editor_app_minutes) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
            verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING),
        ) {
            for (choice in APP_MINUTES_CHOICES) {
                FilterChip(
                    selected = minutes == choice,
                    onClick = { actions.onMinutesChange(choice) },
                    label = {
                        Text(if (choice == ONE_HOUR_MINUTES) stringResource(R.string.editor_app_one_hour) else stringResource(R.string.editor_app_minutes_value, choice))
                    },
                )
            }
        }
    }
    if (!canDrawOverlays) {
        Column(verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING)) {
            Text(stringResource(R.string.editor_app_permission))
            Button(onClick = actions.onAllowOverlay) { Text(stringResource(R.string.editor_app_permission_button)) }
            Text(stringResource(R.string.editor_app_permission_fallback, stringResource(R.string.adult_bar_leave)), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun UnavailableReason(@StringRes text: Int) {
    Text(stringResource(text), color = MaterialTheme.colorScheme.error)
}

/** La liste des applis du lanceur, en plein écran ; lue hors du fil principal à l'ouverture. */
@Composable
internal fun AppPickerDialog(loadApps: suspend () -> ImmutableList<InstalledApp>, onChoose: (InstalledApp) -> Unit, onClose: () -> Unit) {
    val apps by produceState<ImmutableList<InstalledApp>?>(initialValue = null, loadApps) { value = loadApps() }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        DialogSystemBars()
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.safeDrawingPadding().padding(PICKER_PADDING)) {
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
                        verticalArrangement = Arrangement.spacedBy(EDITOR_ITEM_SPACING, Alignment.CenterVertically),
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
        horizontalArrangement = Arrangement.spacedBy(PICKER_PADDING),
    ) {
        Box(modifier = Modifier.size(APP_ICON_SIZE)) {
            val icon = LocalAppIcons.current(app.packageName)
            val load = LocalAppIconLoader.current
            LaunchedEffect(app.packageName, icon == null) { if (icon == null) load(app.packageName) }
            if (icon != null) Image(bitmap = icon, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
        Text(app.label, style = MaterialTheme.typography.bodyLarge)
    }
}
