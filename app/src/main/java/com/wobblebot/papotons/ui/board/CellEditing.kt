package com.wobblebot.papotons.ui.board

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.util.Log
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.CellChangedException
import com.wobblebot.papotons.data.board.CellNotFoundException
import com.wobblebot.papotons.data.board.FolderNotLinkableException
import com.wobblebot.papotons.data.photo.PhotoStore
import com.wobblebot.papotons.data.pictogram.ArasaacClient
import com.wobblebot.papotons.data.pictogram.PictogramStore
import com.wobblebot.papotons.data.pictogram.TooManyResultsException
import com.wobblebot.papotons.data.pictogram.isSearchable
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.domain.CellContent
import com.wobblebot.papotons.domain.FolderChoice
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException

private const val TAG = "CellEditing"
private const val PARALLEL_THUMBNAILS = 4

/** Au-delà, une photo revenue de l'appli photo est ignorée et l'édition se termine. */
internal const val PHOTO_REQUEST_TIMEOUT_MS = 2 * 60 * 1000L

/**
 * L'édition d'une case pour [BoardViewModel], dans sa portée [scope] : l'éditeur, sa photo, la
 * recherche de picto et l'écriture. [openRootBoardId] lit le bas de la pile ouverte ; [folderSize] la
 * taille des dossiers de l'écran affiché ; [onPhotoTooLate] termine le mode accompagnant quand une photo revient
 * trop tard.
 */
internal class CellEditing(
    private val scope: CoroutineScope,
    private val repository: BoardRepository,
    private val arasaac: ArasaacClient,
    private val pictogramStore: PictogramStore,
    private val photos: PhotoStore,
    private val elapsedRealtimeMs: () -> Long,
    private val openRootBoardId: () -> Long,
    private val folderSize: () -> BoardSize,
    private val onPhotoTooLate: () -> Unit,
) {
    private val mutableEditor = MutableStateFlow<CellEditorState?>(null)
    val editor: StateFlow<CellEditorState?> = mutableEditor.asStateFlow()
    private var writeCount = 0L

    /** La recherche ouverte, ses images téléchargées, et le picto choisi : jamais sauvés, comme l'édition. */
    private val mutablePictogramSearch = MutableStateFlow<PictogramSearchState?>(null)
    val pictogramSearch: StateFlow<PictogramSearchState?> = mutablePictogramSearch.asStateFlow()
    private var searchJob: Job? = null
    private val foundBytes = HashMap<Long, ByteArray>()
    private var chosenBytes: Pair<Long, ByteArray>? = null

    /** Change à chaque recherche : une vignette d'une recherche remplacée ne touche plus rien. */
    private var searchCount = 0L

    /** Une photo préparée dans l'éditeur et écrite dans aucune case : à effacer si on y renonce. */
    private var unsavedPhoto: String? = null

    /** Change à chaque photo demandée ou abandonnée : un import arrivé trop tard est jeté. */
    private var photoCount = 0L

    /** Change à chaque import lancé : seul le dernier vide la prise de vue. */
    private var importCount = 0L

    /** Depuis quand l'appli photo ou le sélecteur sont ouverts ; `null` sinon. */
    private var photoRequestedAtMs: Long? = null
    private var cameraCapture: Uri? = null

    val isAwaitingPhoto: Boolean get() = photoRequestedAtMs != null

    /** Depuis quand la page d'Android « afficher par-dessus les autres applis » est ouverte ; `null` sinon. */
    private var overlayPermissionRequestedAtMs: Long? = null

    val isAwaitingOverlayPermission: Boolean get() = overlayPermissionRequestedAtMs != null

    fun onOverlayPermissionRequested() {
        overlayPermissionRequestedAtMs = elapsedRealtimeMs()
    }

    fun onOverlayPermissionRequestFailed() {
        overlayPermissionRequestedAtMs = null
    }

    /**
     * Papotons revient au premier plan. Attendu au retour plutôt qu'au résultat : la page d'Android
     * peut s'ouvrir dans sa propre tâche et rendre un résultat avant même que Papotons ne passe par
     * `ON_STOP`. Revenu trop tard, comme une photo : le mode accompagnant se termine.
     */
    fun onReturnToForeground() {
        val requestedAt = overlayPermissionRequestedAtMs ?: return
        overlayPermissionRequestedAtMs = null
        if (elapsedRealtimeMs() - requestedAt > PHOTO_REQUEST_TIMEOUT_MS) {
            Log.i(TAG, "Came back too late from the overlay permission page, caregiver mode ended")
            onPhotoTooLate()
        }
    }

    fun open(target: EditTarget) {
        val opened = CellEditorState(target)
        mutableEditor.value = opened
        scope.launch { readFolderFacts(opened) }
    }

    /**
     * Ce que l'éditeur dit des dossiers : ceux qu'un emplacement libre peut ouvrir, ou le partage d'une
     * case-dossier. Appliqué seulement à l'éditeur qui l'a demandé ; illisible, l'éditeur reste celui
     * d'un dossier seul (message de suppression complète, le plus prudent).
     */
    private suspend fun readFolderFacts(opened: CellEditorState) {
        try {
            when (val target = opened.target) {
                is EditTarget.NewCell -> {
                    val choices = repository.folderChoices(target.boardId, folderSize()).toImmutableList()
                    updateIfStillOpen(opened) { it.copy(folderChoices = choices) }
                }
                is EditTarget.ExistingCell -> {
                    val folderBoardId = target.cell.linkedBoardId ?: return
                    val isShared = repository.isSharedFolder(folderBoardId)
                    updateIfStillOpen(opened) { it.copy(isSharedFolder = isShared) }
                }
            }
        } catch (exception: SQLiteException) {
            Log.e(TAG, "Folders of board ${opened.target.boardId} could not be read", exception)
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: IllegalStateException) {
            // Base fermée (remplacée ou restaurée) : comme une lecture ratée.
            Log.e(TAG, "Folders of board ${opened.target.boardId} could not be read", exception)
        }
    }

    /**
     * Seulement l'éditeur [opened], et jamais pendant une écriture : sa fin compare l'éditeur à celui
     * qu'elle a posé, et un éditeur changé entre-temps resterait figé en écriture.
     */
    private fun updateIfStillOpen(opened: CellEditorState, change: (CellEditorState) -> CellEditorState) {
        mutableEditor.update { if (it != null && it.openingId == opened.openingId && !it.isWriting) change(it) else it }
    }

    /**
     * Le dossier existant que la nouvelle case ouvrira, ou `null` pour un nouveau dossier. Le picto ou
     * la photo choisis avant sont oubliés : le dossier apporte le sien au brouillon (dans le geste de
     * l'éditeur), et l'éditeur les réappliquerait par-dessus (rotation).
     */
    fun onFolderChosen(choice: FolderChoice?) {
        if (mutableEditor.value?.isWriting == true) return
        if (choice != null) forgetChosenPicture()
        mutableEditor.update { it?.copy(chosenFolder = choice) }
    }

    /** Ferme l'éditeur sans garde : la photo prise et pas enregistrée part avec lui. */
    fun close() {
        mutableEditor.value = null
        chosenBytes = null
        discardUnsavedPhoto()
    }

    fun onEditorClose() {
        mutableEditor.update { current -> if (current?.isWriting == true) current else null }
        if (mutableEditor.value == null) {
            chosenBytes = null
            discardUnsavedPhoto()
        }
    }

    /** Juste avant d'ouvrir l'appli photo : le fichier où elle écrit, vidé d'avance. */
    fun onCameraRequested(): Uri {
        photoRequestedAtMs = elapsedRealtimeMs()
        return photos.freshCameraCapture().also { cameraCapture = it }
    }

    fun onGalleryRequested() {
        photoRequestedAtMs = elapsedRealtimeMs()
    }

    /** Aucune appli photo ni sélecteur : un message, jamais un plantage. */
    fun onPhotoRequestFailed() {
        photoRequestedAtMs = null
        mutableEditor.update { it?.copy(photoFailure = PhotoFailure.NoPhotoApp) }
    }

    /** L'appareil photo a rendu la main ; [isSaved] faux si l'adulte a renoncé. */
    fun onCameraResult(isSaved: Boolean) {
        onPhotoResult(if (isSaved) cameraCapture else null)
    }

    /**
     * Une photo revenue de l'appareil photo ou du sélecteur. Revenue plus de [PHOTO_REQUEST_TIMEOUT_MS]
     * après la demande, l'adulte est sans doute parti et l'enfant a repris la tablette dans la tâche
     * de l'appli photo : l'édition se termine, la photo est ignorée.
     */
    fun onPhotoResult(source: Uri?) {
        // Process killed while the camera was open: the photo the adult took must not stay in the cache.
        val requestedAt = photoRequestedAtMs ?: run {
            photos.discardCameraCapture()
            return
        }
        photoRequestedAtMs = null
        if (elapsedRealtimeMs() - requestedAt > PHOTO_REQUEST_TIMEOUT_MS) {
            Log.i(TAG, "Photo came back too late, caregiver mode ended")
            photos.discardCameraCapture()
            onPhotoTooLate()
            return
        }
        // Pendant une écriture, l'éditeur ne change pas (la photo en cours de validation lui appartient).
        if (source == null || mutableEditor.value == null || mutableEditor.value?.isWriting == true) {
            photos.discardCameraCapture()
            return
        }
        val photoNumber = ++photoCount
        val importNumber = ++importCount
        mutableEditor.update { it?.copy(isImportingPhoto = true, photoFailure = null) }
        scope.launch {
            val name = photos.prepare(source)
            // « Retirer » rend les boutons pendant l'import : une photo demandée depuis écrit peut-être
            // déjà dans la prise de vue, c'est son propre retour qui la videra.
            if (importNumber == importCount && photoRequestedAtMs == null) photos.discardCameraCapture()
            if (photoNumber != photoCount || mutableEditor.value == null) {
                if (name != null) photos.delete(name)
                return@launch
            }
            if (name == null) {
                mutableEditor.update { it?.copy(isImportingPhoto = false, photoFailure = PhotoFailure.UnusableImage) }
                return@launch
            }
            discardUnsavedPhoto()
            unsavedPhoto = name
            // Une photo remplace le picto : la règle de priorité ne sert qu'aux données incohérentes.
            chosenBytes = null
            mutableEditor.update { it?.copy(isImportingPhoto = false, chosenPhoto = name, chosenPictogram = null) }
        }
    }

    private fun discardUnsavedPhoto() {
        photoCount++
        val name = unsavedPhoto ?: return
        unsavedPhoto = null
        scope.launch { photos.delete(name) }
    }

    /**
     * Ouvre la recherche, le champ prérempli avec [query] (le libellé de la case). Rien ne part
     * avant « Chercher » : le libellé peut être un prénom, l'adulte lit d'abord l'avertissement.
     */
    fun onSearchOpen(query: String) {
        if (mutableEditor.value == null) return
        mutablePictogramSearch.value = PictogramSearchState(query)
    }

    /** « Retirer » dans l'éditeur : le choix fait dans la recherche est oublié (une rotation ne le remet pas). */
    fun onChosenPictogramRemoved() {
        // Pendant une écriture, l'éditeur ne change pas : son résultat doit pouvoir le refermer.
        if (mutableEditor.value?.isWriting == true) return
        forgetChosenPicture()
    }

    private fun forgetChosenPicture() {
        chosenBytes = null
        // Un import en cours est abandonné avec : l'éditeur ne reste pas bloqué à l'attendre.
        discardUnsavedPhoto()
        mutableEditor.update { it?.copy(chosenPictogram = null, chosenPhoto = null, isImportingPhoto = false, photoFailure = null) }
    }

    /**
     * Une recherche remplace la précédente (annulée, connexions fermées). Vignettes 4 à la fois au
     * plus ; une vignette qui échoue reste grise, les autres s'affichent.
     */
    fun onSearch(query: String) {
        searchJob?.cancel()
        foundBytes.clear()
        val searchNumber = ++searchCount
        if (!isSearchable(query)) {
            mutablePictogramSearch.value = PictogramSearchState(query)
            return
        }
        mutablePictogramSearch.value = PictogramSearchState(query, SearchStatus.Loading)
        searchJob = scope.launch {
            val results = try {
                arasaac.search(query)
            } catch (exception: TooManyResultsException) {
                if (searchNumber == searchCount) mutablePictogramSearch.update { it?.copy(status = SearchStatus.TooManyResults) }
                return@launch
            } catch (exception: IOException) {
                // Une recherche déjà remplacée (son délai expire après coup) ne touche plus rien.
                if (searchNumber != searchCount) return@launch
                // Ni connexion ni réponse lisible : l'adulte a « Réessayer ».
                Log.w(TAG, "Pictogram search failed", exception)
                mutablePictogramSearch.update { it?.copy(status = SearchStatus.Failed) }
                return@launch
            }
            if (searchNumber != searchCount) return@launch
            mutablePictogramSearch.update { current ->
                current?.copy(status = SearchStatus.Done, results = results.map { FoundPictogram(it.id, it.keyword) }.toImmutableList())
            }
            val permits = Semaphore(PARALLEL_THUMBNAILS)
            coroutineScope {
                for (result in results) {
                    launch { permits.withPermit { loadThumbnail(result.id, searchNumber) } }
                }
            }
        }
    }

    private suspend fun loadThumbnail(pictogramId: Long, searchNumber: Long) {
        val bytes = try {
            arasaac.download(pictogramId)
        } catch (exception: IOException) {
            Log.w(TAG, "Thumbnail $pictogramId failed", exception)
            return
        }
        val image = pictogramStore.decode(bytes) ?: return
        if (searchNumber != searchCount) return
        foundBytes[pictogramId] = bytes
        mutablePictogramSearch.update { current ->
            current?.copy(results = current.results.map { if (it.id == pictogramId) it.copy(image = image) else it }.toImmutableList())
        }
    }

    /** Le picto choisi va dans l'éditeur ; il n'est gardé sur l'appareil qu'à l'« Enregistrer ». */
    fun onSearchPick(pictogramId: Long) {
        val bytes = foundBytes[pictogramId] ?: return
        val image = mutablePictogramSearch.value?.results?.firstOrNull { it.id == pictogramId }?.image ?: return
        chosenBytes = pictogramId to bytes
        // Un picto remplace la photo choisie.
        discardUnsavedPhoto()
        mutableEditor.update { it?.copy(chosenPictogram = ChosenPictogram(pictogramId, image), chosenPhoto = null, photoFailure = null) }
        onSearchClose()
    }

    fun onSearchClose() {
        searchCount++
        searchJob?.cancel()
        searchJob = null
        foundBytes.clear()
        mutablePictogramSearch.value = null
    }

    /** [asFolder] ne compte que pour une nouvelle case : une case existante garde son type ; un nouveau dossier prend [folderSize]. */
    fun onEditorSave(content: CellContent, asFolder: Boolean, folderSize: BoardSize) {
        if (mutableEditor.value?.isImportingPhoto == true) return
        val chosenFolder = mutableEditor.value?.chosenFolder
        writeFromEditor { target, writeToken ->
            // La photo validée d'abord ; validation idempotente : un nouvel essai après un échec en
            // base réutilise le même fichier.
            val photo = content.photoFile
            // Seules deux photos peuvent être écrites : celle choisie ici, ou celle que la case a déjà.
            // Une autre (brouillon en retard d'une frame) viserait un fichier peut-être effacé.
            if (photo != null && photo != unsavedPhoto && photo != (target as? EditTarget.ExistingCell)?.cell?.photoFile) {
                throw IOException("Photo is not this editor's")
            }
            // L'écriture prend la photo en charge : un « Terminer » ou un départ pendant qu'elle tourne
            // ne doit pas effacer un fichier que la case va viser. Rendue à l'éditeur si l'écriture échoue.
            val ownedPhoto = photo?.takeIf { it == unsavedPhoto }
            if (ownedPhoto != null) unsavedPhoto = null
            try {
                // Seule la photo choisie dans cet éditeur est à valider : une photo déjà dans la case l'est,
                // et l'exiger bloquerait l'édition d'une case dont le fichier a disparu.
                if (ownedPhoto != null && !photos.commit(ownedPhoto)) throw IOException("Photo could not be committed")
                writeCellContent(target, content, asFolder, folderSize, chosenFolder)
            } catch (exception: Exception) {
                if (ownedPhoto != null) {
                    // Rendue à son éditeur s'il est toujours là ; sinon elle n'est plus à personne, et
                    // on n'efface qu'elle (jamais la photo d'un éditeur ouvert depuis).
                    if (mutableEditor.value?.writeToken == writeToken && unsavedPhoto == null) {
                        unsavedPhoto = ownedPhoto
                    } else {
                        photos.delete(ownedPhoto)
                    }
                }
                throw exception
            }
        }
    }

    /** Picto choisi gardé, case écrite, puis ancienne photo effacée si elle n'appartient plus à personne. */
    private suspend fun writeCellContent(
        target: EditTarget,
        content: CellContent,
        asFolder: Boolean,
        folderSize: BoardSize,
        chosenFolder: FolderChoice?,
    ) {
        // Le picto choisi d'abord : la case ne vise jamais un picto absent de l'appareil (invariant 2).
        val chosen = chosenBytes
        if (chosen != null && content.pictogramId == chosen.first && !pictogramStore.store(chosen.first, chosen.second)) {
            throw IOException("Pictogram ${chosen.first} could not be stored")
        }
        when (target) {
            is EditTarget.NewCell ->
                when {
                    !asFolder -> repository.addWord(target.boardId, target.row, target.column, content)
                    chosenFolder != null -> repository.addFolderLink(target.boardId, target.row, target.column, content, chosenFolder.boardId)
                    // Un dossier de grandes cases reste en grandes cases.
                    else -> repository.addFolder(target.boardId, target.row, target.column, content, folderSize)
                }
            is EditTarget.ExistingCell -> {
                // L'ancienne photo est lue en base, dans la transaction : jamais un instantané périmé.
                val previousPhoto = repository.updateCell(target.cell, content)
                // Écrite en base : l'ancienne photo, remplacée ou retirée, n'appartient plus à personne.
                if (previousPhoto != null && previousPhoto != content.photoFile) photos.delete(previousPhoto)
            }
        }
    }

    fun onEditorDelete() {
        writeFromEditor { target, writeToken ->
            if (target is EditTarget.ExistingCell) {
                val deletedPhotos = repository.deleteCell(target.cell, target.boardId, openRootBoardId = openRootBoardId())
                for (photo in deletedPhotos) photos.delete(photo)
                // La photo choisie dans CET éditeur seulement, s'il est encore là.
                if (mutableEditor.value?.writeToken == writeToken) discardUnsavedPhoto()
            }
        }
    }

    /** [write] reçoit la cible et le jeton de l'écriture : elle ne touche qu'à ce qui est à elle. */
    private fun writeFromEditor(write: suspend (EditTarget, Long) -> Unit) {
        val current = mutableEditor.value ?: return
        if (current.isWriting) return
        val writing = current.copy(isWriting = true, failure = null, writeToken = ++writeCount)
        mutableEditor.value = writing
        scope.launch {
            // Le résultat ne touche que l'éditeur qui l'a lancé : fermé (Terminer, départ) ou rouvert
            // entre-temps, un autre éditeur ne se referme pas et n'affiche pas l'échec d'un autre.
            try {
                write(current.target, writing.writeToken)
                if (mutableEditor.compareAndSet(writing, null)) chosenBytes = null
            } catch (exception: SQLiteConstraintException) {
                // Emplacement pris entre-temps (un « + » pas encore rafraîchi) : rien n'est écrit.
                reportEditFailure(current, writing, EditFailure.SlotTakenOrCellGone, exception)
            } catch (exception: CellNotFoundException) {
                reportEditFailure(current, writing, EditFailure.SlotTakenOrCellGone, exception)
            } catch (exception: CellChangedException) {
                reportEditFailure(current, writing, EditFailure.SlotTakenOrCellGone, exception)
            } catch (exception: FolderNotLinkableException) {
                // Liste des dossiers périmée : celui choisi a disparu ou ne peut plus s'ouvrir d'ici.
                reportEditFailure(current, writing, EditFailure.SlotTakenOrCellGone, exception)
            } catch (exception: SQLiteException) {
                // Disque plein : rien n'est écrit à moitié (transactions).
                reportEditFailure(current, writing, EditFailure.Storage, exception)
            } catch (exception: IOException) {
                // Marqueur des copies ou picto choisi impossible à écrire : rien n'a été écrit en base.
                reportEditFailure(current, writing, EditFailure.Storage, exception)
            } catch (exception: CancellationException) {
                // Une IllegalStateException elle aussi : un écran qui part n'est pas un échec.
                throw exception
            } catch (exception: IllegalStateException) {
                // Base fermée (remplacée ou restaurée pendant l'écriture) : un message, pas un plantage.
                reportEditFailure(current, writing, EditFailure.Storage, exception)
            }
        }
    }

    private fun reportEditFailure(current: CellEditorState, writing: CellEditorState, failure: EditFailure, exception: Exception) {
        // Ni libellé ni contenu dans le journal : ce sont les mots de l'utilisateur.
        Log.e(TAG, "Edit on board ${current.target.boardId} failed ($failure)", exception)
        mutableEditor.compareAndSet(writing, current.copy(isWriting = false, failure = failure))
    }
}
