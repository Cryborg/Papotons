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
 * The app's voice and its recovery: every silence must show in the status (hence in the alert), never
 * go unnoticed. Main thread only.
 *
 * - Every engine created carries a generation number: any callback of a replaced engine is ignored. The
 *   number, not the instance, because an engine may call `onInit` before its factory has returned it,
 *   and the same engine may call `onInit` again after a reconnection.
 * - The old engine is shut down and its timeout cancelled before another one is created.
 * - During a recreation the status is [SpeechStatus.Initializing], never `Unavailable`: coming back to
 *   the foreground does not restart an init under way.
 * - Words touched during the init or during a question wait in one queue, in order (an interruption
 *   clears those before it). Outside these two waits the queue is empty, so a word is never said long
 *   after its touch: at most one init timeout per engine created (two if the replay is refused), or one
 *   question.
 * - A refused `speak` shuts the engine down, creates another and replays the refused word (with those
 *   waiting behind it); a refusal at the replay recreates nothing (status `Unavailable`). The budget is
 *   renewed by every utterance accepted, every question heard or said flat, and every restart asked
 *   for (back to the foreground, « Réessayer », word touched in `Unavailable`). Words the old engine had
 *   accepted without saying them yet are lost with it: an engine that refuses is no longer bound.
 * - In `LanguageMissing` the app speaks anyway, with the voice the engine has: better than silence.
 * - The wanted voice ([useVoice]) is kept and given to every engine created; a refused voice preview
 *   takes the path of a refused word, without replay. An utterance failing with a chosen voice is
 *   said again at once, with the words not finished yet, in the automatic voice, kept until the voices are read
 *   again: a chosen voice that breaks must never silence the app. Once only: a word failing
 *   again is an engine failure, or the engines would recreate each other without end.
 * - The wanted rate ([useSpeechRate]) is kept and given to every engine as soon as it is configured,
 *   local voice or not, before the waiting words.
 * - After [shutdown], nothing creates an engine any more.
 *
 * Questions ([ask]): the engine writes the sentence to a file, [questionPlayer] raises its end and plays
 * it. Any failure (synthesis error, unreadable or unplayable file, no sound within
 * [QUESTION_PREPARATION_TIMEOUT_MS]) says the sentence flat: a question must never be lost to its
 * intonation. A refused synthesis is replayed as a question by the new engine. An accepted synthesis does
 * not renew the refusal budget: only a sound started or a flat fallback accepted does.
 *
 * End of a sentence (`onSpoken`): it travels with its utterance (queue, replay by a new engine, question
 * said flat) and is called once, at the end the engine reports, or when the question's sound ends or runs
 * past its length. Every
 * cut forgets it (interruption, [stop], preview, question started, engine replaced or down): a sentence
 * not heard to its end must stay in the line.
 */
class RecoveringSpeaker @Inject constructor(
    private val engineFactory: SpeechEngineFactory,
    private val scheduler: MainThreadScheduler,
    private val questionPlayer: QuestionPlayer,
) : Speaker {
    /** [isRetry]: put back after a failure of the chosen voice. Failing again, it is not put back any more. */
    private class Utterance(
        val text: String,
        val isQuestion: Boolean,
        val onSpoken: (() -> Unit)?,
        val isRetry: Boolean = false,
    )

    private class ActiveQuestion(val id: Long, val text: String, val onSpoken: (() -> Unit)?)

    private val mutableStatus = MutableStateFlow(SpeechStatus.Initializing)
    override val status: StateFlow<SpeechStatus> = mutableStatus.asStateFlow()

    private val mutableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    override val voices: StateFlow<List<VoiceOption>> = mutableVoices.asStateFlow()
    private var preferredVoice: String? = null
    private var preferredRate = SpeechRate.NORMAL

    /** The chosen voice that made an utterance of this engine fail. */
    private var failedVoice: String? = null

    private var engine: SpeechEngine? = null
    private var generation = 0
    private var cancelInitTimeout: () -> Unit = {}
    private val pendingUtterances = mutableListOf<Utterance>()
    private var hasRecreatedAfterError = false
    private var isShutDown = false
    private var isOnlineQuestionsEnabled = false

    /** By utterance number of the current engine, in order: the utterances accepted whose end is not reported yet. */
    private val acceptedUtterances = mutableMapOf<Long, Utterance>()

    /** The question being prepared or played: the words waiting behind it are held until it ends. */
    private var question: ActiveQuestion? = null
    private var questionCount = 0L
    private var cancelQuestionTimeout: () -> Unit = {}

    init {
        // Creating only binds the service: starting at once warms the engine up before the first word.
        createEngine()
    }

    override fun speak(text: String, interrupt: Boolean, onSpoken: (() -> Unit)?) {
        if (isShutDown) return
        val utterance = Utterance(text, isQuestion = false, onSpoken)
        when (mutableStatus.value) {
            SpeechStatus.Initializing -> {
                if (interrupt) pendingUtterances.clear()
                pendingUtterances += utterance
            }
            SpeechStatus.Ready, SpeechStatus.LanguageMissing -> when {
                interrupt -> {
                    abandonQuestion()
                    pendingUtterances.clear()
                    utter(utterance, interrupt = true)
                }
                question != null -> pendingUtterances += utterance
                else -> utter(utterance, interrupt = false)
            }
            // Un appui est aussi une demande de voix : on relance le moteur, et ce mot-ci,
            // tout juste touché, part dès qu'il répond.
            SpeechStatus.Unavailable -> restart(pending = utterance)
        }
    }

    override fun ask(text: String, onSpoken: (() -> Unit)?) {
        if (isShutDown) return
        when (mutableStatus.value) {
            SpeechStatus.Initializing -> {
                pendingUtterances.clear()
                pendingUtterances += Utterance(text, isQuestion = true, onSpoken)
            }
            SpeechStatus.Ready -> {
                abandonQuestion()
                pendingUtterances.clear()
                startQuestion(text, onSpoken)
            }
            // Without a local voice the engine has nothing to write the question with.
            SpeechStatus.LanguageMissing -> speak(text, interrupt = true, onSpoken)
            SpeechStatus.Unavailable -> restart(pending = Utterance(text, isQuestion = true, onSpoken))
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
        acceptedUtterances.clear()
        if (engine?.preview(text, voiceName, rate) == true) {
            hasRecreatedAfterError = false
            return
        }
        onRefused(replayed = null)
    }

    override fun stop() {
        pendingUtterances.clear()
        acceptedUtterances.clear()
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
        acceptedUtterances.clear()
        abandonQuestion()
        questionPlayer.release()
        mutableVoices.value = emptyList()
    }

    private fun restart(pending: Utterance?) {
        hasRecreatedAfterError = false
        if (pendingUtterances.isNotEmpty()) Log.w(TAG, "${pendingUtterances.size} waiting words dropped by a restart")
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
        // The old engine's utterances are gone with it; the replayed ones carry their own callbacks.
        acceptedUtterances.clear()
        val engineGeneration = ++generation
        mutableStatus.value = SpeechStatus.Initializing
        mutableVoices.value = emptyList()
        failedVoice = null
        // Set before the creation: a synchronous failed onInit cancels it at once.
        cancelInitTimeout = scheduler.schedule(INIT_TIMEOUT_MS) { onInitTimeout(engineGeneration) }
        engine = engineFactory.create(object : SpeechEngine.Callbacks {
            override fun onInit(isSuccess: Boolean) = onEngineInit(engineGeneration, isSuccess)
            override fun onUtteranceError(errorCode: Int, utteranceNumber: Long?) =
                onEngineUtteranceError(engineGeneration, errorCode, utteranceNumber)

            override fun onUtteranceDone(utteranceNumber: Long) = onEngineUtteranceDone(engineGeneration, utteranceNumber)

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
        // The same engine back from a reconnection lost what it was saying, without reporting it.
        acceptedUtterances.clear()
        // Honoré même après le délai : un moteur lent qui finit par répondre rend la voix.
        mutableVoices.value = setup.voices
        mutableStatus.value = if (setup.hasLocalVoice) SpeechStatus.Ready else SpeechStatus.LanguageMissing
        // Rien à rejouer (file vidée par `stop` pendant l'init) : aucun énoncé accepté ne rendrait le
        // budget, et le prochain mot refusé, des heures plus tard, serait perdu sans recréation.
        if (pendingUtterances.isEmpty()) hasRecreatedAfterError = false
        speakPendingUtterances()
    }

    private fun speakPendingUtterances() {
        // A question holds the words after it until it ends, even when the same engine calls onInit again.
        if (question != null) return
        // Nothing is being said: everything goes in a row. A refusal puts the word back at the head of the
        // queue, which the recreated engine takes up.
        while (pendingUtterances.isNotEmpty()) {
            val next = pendingUtterances.removeAt(0)
            if (next.isQuestion && mutableStatus.value == SpeechStatus.Ready) {
                startQuestion(next.text, next.onSpoken)
                return
            }
            if (!utter(next, interrupt = false)) return
        }
    }

    private fun startQuestion(text: String, onSpoken: (() -> Unit)?) {
        val id = ++questionCount
        question = ActiveQuestion(id, text, onSpoken)
        // The synthesis cuts everything the engine was saying.
        acceptedUtterances.clear()
        cancelQuestionTimeout = scheduler.schedule(QUESTION_PREPARATION_TIMEOUT_MS) { onQuestionPreparationTimeout(id) }
        if (engine?.synthesizeQuestion(text, id, isOnlineQuestionsEnabled) == true) return
        endQuestion()
        onRefused(replayed = Utterance(text, isQuestion = true, onSpoken))
    }

    private fun onEngineQuestionSynthesized(engineGeneration: Int, id: Long, file: File) {
        if (engineGeneration != generation || !isCurrentQuestion(id)) {
            file.delete()
            return
        }
        questionPlayer.play(file, object : QuestionPlayer.Listener {
            override fun onStarted(durationMs: Long) = onQuestionStarted(id, durationMs)

            override fun onFinished() {
                val asked = question?.takeIf { it.id == id } ?: return
                endQuestion()
                asked.onSpoken?.invoke()
                speakPendingUtterances()
            }

            override fun onFailed() {
                if (!isCurrentQuestion(id)) return
                Log.w(TAG, "Question could not be played, said flat")
                sayQuestionFlat()
            }
        })
    }

    private fun onQuestionStarted(id: Long, durationMs: Long) {
        if (!isCurrentQuestion(id)) return
        hasRecreatedAfterError = false
        cancelQuestionTimeout()
        cancelQuestionTimeout = scheduler.schedule(durationMs + QUESTION_PLAYBACK_MARGIN_MS) { onQuestionPlaybackTimeout(id) }
    }

    private fun onQuestionPlaybackTimeout(id: Long) {
        val asked = question?.takeIf { it.id == id } ?: return
        // The sound may still be playing: the waiting words go on top of it rather than never.
        Log.w(TAG, "Question still playing past its length, waiting words said")
        endQuestion()
        asked.onSpoken?.invoke()
        speakPendingUtterances()
    }

    private fun onQuestionPreparationTimeout(id: Long) {
        if (!isCurrentQuestion(id)) return
        Log.e(TAG, "Question not heard within $QUESTION_PREPARATION_TIMEOUT_MS ms, said flat")
        questionPlayer.stop()
        sayQuestionFlat()
    }

    private fun onEngineQuestionSynthesisFailed(engineGeneration: Int, id: Long, errorCode: Int?, withOnlineVoice: Boolean) {
        if (engineGeneration != generation || !isCurrentQuestion(id)) return
        val chosenVoice = voiceToUse()
        val isChosenVoiceAtFault = errorCode != null && !isVoiceIndependentError(errorCode) && !withOnlineVoice
        if (isChosenVoiceAtFault && mutableStatus.value == SpeechStatus.Ready && chosenVoice != null) {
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
        if (utter(Utterance(asked.text, isQuestion = false, asked.onSpoken), interrupt = true)) speakPendingUtterances()
    }

    private fun isCurrentQuestion(id: Long) = question?.id == id

    private fun endQuestion() {
        question = null
        cancelQuestionTimeout()
        cancelQuestionTimeout = {}
    }

    /** Also silences a question whose waiting words were already let go. */
    private fun abandonQuestion() {
        endQuestion()
        questionPlayer.stop()
    }

    private fun onEngineUtteranceError(engineGeneration: Int, errorCode: Int, utteranceNumber: Long?) {
        if (engineGeneration != generation) return
        val chosenVoice = voiceToUse()
        val failed = acceptedUtterances[utteranceNumber]
        // The chosen voice may be back by then: read again on a return to the app, or on a new engine.
        val isRetry = failed?.isRetry == true
        if (mutableStatus.value == SpeechStatus.Ready && chosenVoice != null && !isRetry) {
            Log.w(TAG, "Utterance failed with error $errorCode using voice $chosenVoice, automatic voice used")
            failedVoice = chosenVoice
            // `stop` cuts them all. Without a number, an engine does not report its ends either: old words would come back.
            val unsaid = if (failed == null) emptyList() else acceptedUtterances.values.map { it.asRetry() }
            // Les mots déjà en file portent la voix cassée : leurs erreurs ne doivent pas compter
            // comme une panne de la voix automatique.
            acceptedUtterances.clear()
            engine?.stop()
            engine?.useVoice(null)
            pendingUtterances.addAll(0, unsaid)
            speakPendingUtterances()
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

    private fun Utterance.asRetry() = Utterance(text, isQuestion, onSpoken, isRetry = true)

    private fun becomeUnavailable() {
        if (pendingUtterances.isNotEmpty()) Log.w(TAG, "${pendingUtterances.size} waiting words dropped")
        pendingUtterances.clear()
        acceptedUtterances.clear()
        abandonQuestion()
        mutableVoices.value = emptyList()
        mutableStatus.value = SpeechStatus.Unavailable
    }

    private fun onEngineUtteranceDone(engineGeneration: Int, utteranceNumber: Long) {
        if (engineGeneration != generation) return
        acceptedUtterances.remove(utteranceNumber)?.onSpoken?.invoke()
    }

    /** Vrai quand le moteur a accepté l'énoncé. */
    private fun utter(utterance: Utterance, interrupt: Boolean): Boolean {
        val utteranceNumber = engine?.speak(utterance.text, interrupt)
        if (utteranceNumber != null) {
            hasRecreatedAfterError = false
            // An interruption cut everything said before.
            if (interrupt) acceptedUtterances.clear()
            acceptedUtterances[utteranceNumber] = utterance
            return true
        }
        onRefused(replayed = utterance)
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
