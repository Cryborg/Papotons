package com.wobblebot.papotons.backup

import android.net.Uri
import android.database.sqlite.SQLiteException
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.ui.board.PHOTO_REQUEST_TIMEOUT_MS
import com.wobblebot.papotons.ui.board.STOP_TIMEOUT_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject

private const val TAG = "BackupViewModel"

/** What the backup section says after a job. */
enum class BackupMessage { Saved, SavedWithoutSomeImages, SaveFailed, SaveTooLarge, Restored, RestoredWithoutSomeImages, Recovered, NothingRecovered, RestoreFailed, NotPapotons, Unreadable, TooLarge, Invalid, NoDocumentApp }

@Immutable
data class BackupUiState(
    /** Un export, une lecture ou une restauration tourne : boutons grisés. */
    val isWorking: Boolean = false,
    val message: BackupMessage? = null,
    /** Une sauvegarde lue et valide, ou une copie abîmée relue, en attente de confirmation. */
    val pendingRestore: PendingRestore? = null,
    /**
     * Plusieurs copies abîmées relues : l'adulte choisit laquelle récupérer. Gardées pendant la
     * confirmation de l'une d'elles : l'annuler ramène au choix sans tout relire. Vide sinon.
     */
    val recoveryChoices: ImmutableList<PendingRestore> = persistentListOf(),
    /** Une copie de base abîmée existe : le bouton de récupération se montre. */
    val hasCorruptedCopies: Boolean = false,
    /** Also true when unknown: the « not saved » summary errs on the safe side. */
    val hasUnsavedChanges: Boolean = true,
    /** Les utilisateurs actuels, que la restauration remplacerait : la confirmation les nomme. */
    val currentProfileNames: ImmutableList<String> = persistentListOf(),
)

/**
 * Backup and restore, in the Settings only (the screen closes everything when they close).
 * The document is chosen by the system: the app sends nothing (invariant 1).
 */
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val store: BackupStore,
    repository: BoardRepository,
) : ViewModel() {
    private val section = MutableStateFlow(BackupUiState())

    val uiState: StateFlow<BackupUiState> = combine(
        section,
        repository.observeUnsavedChanges(),
        repository.observeProfiles(),
    ) { state, hasUnsavedChanges, profiles ->
        state.copy(hasUnsavedChanges = hasUnsavedChanges, currentProfileNames = profiles.map { it.name }.toImmutableList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BackupUiState())

    /** Remplaçable dans les tests. */
    internal var elapsedRealtimeMs: () -> Long = SystemClock::elapsedRealtime

    /** Quand le créateur ou le sélecteur de document a été ouvert ; `null` sans demande en cours. */
    private var documentRequestedAtMs: Long? = null

    /** The system opens another app for the document: leaving this way does not end the caregiver mode. */
    val isAwaitingDocument: Boolean get() = documentRequestedAtMs != null

    /** A backup being read: closing the Settings abandons it. */
    private var analysis: Job? = null

    /**
     * Only between an opening and its closing: the effect that follows the Settings restarts closed on
     * each rotation, and must not erase a message that arrived while the Settings were closed.
     */
    private var areSettingsOpen = false

    fun onSettingsOpened() {
        areSettingsOpen = true
        refreshCorruptedCopies()
    }

    init {
        // Dès la création : à la première ouverture, le bouton est déjà là (pas de saut sous TalkBack).
        refreshCorruptedCopies()
    }

    /** Relu à chaque ouverture : une copie peut naître pendant la session (corruption en cours d'usage). */
    private fun refreshCorruptedCopies() {
        viewModelScope.launch {
            val hasCopies = store.hasCorruptedCopies()
            section.update { it.copy(hasCorruptedCopies = hasCopies) }
        }
    }

    /**
     * Rend le nom proposé pour le fichier ([fileNamePattern] : un `%1$s` pour la date), ou `null`
     * si un document est déjà demandé : un double appui n'ouvre pas un second créateur.
     */
    fun onSaveRequested(fileNamePattern: String): String? {
        if (isAwaitingDocument) return null
        documentRequestedAtMs = elapsedRealtimeMs()
        return fileNamePattern.format(LocalDate.now().toString())
    }

    /** Faux si un document est déjà demandé : un double appui n'ouvre pas un second sélecteur. */
    fun onRestoreRequested(): Boolean {
        if (isAwaitingDocument) return false
        documentRequestedAtMs = elapsedRealtimeMs()
        return true
    }

    fun onDocumentRequestFailed() {
        documentRequestedAtMs = null
        section.update { it.copy(message = BackupMessage.NoDocumentApp) }
    }

    /**
     * The document created for the backup. False if it comes back more than [PHOTO_REQUEST_TIMEOUT_MS] after
     * the request: the adult has left, the caregiver mode must end, and the document is deleted if empty.
     */
    fun onSaveDocument(document: Uri?): Boolean {
        // No request in this process: it died while the document creator, opened by the adult in
        // caregiver mode, was up. Writing a backup destroys nothing: write it.
        val isInTime = takeRequestInTime() ?: true
        // Too late, even if cancelled: the adult has left, the caregiver mode ends.
        if (!isInTime) {
            if (document != null) viewModelScope.launch { store.deleteEmptyDocument(document) }
            return false
        }
        if (document == null) return true
        work(success = null, failure = BackupMessage.SaveFailed, isRestoring = false) {
            val leftOut = store.export(document)
            section.update { it.copy(message = if (leftOut == 0) BackupMessage.Saved else BackupMessage.SavedWithoutSomeImages) }
        }
        return true
    }

    /** La sauvegarde choisie. Faux si elle revient trop tard (voir [onSaveDocument]). */
    fun onRestoreDocument(document: Uri?): Boolean {
        val isInTime = takeRequestInTime() ?: return true
        if (!isInTime) return false
        if (document == null) return true
        analysis = work(success = null, failure = BackupMessage.RestoreFailed, isRestoring = true) {
            val pending = store.analyze(document)
            section.update { it.copy(pendingRestore = pending) }
        }
        return true
    }

    /** Relit les copies abîmées : rien, une seule à confirmer, ou plusieurs à choisir. */
    fun onRecoverRequested() {
        // Deux appuis avant que le bouton ne se grise : une seule lecture.
        if (section.value.isWorking) return
        analysis = work(success = null, failure = BackupMessage.RestoreFailed, isRestoring = true) {
            val found = store.analyzeCorruptedCopies()
            section.update {
                when (found.size) {
                    0 -> it.copy(message = BackupMessage.NothingRecovered)
                    1 -> it.copy(pendingRestore = found.single())
                    else -> it.copy(recoveryChoices = found.toImmutableList())
                }
            }
        }
    }

    fun onRecoveryChosen(choice: PendingRestore) {
        if (section.value.recoveryChoices.none { it === choice }) return
        section.update { it.copy(pendingRestore = choice) }
    }

    fun onCancelRecoveryChoice() {
        section.update { it.copy(recoveryChoices = persistentListOf()) }
    }

    fun onConfirmRestore() {
        val pending = section.value.pendingRestore ?: return
        section.update { it.copy(pendingRestore = null, recoveryChoices = persistentListOf()) }
        work(success = null, failure = BackupMessage.RestoreFailed, isRestoring = true) {
            val withoutImage = store.restore(pending)
            val message = when {
                pending.recovery != null -> BackupMessage.Recovered
                withoutImage == 0 -> BackupMessage.Restored
                else -> BackupMessage.RestoredWithoutSomeImages
            }
            section.update { it.copy(message = message) }
        }
    }

    fun onCancelRestore() {
        if (section.value.pendingRestore == null) return
        section.update { it.copy(pendingRestore = null) }
        viewModelScope.launch { store.discard() }
    }

    /**
     * Settings closed: a backup that was read but not confirmed is forgotten, and so is the message. A
     * message that arrives later (work still running) stays until the next opening.
     */
    fun onSettingsClosed() {
        if (!areSettingsOpen) return
        areSettingsOpen = false
        // A read still running must not put its confirmation back at the next opening.
        val wasAnalyzing = analysis?.isActive == true
        analysis?.cancel()
        analysis = null
        val hadPending = section.value.pendingRestore != null
        // La copie bloquante d'une lecture annulée peut durer encore : les boutons reviennent tout de suite.
        section.update {
            it.copy(
                pendingRestore = null,
                recoveryChoices = persistentListOf(),
                isWorking = it.isWorking && !wasAnalyzing,
                message = null,
            )
        }
        if (hadPending || wasAnalyzing) viewModelScope.launch { store.discard() }
    }

    /** `null` sans demande en cours ; sinon si le résultat arrive à temps. La demande est consommée. */
    private fun takeRequestInTime(): Boolean? {
        val requestedAt = documentRequestedAtMs ?: return null
        documentRequestedAtMs = null
        val isInTime = elapsedRealtimeMs() - requestedAt <= PHOTO_REQUEST_TIMEOUT_MS
        if (!isInTime) Log.i(TAG, "Document came back too late, ignored")
        return isInTime
    }

    /** [isRestoring] : un refus dit pourquoi la sauvegarde ne se restaure pas ; à l'export, c'est un échec. */
    private fun work(success: BackupMessage?, failure: BackupMessage, isRestoring: Boolean, block: suspend () -> Unit): Job {
        section.update { it.copy(isWorking = true, message = null) }
        return viewModelScope.launch {
            val message = try {
                block()
                success ?: section.value.message
            } catch (exception: CancellationException) {
                // Only closing the Settings cancels a job, and it has already given the buttons back: doing
                // it here, at the end of the copy, would ungrey those of a read started meanwhile.
                throw exception
            } catch (exception: BackupRefusedException) {
                Log.e(TAG, "Backup refused (${exception.reason}): ${exception.message}")
                when {
                    isRestoring -> exception.reason.toMessage()
                    // Permanent : réessayer ne servirait à rien, il faut alléger les grilles.
                    exception.reason == RefusalReason.TooLarge -> BackupMessage.SaveTooLarge
                    else -> failure
                }
            } catch (exception: Exception) {
                // Seuls les échecs prévus par `BackupStore` deviennent un message. Le reste est un bug : il
                // plante, pour qu'Android vitals le voie (l'appli n'a aucun rapport de plantage).
                if (exception !is IOException && exception !is SecurityException && exception !is SQLiteException) throw exception
                // La classe seulement : le message d'un fournisseur de documents cite souvent l'adresse.
                Log.e(TAG, "Backup work failed: ${exception.javaClass.simpleName}")
                failure
            }
            section.update { it.copy(isWorking = false, message = message) }
        }
    }
}

private fun RefusalReason.toMessage(): BackupMessage = when (this) {
    RefusalReason.NotPapotons -> BackupMessage.NotPapotons
    RefusalReason.Unreadable -> BackupMessage.Unreadable
    RefusalReason.TooLarge -> BackupMessage.TooLarge
    RefusalReason.Invalid -> BackupMessage.Invalid
}
