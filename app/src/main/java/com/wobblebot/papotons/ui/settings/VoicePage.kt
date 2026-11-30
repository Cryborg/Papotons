package com.wobblebot.papotons.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.wobblebot.papotons.R
import com.wobblebot.papotons.speech.VoiceGender
import com.wobblebot.papotons.speech.VoiceOption
import com.wobblebot.papotons.ui.board.TARGET_SPACING
import kotlinx.collections.immutable.ImmutableList
import java.util.Locale

@Immutable
data class VoiceActions(
    /** `null` : la voix automatique. */
    val onChosen: (profileId: Long, voiceName: String?) -> Unit,
    val onPreview: (voiceName: String?) -> Unit,
)

/**
 * La voix de l'utilisateur ouvert : la voix automatique, puis les voix locales de la langue, numérotées.
 * Toucher une ligne choisit la voix ; « Écouter » la fait entendre sans la choisir. Une voix choisie
 * qui n'est plus installée laisse « Automatique » coché, ce que dit une phrase : c'est ce qui parle.
 * Sans voix listée, la voix n'est pas prête : rien à écouter, et rien ne dit qu'une voix choisie
 * manque (aucune case cochée pour elle).
 */
@Composable
fun VoicePage(state: ProfilesUiState, voices: ImmutableList<VoiceOption>, actions: VoiceActions) {
    val profile = state.openProfile() ?: return
    val chosen = profile.voiceName?.takeIf { name -> voices.any { it.name == name } }
    val isChosenUnknown = profile.voiceName != null && voices.isEmpty()
    PageExplanation(stringResource(R.string.voice_explanation))
    SettingsCard(modifier = Modifier.selectableGroup()) {
        VoiceRow(
            title = stringResource(R.string.voice_automatic),
            summary = stringResource(R.string.voice_automatic_summary),
            isChosen = chosen == null && !isChosenUnknown,
            isEnabled = !state.isWorking,
            onChosen = { actions.onChosen(profile.id, null) },
            onPreview = { actions.onPreview(null) }.takeIf { voices.isNotEmpty() },
        )
        voices.forEachIndexed { index, voice ->
            SettingsDivider()
            VoiceRow(
                title = stringResource(R.string.voice_numbered, index + 1),
                summary = voiceSummary(voice),
                isChosen = voice.name == chosen,
                isEnabled = !state.isWorking,
                onChosen = { actions.onChosen(profile.id, voice.name) },
                onPreview = { actions.onPreview(voice.name) },
            )
        }
    }
    when {
        voices.isEmpty() -> PageExplanation(stringResource(R.string.voice_none_available))
        profile.voiceName != null && chosen == null -> PageExplanation(stringResource(R.string.voice_chosen_missing))
    }
    if (state.failure == ProfileFailure.VoiceNotSaved) FailureText(stringResource(ProfileFailure.VoiceNotSaved.message))
}

/** Le nom de la voix de l'utilisateur pour le résumé de l'accueil : « Voix 2 », « Automatique », ou « Voix choisie » avant la liste. */
@Composable
internal fun voiceTitle(voiceName: String?, voices: List<VoiceOption>): String {
    val index = voices.indexOfFirst { it.name == voiceName }
    return when {
        index >= 0 -> stringResource(R.string.voice_numbered, index + 1)
        voiceName != null && voices.isEmpty() -> stringResource(R.string.voice_chosen)
        else -> stringResource(R.string.voice_automatic)
    }
}

/** Le pays, s'il a un nom, et le genre, si le moteur le donne : « France, voix de femme ». */
@Composable
private fun voiceSummary(voice: VoiceOption): String? {
    val displayLocale = Locale.forLanguageTag(stringResource(R.string.speech_language_tag))
    // Un pays en code ISO 3 (« FRA ») n'a pas de nom : il serait rendu tel quel.
    val country = voice.locale.getDisplayCountry(displayLocale).takeIf { it.isNotBlank() && it != voice.locale.country }
    val gender = when (voice.gender) {
        VoiceGender.Female -> stringResource(R.string.voice_gender_female)
        VoiceGender.Male -> stringResource(R.string.voice_gender_male)
        null -> null
    }
    return listOfNotNull(country, gender).joinToString(separator = stringResource(R.string.names_separator)).takeIf { it.isNotEmpty() }
}

/**
 * Deux cibles côte à côte, jamais imbriquées : la ligne (bouton radio du groupe) choisit la voix,
 * « Écouter » la fait entendre.
 */
@Composable
private fun VoiceRow(title: String, summary: String?, isChosen: Boolean, isEnabled: Boolean, onChosen: () -> Unit, onPreview: (() -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = ROW_MIN_HEIGHT)
                .selectable(selected = isChosen, enabled = isEnabled, role = Role.RadioButton, onClick = onChosen)
                .padding(start = ROW_HORIZONTAL_PADDING, top = ROW_VERTICAL_PADDING, bottom = ROW_VERTICAL_PADDING),
        ) {
            RadioButton(selected = isChosen, onClick = null, enabled = isEnabled)
            Spacer(modifier = Modifier.width(ROW_ICON_SPACING))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                if (summary != null) {
                    Text(text = summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (onPreview != null) {
            IconButton(onClick = onPreview) {
                Icon(
                    painterResource(R.drawable.ic_play_arrow),
                    stringResource(R.string.voice_listen_description, title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
