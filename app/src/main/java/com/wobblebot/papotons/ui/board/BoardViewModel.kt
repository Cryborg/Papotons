package com.wobblebot.papotons.ui.board

import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.data.DATABASE_REPLACEMENT_TIMEOUT_MS
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.history.HistorySentence
import com.wobblebot.papotons.data.photo.PhotoStore
import com.wobblebot.papotons.data.pictogram.ArasaacClient
import com.wobblebot.papotons.data.pictogram.PictogramStore
import com.wobblebot.papotons.domain.Board
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.Cell
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.FolderChoice
import com.wobblebot.papotons.domain.Profile
import com.wobblebot.papotons.domain.Screen
import com.wobblebot.papotons.domain.SpeechRate
import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.domain.isInside
import com.wobblebot.papotons.domain.layoutGrid
import com.wobblebot.papotons.grammar.ConjugationTable
import com.wobblebot.papotons.grammar.Conjugations
import com.wobblebot.papotons.grammar.QUESTION_MARK
import com.wobblebot.papotons.grammar.SentenceWord
import com.wobblebot.papotons.grammar.VerbFormsPage
import com.wobblebot.papotons.grammar.endsWithQuestion
import com.wobblebot.papotons.grammar.sentenceText
import com.wobblebot.papotons.grammar.agreeWithSubjects
import com.wobblebot.papotons.grammar.shownSentence
import com.wobblebot.papotons.keyboard.KeyboardInput
import com.wobblebot.papotons.speech.MediaVolume
import com.wobblebot.papotons.speech.OnlineQuestionsStore
import com.wobblebot.papotons.speech.Speaker
import com.wobblebot.papotons.speech.VoiceOption
import com.wobblebot.papotons.ui.settings.SettingsPage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject

private const val TAG = "BoardViewModel"

/** Delay within which the requested permission page, if it opens, takes Papotons through `ON_STOP`. */
internal const val OVERLAY_PAGE_START_WINDOW_MS = 5_000L

/** Ce que l'écran lit en plus de la grille et de la phrase, regroupé pour tenir dans un `combine`. */
private data class SecondaryState(
    val isMuted: Boolean,
    val isVolumeLockedDialogOpen: Boolean,
    val caregiverSession: CaregiverSession?,
    val isEditing: Boolean,
    val settingsPage: SettingsPage?,
    val hasMoveFailed: Boolean,
    val editor: CellEditorState?,
    val pictogramSearch: PictogramSearchState?,
)

/** Le mode accompagnant et les deux zones qui lui sont réservées. */
private data class AdultState(
    val caregiverSession: CaregiverSession?,
    val isEditing: Boolean,
    val settingsPage: SettingsPage?,
    val hasMoveFailed: Boolean,
)
internal const val NAVIGATION_KEY = "navigation"
internal const val MESSAGE_KEY = "message"
internal const val STOP_TIMEOUT_MS = 5_000L

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class BoardViewModel @Inject constructor(
    private val repository: BoardRepository,
    private val speaker: Speaker,
    private val mediaVolume: MediaVolume,
    arasaac: ArasaacClient,
    pictogramStore: PictogramStore,
    photos: PhotoStore,
    private val conjugations: Conjugations,
    private val onlineQuestions: OnlineQuestionsStore,
    /**
     * Miroir de la pile et de la phrase, pour survivre à la mort du processus : lu une seule fois
     * ici, à la création, puis seulement recopié (un collecteur par flux).
     */
    private val savedState: SavedStateHandle,
) : ViewModel() {
    /** Pile des grilles ouvertes, un écran en bas. Vide tant qu'il n'est pas prêt. */
    private val navigation = MutableStateFlow<PersistentList<Long>>(persistentListOf())
    private val message = MutableStateFlow(restoredMessage())

    /**
     * Ouverte seulement par un appui sans effet sur « Son coupé ». Le son revenu la referme pour de
     * bon : un volume recoupé plus tard ne doit pas la rouvrir sans qu'on ait rien touché.
     */
    private val isVolumeLockedDialogOpen = MutableStateFlow(false)

    /**
     * Le mode accompagnant, et ce qu'il est seul à ouvrir : le mode édition, son éditeur et les
     * Réglages. Jamais dans [savedState], pour qu'aucun ne se rouvre sans contrôle après la mort du
     * processus. Règle tenue par chaque entrée : [isEditing] ou [settingsPage] impliquent une séance.
     */
    private val caregiverSession = MutableStateFlow<CaregiverSession?>(null)
    private val isEditing = MutableStateFlow(false)
    /**
     * La page des Réglages ouverte, `null` s'ils sont fermés. Ici et pas dans l'écran : gardée à la
     * rotation, jamais après la mort du processus (un état sauvé non lu rouvrirait la page plus tard).
     */
    private val settingsPage = MutableStateFlow<SettingsPage?>(null)

    /** Le dernier déplacement de case a échoué : dit dans le bandeau d'édition, jusqu'au suivant, à un changement de grille ou à la fin de l'édition. */
    private val hasMoveFailed = MutableStateFlow(false)

    /** Le déplacement en cours : un second, parti d'une case pas encore relue, est ignoré tant qu'il écrit. */
    private var cellMove: Job? = null

    /** Monte à chaque entrée en édition : l'échec d'un déplacement ne s'affiche que dans l'édition qui l'a lancé. */
    private var editSession = 0L

    /**
     * La page des formes ouverte par un appui long, à la place de la grille. Jamais dans [savedState] :
     * c'est un passage, la grille revient après la mort du processus.
     */
    private val verbForms = MutableStateFlow<VerbFormsPage?>(null)

    /**
     * The child's keyboard, in place of the grid, with the word being typed; `null`: closed. Never in
     * [savedState] either, like the forms page: the word typed goes with it, even with the process.
     */
    private val keyboard = MutableStateFlow<KeyboardInput?>(null)

    /** The open user's sentence history, newest first; empty before the home board is open. */
    private val sentenceHistory: StateFlow<List<HistorySentence>> = repository.openProfileId
        .flatMapLatest { profileId -> if (profileId == null) flowOf(emptyList()) else repository.observeSentenceHistory(profileId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The open user's option: a sentence said leaves its line at the end of its reading. */
    private var clearsSentenceAfterSpeaking = false

    /** The open user's option: a word taken in a folder brings the screen back to its root. */
    private var returnsHomeAfterFolderWord = false

    /**
     * Counts the changes of the sentence other than a word added at its end (word erased, line cleared,
     * sentence from the history, user switched): a sentence said is cleared at its end only if none came
     * in between, never by comparing words (a sentence from the history may start the same way).
     */
    private var sentenceEdits = 0L

    /** Vide jusqu'à la fin de sa lecture : un appui long d'ici là parle comme un appui simple, et l'accord attend. */
    private val conjugationTable = MutableStateFlow(ConjugationTable.EMPTY)

    /** The open user, once read: a user not read yet (or just deleted) does not bring back the defaults. */
    private val openProfile: Flow<Profile> = combine(repository.observeProfiles(), repository.openProfileId) { profiles, openProfileId ->
        profiles.firstOrNull { it.id == openProfileId }
    }.filterNotNull()

    /** The table the sentence agrees with, `null` while the option is off or the open user is not read yet. Eager: [say] reads it at once. */
    private val agreementTable: StateFlow<ConjugationTable?> =
        combine(conjugationTable, openProfile.map { it.agreesVerbsWithSubject }) { table, isOn -> table.takeIf { isOn } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** L'horloge du délai de prise de vue ; remplaçable en test. */
    internal var elapsedRealtimeMs: () -> Long = SystemClock::elapsedRealtime

    private val cellEditing = CellEditing(
        scope = viewModelScope,
        repository = repository,
        arasaac = arasaac,
        pictogramStore = pictogramStore,
        photos = photos,
        elapsedRealtimeMs = { elapsedRealtimeMs() },
        openRootBoardId = { navigation.value.first() },
        folderSize = ::displayedFolderSize,
        onPhotoTooLate = ::onAdultLeft,
    )

    /** Un choix de photo est en cours : l'appli passe par `ON_STOP` sans que l'adulte soit parti. */
    val isAwaitingPhoto: Boolean get() = cellEditing.isAwaitingPhoto

    /** When the adult opened the print dialog or the share sheet; `null` while none is open. */
    private var otherAppOpenedAtMs: Long? = null

    /** The print dialog or share sheet covers the app: an `ON_STOP` meanwhile is no departure, within the photo's delay. */
    val isOtherAppOpen: Boolean get() = otherAppOpenedAtMs?.let { elapsedRealtimeMs() - it <= PHOTO_REQUEST_TIMEOUT_MS } == true

    fun onOtherAppOpened() {
        otherAppOpenedAtMs = elapsedRealtimeMs()
    }

    /**
     * `ON_RESUME`, not `ON_START`: in dark mode the print dialog is translucent and never stops the app.
     * Back too late, the adult has likely left and the child took the tablet: the caregiver mode ends, as for a photo.
     */
    fun onResumed() {
        val openedAtMs = otherAppOpenedAtMs ?: return
        otherAppOpenedAtMs = null
        if (elapsedRealtimeMs() - openedAtMs > PHOTO_REQUEST_TIMEOUT_MS) {
            Log.i(TAG, "Print dialog or share sheet closed too late")
            onAdultLeft()
        }
    }

    /** When Android's "display over other apps" page was requested; `null` otherwise. */
    private var overlayPermissionRequestedAtMs: Long? = null

    /**
     * The permission page, requested from the Settings, takes Papotons through `ON_STOP` without the
     * adult leaving. Only within [OVERLAY_PAGE_START_WINDOW_MS]: with the app pinned it may never open,
     * and a real departure later must end the caregiver mode.
     */
    val isAwaitingOverlayPermission: Boolean
        get() = overlayPermissionRequestedAtMs?.let { elapsedRealtimeMs() - it <= OVERLAY_PAGE_START_WINDOW_MS } == true

    fun onOverlayPermissionRequested() {
        overlayPermissionRequestedAtMs = elapsedRealtimeMs()
    }

    fun onOverlayPermissionRequestFailed() {
        overlayPermissionRequestedAtMs = null
    }

    /**
     * `ON_STOP`: whether the permission page explains it, read once. A request with no `ON_STOP` within
     * [OVERLAY_PAGE_START_WINDOW_MS] is dropped, or a later photo or document would come back "too late"
     * and end the caregiver mode.
     */
    fun onStopped(): Boolean {
        val requestedAt = overlayPermissionRequestedAtMs ?: return false
        val elapsedMs = elapsedRealtimeMs() - requestedAt
        if (elapsedMs <= OVERLAY_PAGE_START_WINDOW_MS) return true
        Log.i(TAG, "Overlay permission page did not stop the app within $OVERLAY_PAGE_START_WINDOW_MS ms ($elapsedMs ms): request dropped")
        overlayPermissionRequestedAtMs = null
        return false
    }

    /**
     * `ON_START`. Awaited on return rather than on result: Android's page may open in its own task and
     * return a result before Papotons even goes through `ON_STOP`. Back too late, like a photo: the
     * caregiver mode ends.
     */
    fun onReturnToForeground() {
        val requestedAt = overlayPermissionRequestedAtMs ?: return
        overlayPermissionRequestedAtMs = null
        if (elapsedRealtimeMs() - requestedAt > PHOTO_REQUEST_TIMEOUT_MS) {
            Log.i(TAG, "Came back too late from the overlay permission page, caregiver mode ended")
            onAdultLeft()
        }
    }

    /**
     * La grille affichée reste la précédente tant que la suivante n'est pas lue : une grille
     * introuvable n'émet rien (pas d'écran vide en passant), elle fait seulement revenir d'un cran.
     * `null` seulement avant que l'accueil ne soit connu : à la reprise de la collecte (écran
     * rallumé), `stateIn` garde la grille affichée jusqu'à la relecture, sans écran de chargement.
     */
    private val displayedBoard: Flow<DisplayedBoard?> = navigation.flatMapLatest<PersistentList<Long>, DisplayedBoard?> { stack ->
        if (stack.isEmpty()) {
            flowOf(null)
        } else {
            // Les onglets dans la même émission que la grille : jamais une grille qui glisse sous le doigt
            // quand ils arrivent ; et ceux de l'utilisateur de la pile, pas de l'utilisateur ouvert, qui
            // change avant elle.
            // The path too. Only the boards below are observed: the shown board brings its own name, so
            // deleting it does not wake this flow and `display` does not run its lost-board path twice.
            // Distinct ids: a folder linking back to the home board stacks without end, past SQLite's
            // 999 bound parameters on API < 31.
            val ancestorIds = stack.removingAt(stack.lastIndex).distinct()
            val ancestorNames = if (ancestorIds.isEmpty()) flowOf(emptyMap()) else repository.observeBoardNames(ancestorIds).distinctUntilChanged()
            combine(
                repository.observeBoard(stack.last()),
                repository.observeScreensOfOwner(stack.first()).distinctUntilChanged(),
                ancestorNames,
            ) { board, screens, names -> display(board, stack, screens, names) }
                .filterNotNull()
        }
    }

    val uiState: StateFlow<BoardUiState> =
        combine(
            displayedBoard,
            combine(message, agreementTable, ::shownSentence),
            speaker.status,
            // Faux d'ici la première lecture : l'écran n'attend pas l'alerte pour s'afficher.
            repository.observeLostBoards().onStart { emit(false) },
            combine(
                mediaVolume.isMuted,
                isVolumeLockedDialogOpen,
                combine(caregiverSession, isEditing, settingsPage, hasMoveFailed, ::AdultState),
                cellEditing.editor,
                cellEditing.pictogramSearch,
            ) { isMuted, isDialogOpen, adult, editor, search ->
                SecondaryState(
                    isMuted = isMuted,
                    isVolumeLockedDialogOpen = isMuted && isDialogOpen,
                    caregiverSession = adult.caregiverSession,
                    isEditing = adult.isEditing,
                    settingsPage = adult.settingsPage,
                    hasMoveFailed = adult.hasMoveFailed,
                    editor = editor,
                    pictogramSearch = search,
                )
            },
        ) { board, sentence, speechStatus, hasLostBoards, secondary ->
            BoardUiState(
                board = board,
                message = sentence.toImmutableList(),
                speechStatus = speechStatus,
                hasLostBoards = hasLostBoards,
                isMuted = secondary.isMuted,
                isVolumeLockedDialogOpen = secondary.isVolumeLockedDialogOpen,
                caregiverSession = secondary.caregiverSession,
                isEditing = secondary.isEditing,
                settingsPage = secondary.settingsPage,
                hasMoveFailed = secondary.hasMoveFailed,
                editor = secondary.editor,
                pictogramSearch = secondary.pictogramSearch,
            )
        }.combine(combine(verbForms, keyboard, saidSentences(), ::Triple)) { state, (page, typing, history) ->
            state.copy(
                verbForms = page,
                keyboard = typing,
                sentenceHistory = history,
            )
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BoardUiState())

    /** Les voix au choix pour les Réglages, vide tant que la voix n'est pas prête. */
    val voices: StateFlow<List<VoiceOption>> = speaker.voices

    /** Read once for the voice and the Settings alike; off until read, so nothing leaves the tablet by mistake. */
    val isOnlineQuestionsEnabled: StateFlow<Boolean> = onlineQuestions.isEnabled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val mutableIsOnlineQuestionsNotSaved = MutableStateFlow(false)

    /** The last change of the switch could not be saved; cleared by the next success and by opening the Settings. */
    val isOnlineQuestionsNotSaved: StateFlow<Boolean> = mutableIsOnlineQuestionsNotSaved.asStateFlow()

    /** A failed save leaves the switch as it was, so it always shows what is in force, and says so below it. */
    fun onOnlineQuestionsChanged(isEnabled: Boolean) {
        viewModelScope.launch { mutableIsOnlineQuestionsNotSaved.value = !onlineQuestions.setEnabled(isEnabled) }
    }

    /** L'ouverture du premier écran en cours, pour ne pas la lancer deux fois. */
    private var homeOpening: Job? = null

    init {
        viewModelScope.launch {
            // Avant l'ouverture de l'accueil, qui lance le ménage des images : la phrase restaurée est
            // publiée d'abord, ses images survivent à leurs cases.
            message.collect { words ->
                savedState[MESSAGE_KEY] = ArrayList(words.map(SavedWord::from))
                repository.keepSentencePictures(words.mapNotNullTo(HashSet()) { it.picture })
            }
        }
        // On n'observe rien avant la fin de l'insertion : sinon l'accueil serait lu absent
        // au premier lancement. Une erreur ici remonte en plantage (Android vitals).
        reopenHome(savedStack = savedState.get<LongArray>(NAVIGATION_KEY)?.toList())
        viewModelScope.launch {
            // La pile vide de l'attente de l'accueil n'écrase pas la pile sauvée.
            navigation.collect { stack -> if (stack.isNotEmpty()) savedState[NAVIGATION_KEY] = stack.toLongArray() }
        }
        viewModelScope.launch {
            // Un compteur, pas un événement : une restauration faite quand l'écran n'écoutait pas compte aussi.
            // Toutes les grilles remplacées : la pile et l'éditeur visent peut-être des grilles qui n'existent plus.
            repository.replacements.drop(1).collect { reopenFromStart() }
        }
        viewModelScope.launch {
            // Base perdue en cours d'usage, remplacée par une neuve : même chose. L'alerte et le
            // vocabulaire de base viennent de `ensureHomeBoard`.
            repository.databaseReplacements.drop(1).collect { reopenFromStart() }
        }
        viewModelScope.launch {
            repository.profileSwitches.drop(1).collect { onProfileSwitched() }
        }
        // La voix et la vitesse suivent l'utilisateur ouvert, et le choix fait dans les Réglages. Deux
        // collecteurs : changer l'une ne repose pas l'autre.
        viewModelScope.launch { openProfile.map { it.voiceName }.distinctUntilChanged().collect(speaker::useVoice) }
        viewModelScope.launch { openProfile.map { it.speechRate }.distinctUntilChanged().collect(speaker::useSpeechRate) }
        viewModelScope.launch {
            openProfile.collect {
                clearsSentenceAfterSpeaking = it.clearsSentenceAfterSpeaking
                returnsHomeAfterFolderWord = it.returnsHomeAfterFolderWord
            }
        }
        viewModelScope.launch { isOnlineQuestionsEnabled.collect(speaker::useOnlineQuestions) }
        viewModelScope.launch { conjugationTable.value = conjugations.table() }
        viewModelScope.launch {
            // La page vaut pour la grille d'où elle a été ouverte : toute pile changée la referme
            // (grille affichée disparue, grilles remplacées).
            navigation.drop(1).collect {
                closePages()
                // L'échec d'un déplacement parle de la grille quittée.
                hasMoveFailed.value = false
            }
        }
        viewModelScope.launch {
            mediaVolume.isMuted.collect { isMuted -> if (!isMuted) isVolumeLockedDialogOpen.value = false }
        }
    }

    fun onCellClick(cell: Cell) {
        val linkedBoardId = cell.linkedBoardId
        // En édition, rien ne parle : un mot s'édite au toucher, un dossier de l'intérieur (`onEditFolder`).
        if (isEditing.value && linkedBoardId == null) {
            val boardId = uiState.value.board?.id ?: return
            cellEditing.open(EditTarget.ExistingCell(boardId, cell))
            return
        }
        if (linkedBoardId != null) {
            // Un second appui pendant que la grille suivante se charge viserait encore l'ancienne
            // grille affichée : il n'empile rien.
            navigation.update { stack -> if (isShowingTopOf(stack)) stack.adding(linkedBoardId) else stack }
        } else {
            sayFromBoard(SentenceWord(cell.spoken, cell.category, cell.picture))
        }
    }

    /**
     * Long press on a verb (never a folder, never while editing): its forms page. A verb missing from
     * the table speaks like a simple press. A press sent while another board loads, or just before
     * the keyboard opens, has no effect.
     */
    fun onCellLongClick(cell: Cell) {
        // Comme un dossier : un appui parti pendant qu'une autre grille se charge ne vise plus rien.
        if (isEditing.value || keyboard.value != null || cell.linkedBoardId != null || !isShowingTopOf(navigation.value)) return
        val table = conjugationTable.value
        val forms = if (cell.category == WordCategory.VERB) table.formsOf(cell.spoken) else null
        if (forms == null) {
            // Ni libellé ni contenu dans le journal : ce sont les mots de l'utilisateur.
            Log.i(TAG, "No forms for cell ${cell.id} (${table.verbCount} verbs loaded)")
            onCellClick(cell)
        } else {
            verbForms.value = VerbFormsPage(cell, forms)
        }
    }

    /** Une forme touchée entre dans la phrase comme un mot de la grille, avec l'image de sa case ; la grille revient. */
    fun onVerbFormClick(form: String) {
        val page = verbForms.value ?: return
        verbForms.value = null
        // L'infinitif du coin n'est pas une forme conjuguée : « je » ne s'élide pas devant lui.
        val isConjugated = form != page.forms.infinitive
        sayFromBoard(SentenceWord(form, page.cell.category, page.cell.picture, isConjugated = isConjugated, isFromFormsPage = true))
    }

    /**
     * A word of the board shown, then, with the option on and that board opened from a folder, the
     * screen's root as Home does. Judged on the board shown, not the stack: a folder still loading is
     * not where the word was taken.
     */
    private fun sayFromBoard(word: SentenceWord) {
        val isInFolder = uiState.value.board?.canGoBack == true
        say(word)
        if (returnsHomeAfterFolderWord && isInFolder) onHome()
    }

    /** The keyboard button opens the keyboard in place of the grid, closing the other pages, or closes it. Never in editing. */
    fun onKeyboardClick() {
        if (isEditing.value) return
        verbForms.value = null
        keyboard.update { typing -> if (typing == null) KeyboardInput() else null }
    }

    /** An app opens: back, the child finds the grid again. */
    fun onAppLaunching() {
        closePages()
    }

    /**
     * A key of the keyboard, as a change of the word: two keys before the page shows the first both
     * apply. One arriving after it closed is dropped.
     */
    fun onKeyboardInput(change: (KeyboardInput) -> KeyboardInput) {
        keyboard.update { typing -> typing?.let(change) }
    }

    /** The word typed enters the sentence like a word of the grid, without a picture or a category. */
    fun onTypedWord(closesKeyboard: Boolean) {
        val word = keyboard.value?.word ?: return
        keyboard.value = if (closesKeyboard) null else KeyboardInput()
        say(SentenceWord(word, category = null, picture = null))
    }

    /** The word touched joins the sentence as touched; the voice says its agreed label, not elided (« ai », not « j'ai »). */
    private fun say(word: SentenceWord) {
        val shown = agreementTable.value?.let { table -> agreeWithSubjects(message.value + word, table).last() } ?: word
        speaker.speak(shown.label, interrupt = false)
        // Au moment de parler : certaines coupures (« Ne pas déranger ») ne se signalent pas.
        mediaVolume.refresh()
        message.update { it.adding(word) }
    }

    fun onBack() {
        // A page in place of the grid closes first, like a folder: the grid below does not move.
        if (verbForms.value != null || keyboard.value != null) {
            closePages()
            return
        }
        navigation.update { stack -> if (stack.size > 1 && isShowingTopOf(stack)) stack.removingAt(stack.lastIndex) else stack }
    }

    fun onHome() {
        closePages()
        navigation.update { stack -> if (stack.size > 1) persistentListOf(stack.first()) else stack }
    }

    /** Un onglet : l'écran [boardId] s'ouvre à sa racine, la phrase reste. */
    fun onScreenChosen(boardId: Long) {
        closePages()
        navigation.update { stack -> if (stack.isEmpty() || stack == persistentListOf(boardId)) stack else persistentListOf(boardId) }
    }

    fun onSpeakMessage() {
        val words = message.value
        if (words.isEmpty()) return
        val text = sentenceText(shownSentence(words, agreementTable.value))
        val onSpoken = if (clearsSentenceAfterSpeaking) clearingWordsSaid(words.size) else null
        if (endsWithQuestion(words)) speaker.ask(text, onSpoken) else speaker.speak(text, interrupt = true, onSpoken)
        mediaVolume.refresh()
        val profileId = repository.openProfileId.value ?: return
        viewModelScope.launch { repository.recordSentence(profileId, words) }
    }

    /** Shaped for the screen once per change of the history, not at each word touched. */
    private fun saidSentences(): Flow<ImmutableList<SaidSentence>> =
        combine(sentenceHistory, agreementTable) { history, table ->
            history.map { SaidSentence(it.id, shownSentence(it.words, table).toImmutableList()) }.toImmutableList()
        }

    /** The [count] words said leave the line at the end of their reading; words touched meanwhile stay. */
    private fun clearingWordsSaid(count: Int): () -> Unit {
        val editsWhenSaid = sentenceEdits
        return {
            if (sentenceEdits == editsWhenSaid) message.update { words -> words.drop(count).toPersistentList() }
        }
    }

    /** A sentence of the history back in the line, in place of the one there, without saying it. */
    fun onHistorySentenceChosen(sentenceId: Long) {
        val words = sentenceHistory.value.firstOrNull { it.id == sentenceId }?.words ?: return
        sentenceEdits++
        message.value = words.toPersistentList()
    }

    fun onHistorySentenceRemoved(sentenceId: Long) {
        val profileId = repository.openProfileId.value ?: return
        viewModelScope.launch { repository.removeHistorySentence(profileId, sentenceId) }
    }

    /** Ends the sentence with « ? » (once) and says it, as a question. */
    fun onAskQuestion() {
        message.update { words ->
            if (words.isEmpty() || endsWithQuestion(words)) words else words.adding(SentenceWord(QUESTION_MARK, category = null, picture = null))
        }
        onSpeakMessage()
    }

    fun onDeleteLastWord() {
        sentenceEdits++
        message.update { words -> if (words.isEmpty()) words else words.removingAt(words.lastIndex) }
    }

    fun onClearMessage() {
        // Des mots touchés en rafale peuvent encore attendre leur tour : effacer les fait taire.
        speaker.stop()
        sentenceEdits++
        message.value = persistentListOf()
    }

    /** The adults' gate passed: [caregiverId] gave their code, `null` for the calculation. */
    fun onCaregiverSignedIn(caregiverId: Long?) {
        Log.i(TAG, if (caregiverId == null) "Caregiver mode on, by calculation" else "Caregiver mode on, by code")
        caregiverSession.value = CaregiverSession(caregiverId)
    }

    /** « Quitter le mode accompagnant » : l'édition se termine et les Réglages se ferment avec lui. */
    fun onCaregiverSignedOut() {
        endCaregiverMode("signed out")
    }

    /**
     * Un vrai départ (écran éteint, autre appli, Bureau), ou une autre appli revenue trop tard :
     * l'adulte est sans doute parti, la tablette rendue à l'enfant n'est jamais en mode accompagnant.
     */
    fun onAdultLeft() {
        endCaregiverMode("app left")
    }

    private fun endCaregiverMode(reason: String) {
        onStopEditing()
        settingsPage.value = null
        if (caregiverSession.value != null) Log.i(TAG, "Caregiver mode off: $reason")
        caregiverSession.value = null
    }

    /**
     * Dans le mode accompagnant seulement. Les mots encore en file se taisent ; les Réglages se
     * ferment sur la grille à modifier.
     */
    fun onStartEditing() {
        if (caregiverSession.value == null) {
            Log.w(TAG, "Edit mode requested outside the caregiver mode")
            return
        }
        speaker.stop()
        // Also called mid-editing (Settings > Modifier): this is not a new edit.
        if (!isEditing.value) {
            editSession++
            hasMoveFailed.value = false
        }
        settingsPage.value = null
        closePages()
        isEditing.value = true
    }

    /** Read from the source: [uiState] stops following it a few seconds after the screen is left. */
    val isCaregiverModeNow: Boolean get() = caregiverSession.value != null

    /**
     * L'entrée Réglages du menu Plus : en mode accompagnant, les Réglages s'ouvrent (vrai) ; sinon rien ne s'ouvre,
     * le contrôle doit passer d'abord (faux).
     */
    fun onSettingsRequested(): Boolean {
        if (caregiverSession.value == null) return false
        mutableIsOnlineQuestionsNotSaved.value = false
        settingsPage.value = SettingsPage.Home
        return true
    }

    /** Une sous-page, ou l'accueil ; sans effet si les Réglages sont fermés. */
    fun onSettingsPageChosen(page: SettingsPage) {
        settingsPage.update { current -> if (current == null) null else page }
    }

    /** « Fermer » et retour arrière ; un départ de l'appli passe par [onAdultLeft]. */
    fun onCloseSettings() {
        settingsPage.value = null
    }

    /** Ends editing, back to the caregiver mode. */
    fun onStopEditing() {
        isEditing.value = false
        hasMoveFailed.value = false
        cellEditing.close()
        cellEditing.onSearchClose()
    }

    /** Un autre utilisateur : ses grilles, et pas la phrase de l'autre. */
    private fun onProfileSwitched() {
        speaker.stop()
        sentenceEdits++
        message.value = persistentListOf()
        reopenFromStart()
    }

    /**
     * Repart du premier écran, éditeur fermé. Une ouverture en cours a pu lire l'utilisateur d'avant :
     * on l'attend, puis on relit.
     */
    private fun reopenFromStart() {
        cellEditing.close()
        hasMoveFailed.value = false
        // Pas seulement le collecteur de pile : une pile qui revient à la même valeur ([1], [], [1]) peut lui échapper.
        closePages()
        cellEditing.onSearchClose()
        viewModelScope.launch {
            homeOpening?.join()
            navigation.value = persistentListOf()
            reopenHome()
        }
    }

    /**
     * L'adulte a glissé [cell] jusqu'à ([toRow], [toColumn]) dans la grille affichée : en édition
     * seulement. Une case déjà là prend sa place. Un geste parti pendant qu'un autre écrit est ignoré ;
     * après l'écriture, le DAO refuse encore une case lue à son ancienne place.
     */
    fun onCellMoved(cell: Cell, toRow: Int, toColumn: Int) {
        if (!isEditing.value || (cell.row == toRow && cell.column == toColumn)) return
        if (cellMove?.isActive == true) {
            Log.i(TAG, "Move of cell ${cell.id} ignored, another move is being written")
            return
        }
        val boardId = uiState.value.board?.id ?: return
        hasMoveFailed.value = false
        val session = editSession
        cellMove = viewModelScope.launch {
            try {
                repository.moveCell(boardId, cell, toRow, toColumn)
            } catch (exception: CancellationException) {
                // Une IllegalStateException elle aussi : un écran qui part n'est pas un échec.
                throw exception
            } catch (exception: SQLiteException) {
                // Case déplacée ou supprimée entre-temps, disque plein : rien n'est écrit (transaction).
                reportMoveFailure(cell, boardId, session, exception)
            } catch (exception: IOException) {
                // Marqueur des copies impossible à écrire : rien n'a été écrit en base.
                reportMoveFailure(cell, boardId, session, exception)
            } catch (exception: IllegalStateException) {
                // Base fermée : un message, pas un plantage.
                reportMoveFailure(cell, boardId, session, exception)
            }
        }
    }

    private fun reportMoveFailure(cell: Cell, boardId: Long, session: Long, exception: Exception) {
        Log.e(TAG, "Cell ${cell.id} of board $boardId could not be moved", exception)
        // Seulement dans l'édition qui l'a lancé : terminée entre-temps, ni elle ni la suivante ne l'affichent.
        // Et seulement sur sa grille : une grille quittée entre-temps ne parle pas de l'échec.
        if (isEditing.value && session == editSession && uiState.value.board?.id == boardId) hasMoveFailed.value = true
    }

    fun onEmptySlotClick(row: Int, column: Int) {
        if (!isEditing.value) return
        val boardId = uiState.value.board?.id ?: return
        cellEditing.open(EditTarget.NewCell(boardId, row, column))
    }

    fun onEditorClose() = cellEditing.onEditorClose()

    fun onCameraRequested(): Uri = cellEditing.onCameraRequested()

    fun onGalleryRequested() = cellEditing.onGalleryRequested()

    fun onPhotoRequestFailed() = cellEditing.onPhotoRequestFailed()

    fun onCameraResult(isSaved: Boolean) = cellEditing.onCameraResult(isSaved)

    fun onPhotoResult(source: Uri?) = cellEditing.onPhotoResult(source)

    fun onSearchOpen(query: String) = cellEditing.onSearchOpen(query)

    fun onChosenPictogramRemoved() = cellEditing.onChosenPictogramRemoved()

    fun onSearch(query: String) = cellEditing.onSearch(query)

    fun onSearchPick(pictogramId: Long) = cellEditing.onSearchPick(pictogramId)

    fun onSearchClose() = cellEditing.onSearchClose()

    fun onEditorSave(content: CellContent, asFolder: Boolean) {
        // À l'appui : à la taille des dossiers du jeu affiché, pas de celui ouvert quand l'écriture aboutit.
        cellEditing.onEditorSave(content, asFolder, folderSize = displayedFolderSize())
    }

    private fun displayedFolderSize(): BoardSize = uiState.value.boardSize ?: BoardSize.STANDARD

    fun onFolderChosen(choice: FolderChoice?) = cellEditing.onFolderChosen(choice)

    fun onEditorDelete() = cellEditing.onEditorDelete()

    /** En édition, dans un dossier : sa case, dans la grille d'où on l'a ouvert, s'ouvre dans l'éditeur. */
    fun onEditFolder() {
        val stack = navigation.value
        if (!isEditing.value || stack.size < 2 || !isShowingTopOf(stack)) return
        openFolderCellEditor(parentId = stack[stack.lastIndex - 1], folderId = stack.last(), whileShowing = stack)
    }

    /**
     * La case de [parentId] qui mène à [folderId] s'ouvre dans l'éditeur, si l'adulte n'a quitté ni la
     * pile [whileShowing] ni l'édition, ni ouvert autre chose, le temps de la lecture. Sans case
     * (supprimée entre-temps avec son dossier), rien ne s'ouvre.
     */
    private fun openFolderCellEditor(parentId: Long, folderId: Long, whileShowing: PersistentList<Long>) {
        viewModelScope.launch {
            val folderCell = repository.observeBoard(parentId).first()?.cells?.firstOrNull { it.linkedBoardId == folderId }
            val isUndisturbed = isEditing.value && navigation.value == whileShowing &&
                cellEditing.editor.value == null && settingsPage.value == null
            if (folderCell != null && isUndisturbed) {
                cellEditing.open(EditTarget.ExistingCell(parentId, folderCell))
            }
        }
    }

    fun onAcknowledgeLostBoards() {
        if (caregiverSession.value == null) {
            Log.w(TAG, "Lost boards acknowledged outside the caregiver mode")
            return
        }
        viewModelScope.launch { repository.acknowledgeLostBoards() }
    }

    /**
     * À chaque `ON_START` (retour au premier plan, mais aussi rotation) et sur « Réessayer » :
     * une voix a pu être installée ou le moteur réactivé entre-temps, parfois sans que l'appli
     * ne quitte le premier plan (écran partagé). Les voix et le volume ont pu changer aussi : ils sont relus.
     */
    fun recoverSpeech() {
        speaker.recoverIfNeeded()
        speaker.refreshVoices()
        mediaVolume.refresh()
    }

    /** « Écouter » dans les Réglages : [text] dit avec la voix [voiceName] à la vitesse [rate], sans les choisir. */
    fun onVoicePreview(text: String, voiceName: String?, rate: SpeechRate) {
        speaker.preview(text, voiceName, rate)
    }

    /**
     * « Écouter » dans l'éditeur : [spoken] dit comme le dira la case (voix et réglages de l'utilisateur
     * ouvert, relance d'un moteur en panne), sans entrer dans la phrase de l'enfant.
     */
    fun onEditorListen(spoken: String) {
        speaker.speak(spoken, interrupt = true)
        mediaVolume.refresh()
    }

    /** Monte le son à un niveau audible ; s'il reste coupé, la modale pour l'adulte s'ouvre. */
    fun onMutedAlertClick() {
        if (!mediaVolume.raise()) isVolumeLockedDialogOpen.value = true
    }

    fun onVolumeLockedDialogClose() {
        isVolumeLockedDialogOpen.value = false
    }

    override fun onCleared() {
        speaker.shutdown()
        mediaVolume.release()
    }

    /** The forms page and the keyboard, shown in place of the grid: the grid comes back. */
    private fun closePages() {
        verbForms.value = null
        keyboard.value = null
    }

    private fun isShowingTopOf(stack: PersistentList<Long>): Boolean = uiState.value.board?.id == stack.lastOrNull()

    /** [savedStack] : la pile d'avant la mort du processus, à la création seulement. */
    private fun reopenHome(savedStack: List<Long>? = null) {
        if (homeOpening?.isActive == true) return
        homeOpening = viewModelScope.launch {
            val replacementsBefore = repository.databaseReplacements.value
            navigation.value = try {
                homeStack(savedStack)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                // La base perdue en cours d'usage (au lancement, c'est souvent cette lecture-ci qui le
                // voit) : une fois, sur la base neuve, plutôt qu'un plantage. Le collecteur des
                // remplacements peut l'avoir manqué, abonné après lui.
                if (!repository.isDatabaseLostSince(replacementsBefore)) throw exception
                // Base jamais remplacée (fichier resté là) : l'erreur remonte, un plantage plutôt
                // qu'un chargement sans fin.
                if (withTimeoutOrNull(DATABASE_REPLACEMENT_TIMEOUT_MS) { repository.awaitDatabaseReplacement(replacementsBefore) } == null) {
                    Log.e(TAG, "Home board opening failed on a lost database, never replaced", exception)
                    throw exception
                }
                Log.w(TAG, "Home board opening failed on a lost database, retried on the new one", exception)
                // La pile sauvée vise l'ancienne base : on repart de l'accueil de la neuve.
                try {
                    homeStack(savedStack = null)
                } catch (retryFailure: Exception) {
                    retryFailure.addSuppressed(exception)
                    throw retryFailure
                }
            }
            // Juste après l'ouverture de l'accueil, donc après la détection d'une perte. À part :
            // pendant le ménage, une relance de l'ouverture (accueil introuvable) doit rester possible.
            viewModelScope.launch { repository.sweepOrphanImages() }
        }
    }

    /** L'accueil, ou [savedStack] si elle part d'un écran de l'utilisateur ouvert. */
    private suspend fun homeStack(savedStack: List<Long>?): PersistentList<Long> {
        val homeBoardId = repository.ensureHomeBoard()
        // L'enfant était peut-être sur un autre onglet : la pile se garde si elle part d'un écran à lui.
        val profileId = repository.openProfileId.value
        return when {
            savedStack.isNullOrEmpty() -> persistentListOf(homeBoardId)
            savedStack.first() == homeBoardId -> savedStack.toPersistentList()
            profileId != null && repository.isScreenOf(savedStack.first(), profileId) -> savedStack.toPersistentList()
            else -> {
                Log.w(TAG, "Saved stack $savedStack does not start at a screen of profile $profileId, dropped")
                persistentListOf(homeBoardId)
            }
        }
    }

    private fun restoredMessage(): PersistentList<SentenceWord> =
        savedState.get<ArrayList<SavedWord>>(MESSAGE_KEY).orEmpty().map { it.toSentenceWord() }.toPersistentList()

    private fun display(
        board: Board?,
        stack: PersistentList<Long>,
        screens: List<Screen>,
        ancestorNames: Map<Long, String>,
    ): DisplayedBoard? {
        if (board == null) {
            // Un avertissement, pas une erreur : c'est aussi le chemin d'un écran supprimé dans les
            // Réglages pendant qu'il était affiché (la pile revient au premier écran).
            Log.w(TAG, "Board ${stack.last()} not found (stack $stack)")
            // Seulement si la pile n'a pas bougé entre-temps : sinon on dépilerait la grille d'un autre appui.
            navigation.update { current -> if (current == stack && current.size > 1) current.removingAt(current.lastIndex) else current }
            // L'accueil lui-même est introuvable (base vidée en cours d'usage) : sans relance, rien ne
            // s'afficherait plus jusqu'à la fin du processus. `ensureHomeBoard` remet le vocabulaire de
            // base et lève l'alerte si c'est une perte.
            if (stack.size == 1) reopenHome()
            // En édition, la case d'un dossier perdu s'ouvre dans l'éditeur : l'adulte peut encore la
            // supprimer ou la refaire, alors qu'un appui ne fait que revenir ici.
            val parentStack = stack.removingAt(stack.lastIndex)
            if (isEditing.value && parentStack.isNotEmpty() && navigation.value == parentStack) {
                openFolderCellEditor(parentId = parentStack.last(), folderId = stack.last(), whileShowing = parentStack)
            }
            // L'accueil réinséré garde son id : la pile ne change pas et le collecteur ne verrait rien.
            closePages()
            return null
        }
        // La racine supprimée alors qu'un de ses dossiers, partagé avec un autre écran, existe encore :
        // ni onglets ni taille. Par son nom et non par les onglets, vides aussi pour un utilisateur sans
        // écran, que l'accueil rouvrirait sur la même grille sans fin.
        if (stack.size > 1 && stack.first() !in ancestorNames) {
            Log.w(TAG, "Root ${stack.first()} of stack $stack not found, home reopened")
            reopenHome()
            return null
        }
        board.cells.filterNot { it.isInside(board.rowCount, board.columnCount) }.forEach { cell ->
            Log.w(TAG, "Cell ${cell.id} at (${cell.row}, ${cell.column}) is outside a ${board.rowCount} x ${board.columnCount} grid")
        }
        // A folder deleted lower in the stack is skipped: the shown board stays readable.
        val ancestorIds = stack.removingAt(stack.lastIndex)
        ancestorIds.filterNot { it in ancestorNames }.forEach { id -> Log.w(TAG, "Board $id below in stack $stack not found, left out of the path") }
        return DisplayedBoard(
            id = board.id,
            name = board.name,
            grid = layoutGrid(board.rowCount, board.columnCount, board.cells),
            canGoBack = stack.size > 1,
            rootId = stack.first(),
            screens = screens.toImmutableList(),
            ancestors = ancestorIds.mapNotNull { ancestorNames[it] }.toImmutableList(),
        )
    }
}
