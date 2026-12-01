package com.wobblebot.papotons.apps

import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The running app's time, shared by the grid (which starts and stops it) and the service (which
 * counts it down), and what it costs the day's time: reserved at launch, partly given back at stop.
 */
@Singleton
class AppSession @Inject constructor(private val usage: AppUsageStore) {
    // Its own scope: the writes outlive the screen that launched the app.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableTimer = MutableStateFlow<AppTimer?>(null)
    val timer: StateFlow<AppTimer?> = mutableTimer.asStateFlow()

    private var launch: AppLaunch? = null

    /** A refund only gives back what was counted: a lost reservation must not eat earlier launches. */
    private var reservation: Deferred<Boolean>? = null

    val isRunning: Boolean get() = mutableTimer.value != null

    /** False if a session already runs: a double tap in the same frame does not open two apps. */
    fun start(launch: AppLaunch, durationMs: Long, nowMs: Long): Boolean {
        if (!mutableTimer.compareAndSet(null, appTimer(nowMs, durationMs))) return false
        this.launch = launch
        reservation = scope.async { usage.reserve(launch, durationMs) }
        return true
    }

    fun stop(nowMs: Long = SystemClock.elapsedRealtime()) {
        val timer = mutableTimer.getAndUpdate { null } ?: return
        val stopped = launch ?: return
        val reserved = reservation ?: return
        launch = null
        reservation = null
        val unusedMs = timer.leftMs(nowMs)
        // Awaited even with nothing to give back: a reservation that crashed must crash here, not vanish.
        scope.launch { if (reserved.await() && unusedMs > 0) usage.refund(stopped, unusedMs) }
    }
}
