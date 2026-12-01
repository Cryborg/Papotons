package com.wobblebot.papotons.speech

import android.util.Log
import com.wobblebot.papotons.domain.SpeechRate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import javax.inject.Inject

private const val TAG = "RecoveringSpeaker"

/** Au-delà, un moteur désactivé ou bloqué ne répondra plus : on le dit au lieu d'attendre. */
internal const val INIT_TIMEOUT_MS = 5_000L

/** From [Speaker.ask] to its first sound: past it, the question is said without its rise. */
internal const val QUESTION_PREPARATION_TIMEOUT_MS = 5_000L

/** Past the length of a question being played, the words waiting behind it are said anyway. */
internal const val QUESTION_PLAYBACK_MARGIN_MS = 1_000L

/**
 * La voix de l'appli et son rétablissement : tout silence doit se signaler par le statut (donc
 * par l'alerte), jamais passer inaperçu. Thread principal uniquement.
 *
 * - Chaque moteur créé porte un numéro de génération : tout rappel d'un moteur remplacé est
 *   ignoré. Le numéro, et pas l'instance, parce qu'un moteur peut rappeler `onInit` avant que
 *   sa fabrique ne l'ait rendu, et le même moteur peut rappeler `onInit` après une reconnexion.
 * - L'ancien moteur est éteint et son délai annulé avant d'en créer un autre.
 * - Pendant une recréation le statut vaut [SpeechStatus.Initializing], jamais `Unavailable` :
 *   un retour au premier plan ne relance donc pas une init en cours.
 * - Les mots touchés pendant l'init attendent, dans l'ordre (une interruption efface ceux d'avant) ;
 *   ils n'existent qu'en `Initializing`, donc au plus un délai d'init par moteur créé (deux si le
 *   rejeu est refusé) : jamais une parole prise longtemps après l'appui.
 * - Un refus de `speak` éteint le moteur, en recrée un et rejoue le mot refusé (avec ceux qui
 *   attendaient derrière lui) ; un refus au rejeu ne recrée plus rien (statut `Unavailable`). Le
 *   budget se réarme à chaque énoncé accepté et à chaque relance demandée (retour au premier
 *   plan, « Réessayer », mot touché en `Unavailable`). Les mots que l'ancien moteur avait acceptés
 *   sans les dire encore se perdent avec lui : un moteur qui refuse n'est déjà plus lié.
 * - En `LanguageMissing` on parle quand même, avec la voix que le moteur a : mieux qu'un silence.
 * - La voix voulue ([useVoice]) est retenue et passée à chaque moteur créé ; un essai de voix refusé
 *   suit le chemin d'un mot refusé, sans rejeu. Un énoncé en échec avec une voix choisie met la voix
 *   automatique jusqu'au prochain moteur, au lieu de rendre la parole indisponible : une voix
 *   choisie qui casse ne doit jamais faire taire l'appli.
 * - La vitesse voulue ([useSpeechRate]) est retenue et passée à chaque moteur dès sa configuration,
 *   voix locale ou non, avant les mots en attente.
 * - Après [shutdown], plus rien ne crée de moteur.
 *
 * Questions ([ask]): the engine writes the sentence to a file, [questionPlayer] raises its end and
 * plays it. Words touched meanwhile wait in the same queue as during the init. Any failure (refused
 * file, synthesis error, no sound within [QUESTION_PREPARATION_TIMEOUT_MS]) says the sentence flat:
 * a question must never be lost to its intonation. Only a sound started, not an accepted synthesis,
 * renews the refusal budget.
 */
class RecoveringSpeaker @Inject constructor(
    private val engineFactory: SpeechEngineFactory,
    private val scheduler: MainThreadScheduler,
    private val questionPlayer: QuestionPlayer,
) : Speaker {
    private class Utterance(val text: String, val isQuestion: Boolean)


    private val mutableStatus = MutableStateFlow(SpeechStatus.Initializing)
    override val status: StateFlow<SpeechStatus> = mutableStatus.asStateFlow()

    private val mutableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    override val voices: StateFlow<List<VoiceOption>> = mutableVoices.asStateFlow()
    private var preferredVoice: String? = null
    private var preferredRate = SpeechRate.NORMAL

    /** La voix choisie qui a fait échouer un énoncé de ce moteur. */
    private var failedVoice: String? = null

    private var engine: SpeechEngine? = null
    private var generation = 0
    private var cancelInitTimeout: () -> Unit = {}
    private val pendingUtterances = mutableListOf<Utterance>()
    private var hasRecreatedAfterError = false
    private var isShutDown = false
    private var isOnlineQuestionsEnabled = false

    /** The question being prepared or played: the words waiting behind it are held until it ends. */
    private var question: Utterance? = null
    private var questionId: Long? = null
    private var questionCount = 0L
    private var cancelQuestionTimeout: () -> Unit = {}

    init {
        // La création ne fait que lier le service : la lancer tout de suite chauffe le moteur
        // avant le premier mot.
        createEngine()
    }

    override fun speak(text: String, interrupt: Boolean) {
        if (isShutDown) return
        when (mutableStatus.value) {
            SpeechStatus.Initializing -> {
                if (interrupt) pendingUtterances.clear()
                pendingUtterances += Utterance(text, isQuestion = false)
            }
            SpeechStatus.Ready, SpeechStatus.LanguageMissing -> when {
                interrupt -> {
                    abandonQuestion()
                    pendingUtterances.clear()
                    utter(text, interrupt = true)
                }
                question != null -> pendingUtterances += Utterance(text, isQuestion = false)
                else -> utter(text, interrupt = false)
            }
            // Un appui est aussi une demande de voix : on relance le moteur, et ce mot-ci,
            // tout juste touché, part dès qu'il répond.
            SpeechStatus.Unavailable -> restart(pending = Utterance(text, isQuestion = false))
        }
    }

    override fun ask(text: String) {
        if (isShutDown) return
        when (mutableStatus.value) {
            SpeechStatus.Initializing -> {
                pendingUtterances.clear()
                pendingUtterances += Utterance(text, isQuestion = true)
            }
            SpeechStatus.Ready -> {
                abandonQuestion()
                pendingUtterances.clear()
                startQuestion(text)
            }
            // Without a local voice the engine has nothing to write the question with.
            SpeechStatus.LanguageMissing -> speak(text, interrupt = true)
            SpeechStatus.Unavailable -> restart(pending = Utterance(text, isQuestion = true))
        }
    }

    override fun useOnlineQuestions(isEnabled: Boolean) {
        isOnlineQuestionsEnabled = isEnabled
    }

    override fun useVoice(name: String?) {
        preferredVoice = name
        // Pas encore configuré : l'init la mettra. Sans voix locale, il n'y a rien à choisir.
        if (!isShutDown && mutableStatus.value == SpeechStatus.Ready) engine?.useVoice(voiceToUse())
    }

    override fun useSpeechRate(rate: SpeechRate) {
        preferredRate = rate
        // Pas encore configuré (ou en panne) : la prochaine init la passera.
        val status = mutableStatus.value
        if (!isShutDown && (status == SpeechStatus.Ready || status == SpeechStatus.LanguageMissing)) engine?.useSpeechRate(rate)
    }

    override fun refreshVoices() {
        if (isShutDown || mutableStatus.value != SpeechStatus.Ready) return
        mutableVoices.value = engine?.refreshVoices() ?: return
        // Une voix réinstallée entre-temps a droit à un nouvel essai.
        failedVoice = null
        engine?.useVoice(voiceToUse())
    }

    private fun voiceToUse(): String? = preferredVoice?.takeIf { it != failedVoice }

    override fun preview(text: String, voiceName: String?, rate: SpeechRate) {
        if (isShutDown || mutableStatus.value != SpeechStatus.Ready) return
        abandonQuestion()
        pendingUtterances.clear()
        if (engine?.preview(text, voiceName, rate) == true) {
            hasRecreatedAfterError = false
            return
        }
        onRefused(replayed = null)
    }

    override fun stop() {
        pendingUtterances.clear()
        abandonQuestion()
        engine?.stop()
    }

    override fun recoverIfNeeded() {
        if (isShutDown || !mutableStatus.value.needsAttention) return
        restart(pending = null)
    }

    override fun shutdown() {
        isShutDown = true
        generation++
        cancelInitTimeout()
        engine?.shutdown()
        engine = null
        pendingUtterances.clear()
        abandonQuestion()
        questionPlayer.release()
        mutableVoices.value = emptyList()
    }

    private fun restart(pending: Utterance?) {
        hasRecreatedAfterError = false
        // Avant la création : un échec synchrone de l'init doit pouvoir l'effacer.
        pendingUtterances.clear()
        if (pending != null) pendingUtterances += pending
        createEngine()
    }

    private fun createEngine() {
        cancelInitTimeout()
        // The queue is kept: a refused question is replayed by the new engine.
        abandonQuestion()
        engine?.shutdown()
        engine = null
        val engineGeneration = ++generation
        mutableStatus.value = SpeechStatus.Initializing
        mutableVoices.value = emptyList()
        failedVoice = null
        // Posé avant la création : un onInit en échec synchrone l'annule aussitôt.
        cancelInitTimeout = scheduler.schedule(INIT_TIMEOUT_MS) { onInitTimeout(engineGeneration) }
        engine = engineFactory.create(object : SpeechEngine.Callbacks {
            override fun onInit(isSuccess: Boolean) = onEngineInit(engineGeneration, isSuccess)
            override fun onUtteranceError(errorCode: Int) = onEngineUtteranceError(engineGeneration, errorCode)

            override fun onQuestionSynthesized(questionId: Long, file: File) =
                onEngineQuestionSynthesized(engineGeneration, questionId, file)

            override fun onQuestionSynthesisFailed(questionId: Long, errorCode: Int?, withOnlineVoice: Boolean) =
                onEngineQuestionSynthesisFailed(engineGeneration, questionId, errorCode, withOnlineVoice)
        })
    }

    private fun onInitTimeout(engineGeneration: Int) {
        if (engineGeneration != generation || mutableStatus.value != SpeechStatus.Initializing) return
        Log.e(TAG, "Text-to-speech engine did not answer within $INIT_TIMEOUT_MS ms")
        becomeUnavailable()
    }

    private fun onEngineInit(engineGeneration: Int, isSuccess: Boolean) {
        if (engineGeneration != generation) return
        cancelInitTimeout()
        val currentEngine = engine
        if (!isSuccess || currentEngine == null) {
            Log.e(TAG, "Text-to-speech initialization failed")
            becomeUnavailable()
            return
        }
        val setup = try {
            currentEngine.configure().also { setup ->
                currentEngine.useSpeechRate(preferredRate)
                if (setup.hasLocalVoice) currentEngine.useVoice(voiceToUse())
            }
        } catch (exception: RuntimeException) {
            // Un moteur tiers peut lever ici : sans ce garde, l'appli planterait à chaque lancement.
            Log.e(TAG, "Text-to-speech configuration failed", exception)
            becomeUnavailable()
            return
        }
        // Honoré même après le délai : un moteur lent qui finit par répondre rend la voix.
        mutableVoices.value = setup.voices
        mutableStatus.value = if (setup.hasLocalVoice) SpeechStatus.Ready else SpeechStatus.LanguageMissing
        // Rien à rejouer (file vidée par `stop` pendant l'init) : aucun énoncé accepté ne rendrait le
        // budget, et le prochain mot refusé, des heures plus tard, serait perdu sans recréation.
        if (pendingUtterances.isEmpty()) hasRecreatedAfterError = false
        speakPendingUtterances()
    }

    private fun speakPendingUtterances() {
        // Rien ne se dit : tout part à la suite. Un refus remet le mot en tête de la file, que le
        // moteur recréé reprendra. A question holds the words after it until it ends.
        while (pendingUtterances.isNotEmpty()) {
            val next = pendingUtterances.removeAt(0)
            if (next.isQuestion && mutableStatus.value == SpeechStatus.Ready) {
                startQuestion(next.text)
                return
            }
            if (!utter(next.text, interrupt = false)) return
        }
    }

    private fun startQuestion(text: String) {
        val id = ++questionCount
        val asked = Utterance(text, isQuestion = true)
        question = asked
        questionId = id
        cancelQuestionTimeout = scheduler.schedule(QUESTION_PREPARATION_TIMEOUT_MS) { onQuestionPreparationTimeout(id) }
        if (engine?.synthesizeQuestion(text, id, isOnlineQuestionsEnabled) == true) return
        endQuestion()
        onRefused(replayed = asked)
    }

    private fun onEngineQuestionSynthesized(engineGeneration: Int, id: Long, file: File) {
        if (engineGeneration != generation || id != questionId) {
            file.delete()
            return
        }
        questionPlayer.play(file, object : QuestionPlayer.Listener {
            override fun onStarted(durationMs: Long) = onQuestionStarted(id, durationMs)

            override fun onFinished() {
                if (id != questionId) return
                endQuestion()
                speakPendingUtterances()
            }

            override fun onFailed() {
                if (id != questionId) return
                Log.w(TAG, "Question could not be played, said flat")
                sayQuestionFlat()
            }
        })
    }

    private fun onQuestionStarted(id: Long, durationMs: Long) {
        if (id != questionId) return
        hasRecreatedAfterError = false
        cancelQuestionTimeout()
        cancelQuestionTimeout = scheduler.schedule(durationMs + QUESTION_PLAYBACK_MARGIN_MS) { onQuestionPlaybackTimeout(id) }
    }

    private fun onQuestionPlaybackTimeout(id: Long) {
        if (id != questionId) return
        // The sound may still be playing: the waiting words go on top of it rather than never.
        Log.w(TAG, "Question still playing past its length, waiting words said")
        endQuestion()
        speakPendingUtterances()
    }

    private fun onQuestionPreparationTimeout(id: Long) {
        if (id != questionId) return
        Log.e(TAG, "Question not heard within $QUESTION_PREPARATION_TIMEOUT_MS ms, said flat")
        questionPlayer.stop()
        sayQuestionFlat()
    }

    private fun onEngineQuestionSynthesisFailed(engineGeneration: Int, id: Long, errorCode: Int?, withOnlineVoice: Boolean) {
        if (engineGeneration != generation || id != questionId) return
        val chosenVoice = voiceToUse()
        if (errorCode != null && !withOnlineVoice && mutableStatus.value == SpeechStatus.Ready && chosenVoice != null) {
            Log.w(TAG, "Question failed with error $errorCode using voice $chosenVoice, automatic voice used")
            failedVoice = chosenVoice
            engine?.useVoice(null)
        } else {
            Log.w(TAG, "Question synthesis failed with error $errorCode (online voice: $withOnlineVoice), said flat")
        }
        sayQuestionFlat()
    }

    /** The question without its rise, then the words that waited behind it. */
    private fun sayQuestionFlat() {
        val asked = question ?: return
        endQuestion()
        if (utter(asked.text, interrupt = true)) speakPendingUtterances()
    }

    private fun endQuestion() {
        question = null
        questionId = null
        cancelQuestionTimeout()
        cancelQuestionTimeout = {}
    }

    /** Also silences a question whose waiting words were already let go. */
    private fun abandonQuestion() {
        endQuestion()
        questionPlayer.stop()
    }

    private fun onEngineUtteranceError(engineGeneration: Int, errorCode: Int) {
        if (engineGeneration != generation) return
        val chosenVoice = voiceToUse()
        if (mutableStatus.value == SpeechStatus.Ready && chosenVoice != null) {
            Log.w(TAG, "Utterance failed with error $errorCode using voice $chosenVoice, automatic voice used")
            failedVoice = chosenVoice
            // Les mots déjà en file portent la voix cassée : leurs erreurs ne doivent pas compter
            // comme une panne de la voix automatique.
            engine?.stop()
            engine?.useVoice(null)
            return
        }
        // Pas de rejeu : le mot est passé, le dire plus tard serait hors de propos.
        // Le prochain mot touché relance le moteur.
        Log.e(TAG, "Utterance failed with error $errorCode")
        // Sans voix locale, un échec réseau est attendu : le diagnostic utile reste « voix à
        // installer ». Toute autre erreur est une panne du moteur, que le prochain mot relancera.
        val isExpectedWithoutLocalVoice = mutableStatus.value == SpeechStatus.LanguageMissing && isMissingVoiceError(errorCode)
        if (!isExpectedWithoutLocalVoice) becomeUnavailable()
    }

    private fun becomeUnavailable() {
        if (pendingUtterances.isNotEmpty()) Log.w(TAG, "${pendingUtterances.size} waiting words dropped")
        pendingUtterances.clear()
        abandonQuestion()
        mutableVoices.value = emptyList()
        mutableStatus.value = SpeechStatus.Unavailable
    }

    /** Vrai quand le moteur a accepté l'énoncé. */
    private fun utter(text: String, interrupt: Boolean): Boolean {
        if (engine?.speak(text, interrupt) == true) {
            hasRecreatedAfterError = false
            return true
        }
        onRefused(replayed = Utterance(text, isQuestion = false))
        return false
    }

    /** [replayed] : le mot refusé, que le moteur recréé dira en premier. */
    private fun onRefused(replayed: Utterance?) {
        Log.e(TAG, "Text-to-speech refused the utterance")
        if (hasRecreatedAfterError) {
            becomeUnavailable()
            return
        }
        // Moteur mis à jour ou tué pendant que l'appli vivait : l'instance n'est plus liée.
        // Le mot repart avec un nouveau délai d'init : au pire deux délais après l'appui.
        hasRecreatedAfterError = true
        if (replayed != null) pendingUtterances.add(0, replayed)
        createEngine()
    }
}
