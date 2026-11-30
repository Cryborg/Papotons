package com.wobblebot.papotons.ui.board

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wobblebot.papotons.apps.AppAvailability
import com.wobblebot.papotons.apps.AppSession
import com.wobblebot.papotons.apps.InstalledApps
import com.wobblebot.papotons.domain.AppLink
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Ce que la grille demande aux cases Appli : disponibilité, session en cours, lancement. */
@HiltViewModel
class AppsViewModel @Inject constructor(private val installedApps: InstalledApps, val session: AppSession) : ViewModel() {
    fun availability(app: AppLink): AppAvailability = installedApps.availability(app)

    fun launchIntent(app: AppLink): Intent? = installedApps.launchIntent(app.packageName)

    val canDrawOverlays: Boolean get() = installedApps.canDrawOverlays()

    /** Papotons a repris : le temps est fini, quel que soit le chemin du retour ; ce qu'Android permet se relit. */
    fun onResume() {
        session.stop()
        viewModelScope.launch { installedApps.refresh() }
    }

    suspend fun launchableApps() = installedApps.launchable()
}
