package com.wobblebot.papotons.apps

import android.content.Intent
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.data.board.BoardRepository
import com.wobblebot.papotons.ui.board.STOP_TIMEOUT_MS
import com.wobblebot.papotons.ui.settings.SettingsWork
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

private const val TAG = "AppsViewModel"

/** A write to the app list that changed nothing. */
enum class AppsFailure { NotSaved }

@Immutable
data class AppsUiState(
    /** The open user's apps, in their list order. */
    val apps: ImmutableList<AppLink> = persistentListOf(),
    /** A write is running: the buttons wait. */
    val isWorking: Boolean = false,
    val failure: AppsFailure? = null,
    val usage: AppUsage = AppUsage(),
    /** The day the time left is counted for, read again when the apps menu opens. */
    val today: Long = 0,
) {
    fun remainingMs(app: AppLink): Long = remainingMs(app.minutes, usage.usedMs(app.packageName, today))
}

/** What [launchApp] needs to open an app for the time it has left today. */
@Immutable
data class PlannedLaunch(val intent: Intent, val launch: AppLaunch, val durationMs: Long)

/**
 * The open user's apps: the child's menu (availability, running session, launch) and their setup by
 * the adult (behind the gate).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AppsViewModel @Inject constructor(
    private val repository: BoardRepository,
    private val installedApps: InstalledApps,
    private val usageStore: AppUsageStore,
    val session: AppSession,
) : ViewModel() {
    private val work = SettingsWork<AppsFailure>(viewModelScope, TAG)

    @VisibleForTesting
    internal var currentDay: () -> Long = { LocalDate.now().toEpochDay() }

    private val today = MutableStateFlow(currentDay())

    // One user's apps and their usage together: never one user's list with another's time.
    private val appsAndUsage = repository.openProfileId.flatMapLatest { profileId ->
        if (profileId == null) flowOf(emptyList<AppLink>() to AppUsage()) else combine(repository.observeApps(profileId), usageStore.usage(profileId), ::Pair)
    }

    val uiState: StateFlow<AppsUiState> = combine(appsAndUsage, work.isWorking, work.failure, today) { (apps, usage), working, lastFailure, day ->
        AppsUiState(apps.toImmutableList(), working, lastFailure, usage, day)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AppsUiState())

    /** The menu counts the time left for the day it opens on: past midnight, the time is back. */
    fun onMenuOpened() {
        today.value = currentDay()
    }

    val canDrawOverlays: Boolean get() = installedApps.canDrawOverlays()

    /** Papotons resumed: the session is over, whatever the way back, and what Android allows is read again. */
    fun onResume() {
        session.stop()
        viewModelScope.launch { installedApps.refresh() }
    }

    /**
     * How to open [app] now, for all the time it has left today; `null` if it cannot open, has no
     * time left or another one is running.
     */
    fun plannedLaunch(app: AppLink): PlannedLaunch? {
        val profileId = repository.openProfileId.value ?: return null
        val day = currentDay()
        val remainingMs = remainingMs(app.minutes, uiState.value.usage.usedMs(app.packageName, day))
        val availability = installedApps.availability(app)
        // Neither the app's name nor its package in the log: they are the user's choices.
        if (availability != AppAvailability.Available) Log.i(TAG, "App unavailable: $availability")
        if (session.isRunning) Log.i(TAG, "App session already running")
        if (!canLaunchFor(remainingMs)) Log.i(TAG, "No app time left today")
        if (!canLaunchApp(availability, session.isRunning, remainingMs)) return null
        val intent = installedApps.launchIntent(app.packageName)
        if (intent == null) {
            Log.w(TAG, "App no longer installed")
            return null
        }
        return PlannedLaunch(intent, AppLaunch(profileId, app.packageName, day), remainingMs)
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
