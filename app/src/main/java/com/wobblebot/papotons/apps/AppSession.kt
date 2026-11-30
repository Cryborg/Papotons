package com.wobblebot.papotons.apps

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Le temps de l'appli lancée, partagé par la grille (qui le pose et l'arrête) et le service (qui le décompte). */
@Singleton
class AppSession @Inject constructor() {
    private val mutableTimer = MutableStateFlow<AppTimer?>(null)
    val timer: StateFlow<AppTimer?> = mutableTimer.asStateFlow()

    val isRunning: Boolean get() = mutableTimer.value != null

    /** Faux si une session tourne déjà : un double appui dans la même image ne lance pas deux applis. */
    fun start(minutes: Int, nowMs: Long): Boolean = mutableTimer.compareAndSet(null, appTimer(nowMs, minutes))

    fun stop() {
        mutableTimer.value = null
    }
}
