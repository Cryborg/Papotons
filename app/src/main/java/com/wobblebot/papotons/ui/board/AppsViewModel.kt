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

/** Une écriture de la liste des applis qui n'a rien changé. */
enum class AppsFailure { NotSaved }

@Immutable
data class AppsUiState(
    /** Les applis de l'utilisateur ouvert, dans l'ordre de leur page. */
    val apps: ImmutableList<AppLink> = persistentListOf(),
    /** Une écriture tourne : les boutons attendent. */
    val isWorking: Boolean = false,
    val failure: AppsFailure? = null,
)

/**
 * Les applis de l'utilisateur ouvert : la page de l'enfant (disponibilité, session en cours, lancement)
 * et leur réglage par l'adulte (derrière le contrôle).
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

    /** Papotons a repris : le temps est fini, quel que soit le chemin du retour ; ce qu'Android permet se relit. */
    fun onResume() {
        session.stop()
        viewModelScope.launch { installedApps.refresh() }
    }

    /** L'intent qui ouvre [app] maintenant ; `null` si elle ne peut pas s'ouvrir, ou si une autre est en cours. */
    fun launchIntent(app: AppLink): Intent? {
        val availability = installedApps.availability(app)
        // Ni le nom de l'appli ni son paquet au journal : ce sont les choix de l'utilisateur.
        if (availability != AppAvailability.Available) Log.i(TAG, "App unavailable: $availability")
        if (!canLaunchApp(availability, session.isRunning)) return null
        return installedApps.launchIntent(app.packageName).also { if (it == null) Log.w(TAG, "App no longer installed") }
    }

    suspend fun launchableApps() = installedApps.launchable()

    /** À l'ouverture des Réglages : un ancien échec ne s'affiche plus. */
    fun onShown() {
        work.clearFailure()
    }

    fun onAdd(packageName: String) = write { profileId -> repository.addApp(profileId, AppLink(packageName, DEFAULT_APP_MINUTES)) }

    /** Rechoisir le temps enregistré ne fait rien : pas de « non sauvegardé » pour rien. */
    fun onMinutesChosen(app: AppLink, minutes: Int) {
        if (app.minutes == minutes) return
        write { profileId -> repository.setAppMinutes(profileId, app.copy(minutes = minutes)) }
    }

    fun onRemove(packageName: String) = write { profileId -> repository.removeApp(profileId, packageName) }

    /** Chez l'utilisateur ouvert au moment de l'appui ; aucun encore lu : un échec affiché. */
    private fun write(action: suspend (profileId: Long) -> Unit) {
        val profileId = repository.openProfileId.value
        work.run(AppsFailure.NotSaved, profileId) { action(checkNotNull(profileId) { "No open profile" }) }
    }
}
