package com.wobblebot.papotons.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.speech.VoiceGender
import com.wobblebot.papotons.speech.VoiceOption
import kotlinx.collections.immutable.ImmutableList
import java.util.Locale

@Immutable
data class VoiceActions(
    /** `null` : la voix automatique. */
    val onChosen: (profileId: Long, voiceName: String?) -> Unit,
    val onSpeechRateChosen: (profileId: Long, rate: SpeechRate) -> Unit,
    /** [text] dit avec la voix [voiceName] à la vitesse [rate], sans les choisir. */
    val onPreview: (text: String, voiceName: String?, rate: SpeechRate) -> Unit,
    val onOnlineQuestionsChanged: (isEnabled: Boolean) -> Unit,
)

/** Whether questions may use the online voice, a setting of the tablet; [isNotSaved] after a failed change. */
@Immutable
data class OnlineQuestionsSetting(val isEnabled: Boolean, val isNotSaved: Boolean = false)

/**
 * La voix de l'utilisateur ouvert : la voix automatique, puis les voix locales de la langue, numérotées.
 * Toucher une ligne choisit la voix ; « Écouter » la fait entendre sans la choisir. Une voix choisie
 * qui n'est plus installée laisse « Automatique » coché, ce que dit une phrase : c'est ce qui parle.
 * Sans voix listée, la voix n'est pas prête : rien à écouter, et rien ne dit qu'une voix choisie
 * manque (aucune case cochée pour elle). Dessous, la vitesse : un cran par `SpeechRate`, choisissable même sans
 * voix listée ; leur « Écouter » (la voix de l'utilisateur à ce cran) suit la même règle que celui des voix.
 */
@Composable
fun VoicePage(state: ProfilesUiState, voices: ImmutableList<VoiceOption>, onlineQuestions: OnlineQuestionsSetting, actions: VoiceActions) {
    val profile = state.openProfile() ?: return
    val chosen = profile.voiceName?.takeIf { name -> voices.any { it.name == name } }
    val isChosenUnknown = profile.voiceName != null && voices.isEmpty()
    val voiceSample = stringResource(R.string.voice_sample)
    val rateSample = stringResource(R.string.speech_rate_sample)
    PageExplanation(stringResource(R.string.voice_explanation))
    SettingsCard(modifier = Modifier.selectableGroup()) {
        RadioChoiceRow(
            title = stringResource(R.string.voice_automatic),
            summary = stringResource(R.string.voice_automatic_summary),
            isChosen = chosen == null && !isChosenUnknown,
            isEnabled = !state.isWorking,
            onChosen = { actions.onChosen(profile.id, null) },
            onPreview = { actions.onPreview(voiceSample, null, profile.speechRate) }.takeIf { voices.isNotEmpty() },
        )
        voices.forEachIndexed { index, voice ->
            SettingsDivider()
            RadioChoiceRow(
                title = stringResource(R.string.voice_numbered, index + 1),
                summary = voiceDescription(voice),
                isChosen = voice.name == chosen,
                isEnabled = !state.isWorking,
                onChosen = { actions.onChosen(profile.id, voice.name) },
                onPreview = { actions.onPreview(voiceSample, voice.name, profile.speechRate) },
            )
        }
    }
    when {
        voices.isEmpty() -> PageExplanation(stringResource(R.string.voice_none_available))
        profile.voiceName != null && chosen == null -> PageExplanation(stringResource(R.string.voice_chosen_missing))
    }
    if (state.failure == ProfileFailure.VoiceNotSaved) FailureText(stringResource(ProfileFailure.VoiceNotSaved.message))
    SettingsSection(stringResource(R.string.speech_rate_section)) {
        Column(modifier = Modifier.selectableGroup()) {
            SpeechRate.entries.forEachIndexed { index, rate ->
                if (index > 0) SettingsDivider()
                val title = stringResource(rate.title)
                RadioChoiceRow(
                    title = title,
                    summary = stringResource(R.string.speech_rate_normal_summary).takeIf { rate == SpeechRate.NORMAL },
                    isChosen = rate == profile.speechRate,
                    isEnabled = !state.isWorking,
                    onChosen = { actions.onSpeechRateChosen(profile.id, rate) },
                    onPreview = { actions.onPreview(rateSample, profile.voiceName, rate) }.takeIf { voices.isNotEmpty() },
                )
            }
        }
    }
    if (state.failure == ProfileFailure.SpeechRateNotSaved) FailureText(stringResource(ProfileFailure.SpeechRateNotSaved.message))
    PageExplanation(stringResource(R.string.speech_rate_explanation))
    SettingsSection(stringResource(R.string.online_questions_section)) {
        SettingsSwitchRow(
            icon = R.drawable.ic_question_mark,
            badgeColors = appBadgeColors(),
            title = stringResource(R.string.online_questions),
            summary = stringResource(R.string.online_questions_summary),
            isChecked = onlineQuestions.isEnabled,
            // A setting of the tablet, not of the open user: the users' saves under way do not block it.
            enabled = true,
            onCheckedChange = actions.onOnlineQuestionsChanged,
        )
    }
    if (onlineQuestions.isNotSaved) FailureText(stringResource(R.string.online_questions_not_saved))
    PageExplanation(stringResource(R.string.online_questions_explanation))
}

/** Le résumé de la ligne Voix de l'accueil : « Voix 2 », ou « Voix 2, lente » hors vitesse normale. */
@Composable
internal fun voiceSummary(voiceName: String?, speechRate: SpeechRate, voices: List<VoiceOption>): String {
    val voice = voiceTitle(voiceName, voices)
    val rate = speechRate.nameInSummary ?: return voice
    return stringResource(R.string.voice_summary_with_speech_rate, voice, stringResource(rate))
}

private val SpeechRate.title: Int
    get() = when (this) {
        SpeechRate.VERY_SLOW -> R.string.speech_rate_very_slow
        SpeechRate.SLOW -> R.string.speech_rate_slow
        SpeechRate.NORMAL -> R.string.speech_rate_normal
        SpeechRate.FAST -> R.string.speech_rate_fast
        SpeechRate.VERY_FAST -> R.string.speech_rate_very_fast
    }

/** `null` pour la vitesse normale, qui ne se dit pas dans le résumé. */
private val SpeechRate.nameInSummary: Int?
    get() = when (this) {
        SpeechRate.VERY_SLOW -> R.string.speech_rate_very_slow_in_summary
        SpeechRate.SLOW -> R.string.speech_rate_slow_in_summary
        SpeechRate.NORMAL -> null
        SpeechRate.FAST -> R.string.speech_rate_fast_in_summary
        SpeechRate.VERY_FAST -> R.string.speech_rate_very_fast_in_summary
    }

/** Le nom de la voix de l'utilisateur : « Voix 2 », « Automatique », ou « Voix choisie » avant la liste. */
@Composable
private fun voiceTitle(voiceName: String?, voices: List<VoiceOption>): String {
    val index = voices.indexOfFirst { it.name == voiceName }
    return when {
        index >= 0 -> stringResource(R.string.voice_numbered, index + 1)
        voiceName != null && voices.isEmpty() -> stringResource(R.string.voice_chosen)
        else -> stringResource(R.string.voice_automatic)
    }
}

/** Le pays, s'il a un nom, et le genre, si le moteur le donne : « France, voix de femme ». */
@Composable
private fun voiceDescription(voice: VoiceOption): String? {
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
