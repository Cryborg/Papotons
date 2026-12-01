package com.wobblebot.papotons.ui.board

import android.content.Intent
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.apps.AppAvailability
import com.wobblebot.papotons.apps.AppSession
import com.wobblebot.papotons.apps.InstalledApps
import com.wobblebot.papotons.apps.canLaunchApp
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.domain.AppLink
import com.wobblebot.papotons.domain.DEFAULT_APP_MINUTES
import com.wobblebot.papotons.ui.settings.SettingsWork
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val TAG = "AppsViewModel"

/** A write to the app list that changed nothing. */
enum class AppsFailure { NotSaved }

@Immutable
data class AppsUiState(
    /** The open user's apps, in their page order. */
    val apps: ImmutableList<AppLink> = persistentListOf(),
    /** A write is running: the buttons wait. */
    val isWorking: Boolean = false,
    val failure: AppsFailure? = null,
)

/**
 * The open user's apps: the child's page (availability, running session, launch) and their setup by
 * the adult (behind the gate).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppsViewModel @Inject constructor(
    private val repository: BoardRepository,
    private val installedApps: InstalledApps,
    val session: AppSession,
) : ViewModel() {
    private val work = SettingsWork<AppsFailure>(viewModelScope, TAG)

    val uiState: StateFlow<AppsUiState> = combine(
        repository.openProfileId.flatMapLatest { profileId -> if (profileId == null) flowOf(emptyList()) else repository.observeApps(profileId) },
        work.isWorking,
        work.failure,
    ) { apps, working, lastFailure ->
        AppsUiState(apps.toImmutableList(), working, lastFailure)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppsUiState())

    val canDrawOverlays: Boolean get() = installedApps.canDrawOverlays()

    /** Papotons resumed: the time is over, whatever the way back, and what Android allows is read again. */
    fun onResume() {
        session.stop()
        viewModelScope.launch { installedApps.refresh() }
    }

    /** The intent that opens [app] now; `null` if it cannot open or another one is running. */
    fun launchIntent(app: AppLink): Intent? {
        val availability = installedApps.availability(app)
        // Neither the app's name nor its package in the log: they are the user's choices.
        if (availability != AppAvailability.Available) Log.i(TAG, "App unavailable: $availability")
        if (session.isRunning) Log.i(TAG, "App session already running")
        if (!canLaunchApp(availability, session.isRunning)) return null
        return installedApps.launchIntent(app.packageName).also { if (it == null) Log.w(TAG, "App no longer installed") }
    }

    suspend fun launchableApps() = installedApps.launchable()

    /** When the Settings open: an old failure is no longer shown. */
    fun onShown() {
        work.clearFailure()
    }

    fun onAdd(packageName: String) = write { profileId -> repository.addApp(profileId, AppLink(packageName, DEFAULT_APP_MINUTES)) }

    /** Choosing the saved time again does nothing: no "not saved" for nothing. */
    fun onMinutesChosen(app: AppLink, minutes: Int) {
        if (app.minutes == minutes) return
        write { profileId -> repository.setAppMinutes(profileId, app.copy(minutes = minutes)) }
    }

    fun onRemove(packageName: String) = write { profileId -> repository.removeApp(profileId, packageName) }

    /** For the user open at the tap; none read yet shows a failure. */
    private fun write(action: suspend (profileId: Long) -> Unit) {
        val profileId = repository.openProfileId.value
        work.run(AppsFailure.NotSaved, profileId) { action(checkNotNull(profileId) { "No open profile" }) }
    }
}
