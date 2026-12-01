package com.wobblebot.papotons.speech

import android.util.Log
import com.wobblebot.papotons.domain.SpeechRate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

private const val TAG = "RecoveringSpeaker"

/** Au-delà, un moteur désactivé ou bloqué ne répondra plus : on le dit au lieu d'attendre. */
internal const val INIT_TIMEOUT_MS = 5_000L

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
 */
class RecoveringSpeaker @Inject constructor(
    private val engineFactory: SpeechEngineFactory,
    private val scheduler: MainThreadScheduler,
) : Speaker {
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
    private val pendingTexts = mutableListOf<String>()
    private var hasRecreatedAfterError = false
    private var isShutDown = false

    init {
        // La création ne fait que lier le service : la lancer tout de suite chauffe le moteur
        // avant le premier mot.
        createEngine()
    }

    override fun speak(text: String, interrupt: Boolean) {
        if (isShutDown) return
        when (mutableStatus.value) {
            SpeechStatus.Initializing -> {
                if (interrupt) pendingTexts.clear()
                pendingTexts += text
            }
            SpeechStatus.Ready, SpeechStatus.LanguageMissing -> utter(text, interrupt)
            // Un appui est aussi une demande de voix : on relance le moteur, et ce mot-ci,
            // tout juste touché, part dès qu'il répond.
            SpeechStatus.Unavailable -> restart(pending = text)
        }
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
        if (engine?.preview(text, voiceName, rate) == true) {
            hasRecreatedAfterError = false
            return
        }
        onRefused(replayed = null)
    }

    override fun stop() {
        pendingTexts.clear()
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
        pendingTexts.clear()
        mutableVoices.value = emptyList()
    }

    private fun restart(pending: String?) {
        hasRecreatedAfterError = false
        // Avant la création : un échec synchrone de l'init doit pouvoir l'effacer.
        pendingTexts.clear()
        if (pending != null) pendingTexts += pending
        createEngine()
    }

    private fun createEngine() {
        cancelInitTimeout()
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
        if (pendingTexts.isEmpty()) hasRecreatedAfterError = false
        speakPendingTexts()
    }

    private fun speakPendingTexts() {
        // Le moteur vient de démarrer : il n'a rien à couper, tout part à la suite. Un refus remet
        // le mot en tête de la file, que le moteur recréé reprendra.
        while (pendingTexts.isNotEmpty()) {
            if (!utter(pendingTexts.removeAt(0), interrupt = false)) return
        }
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
        if (!isExpectedWithoutLocalVoice) {
            mutableVoices.value = emptyList()
            mutableStatus.value = SpeechStatus.Unavailable
        }
    }

    private fun becomeUnavailable() {
        if (pendingTexts.isNotEmpty()) Log.w(TAG, "${pendingTexts.size} waiting words dropped")
        pendingTexts.clear()
        mutableVoices.value = emptyList()
        mutableStatus.value = SpeechStatus.Unavailable
    }

    /** Vrai quand le moteur a accepté l'énoncé. */
    private fun utter(text: String, interrupt: Boolean): Boolean {
        if (engine?.speak(text, interrupt) == true) {
            hasRecreatedAfterError = false
            return true
        }
        onRefused(replayed = text)
        return false
    }

    /** [replayed] : le mot refusé, que le moteur recréé dira en premier. */
    private fun onRefused(replayed: String?) {
        Log.e(TAG, "Text-to-speech refused the utterance")
        if (hasRecreatedAfterError) {
            becomeUnavailable()
            return
        }
        // Moteur mis à jour ou tué pendant que l'appli vivait : l'instance n'est plus liée.
        // Le mot repart avec un nouveau délai d'init : au pire deux délais après l'appui.
        hasRecreatedAfterError = true
        if (replayed != null) pendingTexts.add(0, replayed)
        createEngine()
    }
}
