package com.wobblebot.papotons.ui.board

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.keyboard.KeyboardLayoutStore
import com.wobblebot.papotons.domain.KeyboardLayout
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The keyboard layout of the open user, and its switch key. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class KeyboardViewModel @Inject constructor(
    private val repository: BoardRepository,
    private val store: KeyboardLayoutStore,
) : ViewModel() {
    val layout: StateFlow<KeyboardLayout> = repository.openProfileId
        .filterNotNull()
        .flatMapLatest(store::layout)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), KeyboardLayout.DEFAULT)

    /**
     * The switch key, with the layout it showed: an explicit target, so a double tap read on a
     * stale layout writes the same one twice instead of switching back.
     */
    fun onSwitchLayout(shown: KeyboardLayout) {
        val profileId = repository.openProfileId.value ?: return
        viewModelScope.launch { store.setLayout(profileId, shown.switched()) }
    }
}
