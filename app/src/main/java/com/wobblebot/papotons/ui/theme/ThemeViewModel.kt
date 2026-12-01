package com.wobblebot.papotons.ui.theme

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.data.profile.LastThemeStore
import com.wobblebot.papotons.domain.ThemeChoice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private const val TAG = "ThemeViewModel"

/**
 * The open user's theme, for the whole app. Light or dark is decided in Compose (it may follow the
 * system). At launch, the last theme retained stands in until the open user is read, then that user's
 * theme takes over and is retained for the next launch.
 */
@HiltViewModel
class ThemeViewModel @Inject constructor(repository: BoardRepository, lastThemeStore: LastThemeStore) : ViewModel() {
    /** `null` until the last theme retained is read: the launch splash stays up meanwhile. */
    val theme: StateFlow<ThemeChoice?> = flow {
        // `null` when nothing could be read: the first theme read is then retained, whatever it is.
        var retained = lastThemeStore.read()
        emit(retained ?: ThemeChoice.LIGHT)
        combine(repository.observeProfiles(), repository.openProfileId) { profiles, openProfileId ->
            profiles.firstOrNull { it.id == openProfileId }?.theme
        }
            // An open user missing from the list (being switched, deleted) keeps the theme shown.
            .filterNotNull()
            .distinctUntilChanged()
            .collect { theme ->
                emit(theme)
                if (theme != retained) {
                    lastThemeStore.write(theme)
                    retained = theme
                }
            }
    }
        // An unreadable base is not the theme's to report: it only keeps the one shown.
        .catch { Log.e(TAG, "Open user's theme could not be read", it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
