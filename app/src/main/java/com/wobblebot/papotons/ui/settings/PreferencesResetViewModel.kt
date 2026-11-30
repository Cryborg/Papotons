package com.wobblebot.papotons.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.data.PreferencesReset
import com.wobblebot.papotons.data.PreferencesResetRepository
import com.wobblebot.papotons.ui.board.STOP_TIMEOUT_MS
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

private const val TAG = "PreferencesResetViewModel"

/** The "preferences reset" notice on the Settings home. */
@HiltViewModel
class PreferencesResetViewModel @Inject constructor(private val repository: PreferencesResetRepository) : ViewModel() {
    val reset: StateFlow<PreferencesReset> = repository.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PreferencesReset.None)

    /** [shown]: the notice drawn when the adult tapped, never a newer one they have not read. */
    fun onAcknowledge(shown: PreferencesReset) {
        viewModelScope.launch {
            try {
                repository.acknowledge(shown)
            } catch (exception: IOException) {
                // The notice stays shown, so the adult can dismiss it again.
                Log.e(TAG, "Preferences reset could not be acknowledged", exception)
            }
        }
    }
}
