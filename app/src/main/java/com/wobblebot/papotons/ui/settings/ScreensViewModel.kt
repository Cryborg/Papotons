package com.wobblebot.papotons.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.ScreenStillLinkedException
import com.wobblebot.papotons.data.board.TooManyScreensException
import com.wobblebot.papotons.data.photo.PhotoStore
import com.wobblebot.papotons.domain.BoardSize
import com.wobblebot.papotons.ui.board.STOP_TIMEOUT_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private const val TAG = "ScreensViewModel"

/** Une action sur les écrans qui n'a rien changé. */
enum class ScreenFailure { NotCreated, NotRenamed, NotDeleted, NotMoved, StillLinked, TooMany }

/** What [ScreensViewModel.onCreate] fails with. */
val CREATION_FAILURES = setOf(ScreenFailure.NotCreated, ScreenFailure.TooMany)

/** Les écrans eux-mêmes viennent de la grille affichée ([com.wobblebot.papotons.ui.board.DisplayedBoard.screens]). */
@Immutable
data class ScreensUiState(
    /** Une écriture tourne : les boutons attendent (un double appui sur « Monter » ne défait pas le premier). */
    val isWorking: Boolean = false,
    val failure: ScreenFailure? = null,
)

/** Les écrans de l'utilisateur ouvert, dans les Réglages (derrière le contrôle des adultes). */
@HiltViewModel
class ScreensViewModel @Inject constructor(
    private val repository: BoardRepository,
    private val photos: PhotoStore,
) : ViewModel() {
    private val work = SettingsWork<ScreenFailure>(viewModelScope, TAG)

    val uiState: StateFlow<ScreensUiState> = combine(work.isWorking, work.failure, ::ScreensUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ScreensUiState())

    /** À l'ouverture des Réglages : un ancien échec ne s'affiche plus. */
    fun onShown() {
        work.clearFailure()
    }

    /** [onCreated] receives the new screen's id once it is written. */
    fun onCreate(name: String, size: BoardSize, withCoreVocabulary: Boolean, onCreated: (Long) -> Unit = {}) = work.run(::creationFailure, targetId = null) {
        onCreated(repository.createScreen(name, size, withCoreVocabulary))
    }

    fun onRename(screenId: Long, name: String) = work.run(ScreenFailure.NotRenamed, screenId) { repository.renameScreen(screenId, name) }

    /** Les photos de ses cases sont effacées après la suppression en base : jamais avant. */
    fun onDelete(screenId: Long) = work.run(::deletionFailure, screenId) {
        repository.deleteScreen(screenId).forEach { photos.delete(it) }
    }

    /** [targetIndex] : le rang visé dans l'ordre des onglets. */
    fun onMove(screenId: Long, targetIndex: Int) = work.run(ScreenFailure.NotMoved, screenId) { repository.moveScreen(screenId, targetIndex) }

    private fun creationFailure(exception: Exception) =
        if (exception is TooManyScreensException) ScreenFailure.TooMany else ScreenFailure.NotCreated

    private fun deletionFailure(exception: Exception) =
        if (exception is ScreenStillLinkedException) ScreenFailure.StillLinked else ScreenFailure.NotDeleted
}
