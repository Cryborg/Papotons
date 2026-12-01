package com.wobblebot.papotons.speech

import android.speech.tts.TextToSpeech
import java.util.Locale
import java.util.MissingResourceException

/**
 * Vrai quand `TextToSpeech.setLanguage` a trouvé la langue. Une voix fr-FR répond
 * `LANG_COUNTRY_AVAILABLE` (1), pas `LANG_AVAILABLE` (0) : tout code positif ou nul convient.
 */
fun isLanguageAvailable(languageResult: Int): Boolean = languageResult >= TextToSpeech.LANG_AVAILABLE

/**
 * Erreurs d'énoncé dues à une voix absente ou réseau (attendues sans voix locale), par opposition
 * à une panne du moteur (service tombé, synthèse ou sortie audio en échec).
 */
fun isMissingVoiceError(errorCode: Int): Boolean = errorCode in MISSING_VOICE_ERRORS

private val MISSING_VOICE_ERRORS = setOf(
    TextToSpeech.ERROR_NETWORK,
    TextToSpeech.ERROR_NETWORK_TIMEOUT,
    TextToSpeech.ERROR_NOT_INSTALLED_YET,
)

/** Google's engine names the offline and online voices of a speaker alike, but for this suffix. `null`: no known twin. */
fun networkTwinName(voiceName: String): String? =
    if (voiceName.endsWith(LOCAL_VOICE_SUFFIX)) voiceName.removeSuffix(LOCAL_VOICE_SUFFIX) + NETWORK_VOICE_SUFFIX else null

private const val LOCAL_VOICE_SUFFIX = "-local"
private const val NETWORK_VOICE_SUFFIX = "-network"

/** The question file could not be written, or the request was malformed: no reason to drop the chosen voice. */
fun isVoiceIndependentError(errorCode: Int): Boolean = errorCode in VOICE_INDEPENDENT_ERRORS

private val VOICE_INDEPENDENT_ERRORS = setOf(TextToSpeech.ERROR_OUTPUT, TextToSpeech.ERROR_INVALID_REQUEST)

enum class VoiceGender { Female, Male }

/** Ce qu'on sait d'une voix du moteur, sans dépendre de `android.speech.tts.Voice`. */
data class VoiceOption(val name: String, val locale: Locale, val isOffline: Boolean, val gender: VoiceGender? = null)

sealed interface VoiceChoice {
    data object KeepCurrent : VoiceChoice

    data class SwitchTo(val name: String) : VoiceChoice

    data object NoOfflineVoice : VoiceChoice
}

/**
 * Parler ne doit jamais dépendre du réseau (invariant 2) : la voix courante est gardée si elle
 * est locale et de la langue voulue, sinon on prend une voix locale de cette langue (le pays
 * exact d'abord). Sans aucune information sur les voix (moteur ancien), on garde le verdict
 * de `setLanguage`.
 */
fun chooseOfflineVoice(current: VoiceOption?, available: List<VoiceOption>?, wanted: Locale): VoiceChoice {
    if (current != null && current.suits(wanted)) return VoiceChoice.KeepCurrent
    if (current == null && available == null) return VoiceChoice.KeepCurrent
    // Dans l'ordre du moteur, pas celui des Réglages : la voix automatique ne change pas.
    val best = available.orEmpty()
        .filter { it.suits(wanted) }
        .minByOrNull { if (it.locale.iso3Country() == wanted.iso3Country()) 0 else 1 }
    return if (best == null) VoiceChoice.NoOfflineVoice else VoiceChoice.SwitchTo(best.name)
}

/**
 * Les voix que l'adulte peut choisir : locales et de la langue voulue, le pays exact d'abord puis
 * par nom. L'ordre ne bouge pas tant que les voix installées ne changent pas : il numérote les voix
 * dans les Réglages.
 */
fun offlineVoicesOf(available: Collection<VoiceOption>, wanted: Locale): List<VoiceOption> =
    available.filter { it.suits(wanted) }.sortedWith(compareBy({ it.locale.iso3Country() != wanted.iso3Country() }, { it.name }))

/** La voix à mettre : celle voulue si elle est parmi les voix locales [offline], sinon l'[automatic]. */
fun resolveVoice(preferred: String?, offline: List<VoiceOption>, automatic: String?): String? =
    preferred?.takeIf { name -> offline.any { it.name == name } } ?: automatic

/** Android n'a pas d'API du genre d'une voix : certains moteurs le disent dans ses `features`. */
fun voiceGender(features: Set<String>?): VoiceGender? {
    val lowercase = features.orEmpty().mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
    return when {
        FEMALE_FEATURE in lowercase -> VoiceGender.Female
        MALE_FEATURE in lowercase -> VoiceGender.Male
        else -> null
    }
}

private const val FEMALE_FEATURE = "female"
private const val MALE_FEATURE = "male"

// Comparé en code ISO 3 : certains moteurs rendent leurs voix en « fra » et non en « fr ».
private fun VoiceOption.suits(wanted: Locale) = isOffline && locale.iso3Language() == wanted.iso3Language()

/** Une langue sans code ISO 3 connu se compare telle quelle. */
private fun Locale.iso3Language(): String = try {
    isO3Language
} catch (exception: MissingResourceException) {
    language
}

/** Un pays sans code ISO 3 connu se compare tel quel. */
private fun Locale.iso3Country(): String = try {
    isO3Country
} catch (exception: MissingResourceException) {
    country
}
