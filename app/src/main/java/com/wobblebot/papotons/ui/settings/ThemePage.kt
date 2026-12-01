package com.wobblebot.papotons.ui.settings

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.ThemeChoice

/**
 * The themes offered on [sdkInt]. Before Android 10 the system has no dark theme to follow: « Comme
 * la tablette » would always be light. Still listed when it is [saved] (a backup from a newer
 * tablet), so that the saved choice shows checked.
 */
internal fun offeredThemes(sdkInt: Int, saved: ThemeChoice): List<ThemeChoice> =
    if (sdkInt >= Build.VERSION_CODES.Q || saved == ThemeChoice.SYSTEM) ThemeChoice.entries else ThemeChoice.entries - ThemeChoice.SYSTEM

/** The open user's theme: choosing applies it at once, Settings included. */
@Composable
fun ThemePage(state: ProfilesUiState, onChosen: (profileId: Long, theme: ThemeChoice) -> Unit) {
    val profile = state.openProfile() ?: return
    PageExplanation(stringResource(R.string.theme_explanation))
    SettingsCard(modifier = Modifier.selectableGroup()) {
        offeredThemes(Build.VERSION.SDK_INT, profile.theme).forEachIndexed { index, theme ->
            if (index > 0) SettingsDivider()
            RadioChoiceRow(
                title = stringResource(theme.title),
                summary = stringResource(R.string.theme_system_summary).takeIf { theme == ThemeChoice.SYSTEM },
                isChosen = theme == profile.theme,
                isEnabled = !state.isWorking,
                onChosen = { onChosen(profile.id, theme) },
                onPreview = null,
            )
        }
    }
    if (state.failure == ProfileFailure.ThemeNotSaved) FailureText(stringResource(ProfileFailure.ThemeNotSaved.message))
}

/** Also the summary of the Theme row on the Settings home. */
@get:StringRes
internal val ThemeChoice.title: Int
    get() = when (this) {
        ThemeChoice.LIGHT -> R.string.theme_light
        ThemeChoice.DARK -> R.string.theme_dark
        ThemeChoice.SYSTEM -> R.string.theme_system
    }
