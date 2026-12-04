package com.wobblebot.papotons.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.board.ScreenDoesNotFitException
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
enum class ScreenFailure { NotCreated, NotChanged, DoesNotFit, NotDeleted, NotMoved, StillLinked, TooMany }

/** What [ScreensViewModel.onCreate] fails with. */
val CREATION_FAILURES = setOf(ScreenFailure.NotCreated, ScreenFailure.TooMany)

/** What [ScreensViewModel.onEdit] fails with. */
val EDIT_FAILURES = setOf(ScreenFailure.NotChanged, ScreenFailure.DoesNotFit)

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
    fun onCreate(name: String, size: BoardSize, onCreated: (Long) -> Unit = {}) = work.run(::creationFailure, targetId = null) {
        onCreated(repository.createScreen(name, size))
    }

    /** The name, and the size if [size] is not `null`, together. */
    fun onEdit(screenId: Long, name: String, size: BoardSize?) = work.run(::editFailure, screenId) { repository.editScreen(screenId, name, size) }

    /** For a screen's dialog. Empty if the read fails: the refusal on save will say it. */
    suspend fun blockedSizes(screenId: Long): Map<BoardSize, String> = work.read(emptyMap(), screenId) { repository.blockedScreenSizes(screenId) }

    /** Les photos de ses cases sont effacées après la suppression en base : jamais avant. */
    fun onDelete(screenId: Long) = work.run(::deletionFailure, screenId) {
        repository.deleteScreen(screenId).forEach { photos.delete(it) }
    }

    /** [targetIndex]: the rank aimed at in tab order. [onNotMoved]: called on failure, nothing was written. */
    fun onMove(screenId: Long, targetIndex: Int, onNotMoved: () -> Unit = {}) = work.run(
        failureOf = { _ ->
            onNotMoved()
            ScreenFailure.NotMoved
        },
        targetId = screenId,
    ) { repository.moveScreen(screenId, targetIndex) }

    private fun creationFailure(exception: Exception) =
        if (exception is TooManyScreensException) ScreenFailure.TooMany else ScreenFailure.NotCreated

    private fun editFailure(exception: Exception) =
        if (exception is ScreenDoesNotFitException) ScreenFailure.DoesNotFit else ScreenFailure.NotChanged

    private fun deletionFailure(exception: Exception) =
        if (exception is ScreenStillLinkedException) ScreenFailure.StillLinked else ScreenFailure.NotDeleted
}
