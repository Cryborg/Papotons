package com.wobblebot.papotons.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.wobblebot.papotons.R
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.storableVoiceName
import com.wobblebot.papotons.domain.takeWhole
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.Locale
import javax.inject.Inject

private const val TAG = "AndroidSpeechEngine"
private const val UTTERANCE_ID_PREFIX = "papotons-"

/** Distinct de [UTTERANCE_ID_PREFIX], qu'il ne prolonge pas : l'erreur d'un essai ne rend pas la voix indisponible. */
private const val PREVIEW_ID_PREFIX = "preview-"

/** Its errors go to the question, never to the words: a failed question is said flat. */
private const val QUESTION_ID_PREFIX = "question-"
private const val QUESTIONS_DIRECTORY = "questions"
private const val QUESTION_FILE_PREFIX = "question"
private const val QUESTION_FILE_SUFFIX = ".wav"

/** Le moteur de Google liste aussi un alias de sa voix par défaut, pour l'ancien `setLanguage`. */
private const val LEGACY_ALIAS_FEATURE = "legacySetLanguageVoice"
private const val LEGACY_ALIAS_SUFFIX = "-language"

/**
 * `TextToSpeech` sur le contexte d'application : le service du moteur reste lié tant que
 * l'instance vit, il ne doit jamais retenir une activité. Tous les rappels sont ramenés sur le
 * thread principal (le moteur appelle `onInit` et les rappels d'énoncé depuis ses propres threads).
 */
class AndroidSpeechEngine(
    private val context: Context,
    private val callbacks: SpeechEngine.Callbacks,
) : SpeechEngine {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val textToSpeech: TextToSpeech = TextToSpeech(context) { status ->
        if (status != TextToSpeech.SUCCESS) Log.e(TAG, "Text-to-speech initialization returned $status")
        mainHandler.post { callbacks.onInit(status == TextToSpeech.SUCCESS) }
    }
    private var utteranceCount = 0L

    /** Une erreur sur un énoncé coupé par une interruption est ignorée : seuls comptent les suivants. */
    private var firstLiveUtterance = 0L

    private var previewCount = 0L

    private class PendingQuestion(val questionId: Long, val file: File, val withOnlineVoice: Boolean)

    /** By utterance id. Main thread only. */
    private val pendingQuestions = mutableMapOf<String, PendingQuestion>()
    private var questionUtteranceCount = 0L

    /** La langue voulue, posée à `configure`. */
    private var locale: Locale? = null

    /** Les voix au choix (locales, de la langue), lues à `configure` et à [refreshVoices]. */
    private var offlineVoices: List<VoiceOption> = emptyList()
    private var voicesByName: Map<String, Voice> = emptyMap()

    /** La voix posée par `ensureOfflineVoice` : celle de « Automatique ». */
    private var automaticVoice: Voice? = null

    /** La voix de l'utilisateur, remise après un essai et à chaque relecture des voix. */
    private var wantedVoice: String? = null

    /** La vitesse de l'utilisateur, posée sur chaque énoncé (un essai passe la sienne). */
    private var wantedRate = SpeechRate.NORMAL

    /** Une ROM qui refuse la lecture la refuse à chaque mot : on ne le journalise qu'une fois. */
    private var isTabletRateRefusalLogged = false

    private var isUnknownEndLogged = false

    override fun speak(text: String, interrupt: Boolean): Long? {
        val utteranceNumber = ++utteranceCount
        if (interrupt) firstLiveUtterance = utteranceNumber
        val queueMode = if (interrupt) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        return if (say(text, queueMode, UTTERANCE_ID_PREFIX + utteranceNumber, wantedRate)) utteranceNumber else null
    }

    /**
     * Le débit part avec l'énoncé (il est copié dans la requête au `speak`) : posé juste avant chaque
     * énoncé, il n'a jamais à être remis, et le débit de la tablette est relu à chaque fois.
     */
    private fun say(text: String, queueMode: Int, utteranceId: String, rate: SpeechRate): Boolean =
        textToSpeech.speak(setRateAndCut(text, rate), queueMode, null, utteranceId) != TextToSpeech.ERROR

    /** Sets the rate of the next request and returns [text] cut to what the engine accepts. */
    private fun setRateAndCut(text: String, rate: SpeechRate): String {
        val engineRate = engineSpeechRate(tabletSpeechRatePercent(), rate)
        if (textToSpeech.setSpeechRate(engineRate) != TextToSpeech.SUCCESS) Log.w(TAG, "Speech rate $engineRate refused")
        // À partir de la longueur maximale (incluse) le moteur refuse tout, ce qui passerait pour
        // une panne. La coupe ne tombe jamais au milieu d'un emoji (paire de substitution).
        val maxLength = TextToSpeech.getMaxSpeechInputLength() - 1
        if (text.length > maxLength) Log.w(TAG, "Utterance of ${text.length} characters cut to $maxLength")
        return text.takeWhole(maxLength)
    }

    private fun tabletSpeechRatePercent(): Int = try {
        Settings.Secure.getInt(context.contentResolver, Settings.Secure.TTS_DEFAULT_RATE, ANDROID_DEFAULT_SPEECH_RATE_PERCENT)
    } catch (exception: SecurityException) {
        if (!isTabletRateRefusalLogged) Log.w(TAG, "Tablet speech rate unreadable, normal rate used", exception)
        isTabletRateRefusalLogged = true
        ANDROID_DEFAULT_SPEECH_RATE_PERCENT
    }

    override fun stop() {
        // Les erreurs des énoncés coupés ici ne comptent plus, comme après une interruption.
        firstLiveUtterance = utteranceCount + 1
        try {
            textToSpeech.stop()
        } catch (exception: RuntimeException) {
            Log.w(TAG, "Text-to-speech stop failed", exception)
        }
    }

    override fun configure(): EngineSetup {
        textToSpeech.setAudioAttributes(speechAudioAttributes())
        deleteQuestionFiles()
        textToSpeech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                if (utteranceId.isQuestionId()) {
                    mainHandler.post { endQuestion(utteranceId, isWritten = true, errorCode = null) }
                    return
                }
                val utteranceNumber = utteranceId.utteranceNumber()
                if (utteranceNumber != null) {
                    mainHandler.post { callbacks.onUtteranceDone(utteranceNumber) }
                } else if (utteranceId?.startsWith(PREVIEW_ID_PREFIX) != true && !isUnknownEndLogged) {
                    // Nothing waits for the end of a preview; an engine that gives no id never clears a sentence said.
                    Log.i(TAG, "Utterance end without a known id ($utteranceId): a sentence said is not cleared at its end")
                    isUnknownEndLogged = true
                }
            }

            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                if (utteranceId.isQuestionId()) mainHandler.post { endQuestion(utteranceId, isWritten = false, errorCode = null) }
            }

            @Deprecated("Remplacée par onError(String, Int)")
            override fun onError(utteranceId: String?) {
                onError(utteranceId, TextToSpeech.ERROR)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                if (utteranceId?.startsWith(PREVIEW_ID_PREFIX) == true) {
                    Log.w(TAG, "Voice preview failed with error $errorCode")
                    return
                }
                if (utteranceId.isQuestionId()) {
                    mainHandler.post { endQuestion(utteranceId, isWritten = false, errorCode = errorCode) }
                    return
                }
                // Certains moteurs ne donnent pas l'id : l'erreur compte alors.
                val utteranceNumber = utteranceId.utteranceNumber()
                mainHandler.post {
                    if (utteranceNumber == null || utteranceNumber >= firstLiveUtterance) callbacks.onUtteranceError(errorCode, utteranceNumber)
                }
            }
        })
        val languageTag = context.getString(R.string.speech_language_tag)
        val locale = Locale.forLanguageTag(languageTag)
        val languageResult = textToSpeech.setLanguage(locale)
        if (!isLanguageAvailable(languageResult)) {
            Log.w(TAG, "No $languageTag voice installed (setLanguage returned $languageResult)")
            return EngineSetup(hasLocalVoice = false, voices = emptyList())
        }
        // La langue est là : une erreur pendant le choix de la voix laisse le moteur parler
        // (`LanguageMissing`) au lieu de le déclarer muet.
        return try {
            // Un ensemble vide vaut « aucune information » (certains moteurs le rendent en cas d'erreur).
            val voices = textToSpeech.voices?.takeIf { it.isNotEmpty() }
            if (!ensureOfflineVoice(voices, locale, languageTag)) return EngineSetup(hasLocalVoice = false, voices = emptyList())
            this.locale = locale
            automaticVoice = textToSpeech.voice
            rememberVoices(voices.orEmpty(), locale)
            EngineSetup(hasLocalVoice = true, voices = offlineVoices)
        } catch (exception: RuntimeException) {
            Log.w(TAG, "Could not inspect the engine voices", exception)
            EngineSetup(hasLocalVoice = false, voices = emptyList())
        }
    }

    private fun rememberVoices(voices: Set<Voice>, locale: Locale) {
        val choosable = voices.filter { storableVoiceName(it.name) == it.name }
            .filterNot { LEGACY_ALIAS_FEATURE in it.features.orEmpty() || it.name.endsWith(LEGACY_ALIAS_SUFFIX) }
        voicesByName = choosable.associateBy { it.name }
        offlineVoices = offlineVoicesOf(choosable.map { it.toOption() }, locale)
    }

    override fun useVoice(name: String?) {
        wantedVoice = name
        applyVoice(name)
    }

    override fun useSpeechRate(rate: SpeechRate) {
        wantedRate = rate
    }

    override fun refreshVoices(): List<VoiceOption> {
        val wanted = locale ?: return offlineVoices
        try {
            val voices = textToSpeech.voices?.takeIf { it.isNotEmpty() } ?: return offlineVoices
            rememberVoices(voices, wanted)
        } catch (exception: RuntimeException) {
            Log.w(TAG, "Could not read the engine voices again", exception)
            return offlineVoices
        }
        // Une voix choisie revenue resert ; une voix partie laisse la place à l'automatique.
        applyVoice(wantedVoice)
        return offlineVoices
    }

    override fun preview(text: String, voiceName: String?, rate: SpeechRate): Boolean {
        // Coupé d'abord : le moteur charge une voix dans la file de l'appli, qu'un QUEUE_FLUSH viderait.
        stop()
        if (!applyVoice(voiceName)) {
            // Rien plutôt qu'un essai dans une autre voix que celle annoncée.
            applyVoice(wantedVoice)
            return true
        }
        // La voix d'un énoncé part avec lui (son nom est dans la requête) : remettre tout de suite
        // celle de l'utilisateur ne change pas l'essai.
        val isAccepted = say(text, TextToSpeech.QUEUE_ADD, PREVIEW_ID_PREFIX + ++previewCount, rate)
        if (!applyVoice(wantedVoice)) Log.w(TAG, "User voice not restored after a preview")
        return isAccepted
    }

    override fun synthesizeQuestion(text: String, questionId: Long, allowOnlineVoice: Boolean): Boolean {
        // Stopped first, as for a preview: the voice set next must not be flushed.
        stop()
        // A question is asked only once the previous one is given up: an engine reconnected meanwhile may never end it.
        forgetPendingQuestions()
        val file = try {
            File.createTempFile(QUESTION_FILE_PREFIX, QUESTION_FILE_SUFFIX, questionsDirectory().apply { mkdirs() })
        } catch (exception: IOException) {
            return failWithoutFile(questionId, exception)
        } catch (exception: SecurityException) {
            return failWithoutFile(questionId, exception)
        }
        val twin = if (allowOnlineVoice) onlineTwin() else null
        val withOnlineVoice = twin != null && setVoice(twin)
        val utteranceId = QUESTION_ID_PREFIX + ++questionUtteranceCount
        pendingQuestions[utteranceId] = PendingQuestion(questionId, file, withOnlineVoice)
        val isAccepted = try {
            textToSpeech.synthesizeToFile(setRateAndCut(text, wantedRate), null, file, utteranceId) != TextToSpeech.ERROR
        } catch (exception: RuntimeException) {
            Log.w(TAG, "Question synthesis failed", exception)
            false
        }
        // The voice is in the request: putting the user's back at once does not change this one.
        // Left on the online twin, every word said next would go online: refused, the engine is recreated.
        val isUserVoiceBack = !withOnlineVoice || applyVoice(wantedVoice)
        if (!isUserVoiceBack) {
            Log.e(TAG, "User voice not restored after an online question")
            stop()
        }
        if (!isAccepted || !isUserVoiceBack) {
            pendingQuestions.remove(utteranceId)
            file.delete()
        }
        return isAccepted && isUserVoiceBack
    }

    /** Accepted, then failed: the question is said flat, as after a synthesis error. */
    private fun failWithoutFile(questionId: Long, exception: Exception): Boolean {
        Log.e(TAG, "No file to write the question to", exception)
        mainHandler.post { callbacks.onQuestionSynthesisFailed(questionId, errorCode = null, withOnlineVoice = false) }
        return true
    }

    /** The online twin of the user's voice, only when that voice itself is in place. */
    private fun onlineTwin(): Voice? {
        val wanted = wantedVoice ?: return null
        if (resolveVoice(wanted, offlineVoices, automaticVoice?.name) != wanted) return null
        val twin = networkTwinName(wanted)?.let(voicesByName::get)
        if (twin == null) Log.i(TAG, "Voice $wanted has no online twin, question raised on the device")
        return twin
    }

    private fun setVoice(voice: Voice): Boolean {
        val result = try {
            textToSpeech.setVoice(voice)
        } catch (exception: RuntimeException) {
            Log.w(TAG, "Could not switch to voice ${voice.name}", exception)
            return false
        }
        if (result != TextToSpeech.SUCCESS) Log.w(TAG, "Could not switch to voice ${voice.name} (result $result)")
        return result == TextToSpeech.SUCCESS
    }

    private fun endQuestion(utteranceId: String?, isWritten: Boolean, errorCode: Int?) {
        val question = utteranceId?.let(pendingQuestions::remove) ?: return
        if (isWritten) {
            callbacks.onQuestionSynthesized(question.questionId, question.file)
            return
        }
        question.file.delete()
        callbacks.onQuestionSynthesisFailed(question.questionId, errorCode, question.withOnlineVoice)
    }

    private fun questionsDirectory() = File(context.cacheDir, QUESTIONS_DIRECTORY)

    /**
     * Left by an app killed or an engine shut down while writing a question. Those still being written
     * stay: the same engine calls `configure` again after a reconnection and may still end its question.
     */
    private fun deleteQuestionFiles() {
        val beingWritten = pendingQuestions.values.mapTo(HashSet()) { it.file }
        questionsDirectory().listFiles()?.filterNot { it in beingWritten }?.forEach(File::delete)
    }

    /**
     * Vrai quand la voix est en place, ou quand il n'y a rien à choisir. Une voix absente ou refusée
     * laisse la voix d'avant : un moteur qui lève ici ne doit jamais couper la parole.
     */
    private fun applyVoice(name: String?): Boolean {
        val target = resolveVoice(name, offlineVoices, automaticVoice?.name) ?: return true
        if (name != null && target != name) Log.w(TAG, "Voice $name not installed, automatic voice used")
        val voice = voicesByName[target] ?: automaticVoice?.takeIf { it.name == target } ?: return false
        return setVoice(voice)
    }

    private fun ensureOfflineVoice(voices: Set<Voice>?, locale: Locale, languageTag: String): Boolean {
        val choice = chooseOfflineVoice(textToSpeech.voice?.toOption(), voices?.map { it.toOption() }, locale)
        return when (choice) {
            VoiceChoice.KeepCurrent -> true
            VoiceChoice.NoOfflineVoice -> {
                if (voices == null) {
                    Log.w(TAG, "The engine did not list its voices; current voice needs the network")
                } else {
                    Log.w(TAG, "No offline $languageTag voice among ${voices.size} voices")
                }
                false
            }
            is VoiceChoice.SwitchTo -> switchVoice(voices, choice.name)
        }
    }

    private fun switchVoice(voices: Set<Voice>?, name: String): Boolean {
        val voice = voices?.firstOrNull { it.name == name }
        if (voice == null) {
            Log.w(TAG, "Could not switch to offline voice $name: not installed")
            return false
        }
        return setVoice(voice)
    }

    // Un moteur mis à jour ou tué peut lever ici (« Service not registered ») : la voix se
    // relance sur l'appui même de l'enfant, ça ne doit jamais faire planter l'appli.
    override fun shutdown() {
        try {
            textToSpeech.shutdown()
        } catch (exception: RuntimeException) {
            Log.w(TAG, "Text-to-speech shutdown failed", exception)
        }
        forgetPendingQuestions()
    }

    private fun forgetPendingQuestions() {
        pendingQuestions.values.forEach { it.file.delete() }
        pendingQuestions.clear()
    }

    private fun String?.isQuestionId() = this?.startsWith(QUESTION_ID_PREFIX) == true

    private fun Voice.toOption() = VoiceOption(
        name = name,
        locale = locale,
        isOffline = !isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty(),
        gender = voiceGender(features),
    )

    class Factory @Inject constructor(@ApplicationContext private val context: Context) : SpeechEngineFactory {
        override fun create(callbacks: SpeechEngine.Callbacks): SpeechEngine = AndroidSpeechEngine(context, callbacks)
    }
}

private fun String?.utteranceNumber(): Long? = this?.removePrefix(UTTERANCE_ID_PREFIX)?.toLongOrNull()

/** Words and questions on the media stream, the one [MediaVolume] watches for the "sound off" alert. */
internal fun speechAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()
