package com.wobblebot.papotons.apps

import androidx.compose.runtime.Immutable

const val MILLIS_PER_MINUTE = 60_000L

/** Après l'échéance, le service redemande le retour à Papotons à cet intervalle, si rien ne l'a ramenée. */
const val RETURN_RETRY_INTERVAL_MS = 30_000L

/** Dix essais espacés de 30 s : au bout de 5 min sans reprise de Papotons, le service abandonne. */
const val MAX_RETURN_ATTEMPTS = 10

/** Pourquoi une appli peut ou non se lancer ; la raison s'écrit dans les Réglages. */
enum class AppAvailability { Available, NotInstalled, ReturnNotAllowed, KioskLocked }

/** Le temps d'une appli lancée, en `elapsedRealtime` : il court aussi écran éteint. */
@Immutable
data class AppTimer(val startMs: Long, val deadlineMs: Long)

fun appTimer(nowMs: Long, durationMs: Long): AppTimer = AppTimer(startMs = nowMs, deadlineMs = nowMs + durationMs)

/** Below, an app no longer opens today: a launch of a few seconds would only take the child out and back. */
const val MIN_LAUNCH_MS = MILLIS_PER_MINUTE

/** What is left today of a time of [minutes] a day, once [usedMs] are spent. */
fun remainingMs(minutes: Int, usedMs: Long): Long = (minutes * MILLIS_PER_MINUTE - usedMs).coerceAtLeast(0)

fun canLaunchFor(remainingMs: Long): Boolean = remainingMs >= MIN_LAUNCH_MS

/** Rounded up: « il reste 1 minute » until the last second. */
fun roundedUpMinutes(durationMs: Long): Int = (durationMs.coerceAtLeast(0) + MILLIS_PER_MINUTE - 1).div(MILLIS_PER_MINUTE).toInt()

/**
 * A device manager's kiosk mode blocks any exit; without the permission to draw over other apps,
 * Papotons could not come back on its own when the time ends.
 */
fun appAvailability(isInstalled: Boolean, canDrawOverlays: Boolean, isKioskLocked: Boolean): AppAvailability = when {
    isKioskLocked -> AppAvailability.KioskLocked
    !isInstalled -> AppAvailability.NotInstalled
    !canDrawOverlays -> AppAvailability.ReturnNotAllowed
    else -> AppAvailability.Available
}

/** One app at a time, and enough time left today. */
fun canLaunchApp(availability: AppAvailability, isSessionRunning: Boolean, remainingMs: Long): Boolean =
    !isSessionRunning && availability == AppAvailability.Available && canLaunchFor(remainingMs)

/**
 * The bottom bar's Apps button: never while editing (the list is set in the Settings), nor before
 * the first board, nor without apps.
 */
fun isAppsButtonShown(isEditing: Boolean, isBoardLoaded: Boolean, hasApps: Boolean): Boolean = !isEditing && isBoardLoaded && hasApps

fun AppTimer.isOver(nowMs: Long): Boolean = nowMs >= deadlineMs

fun AppTimer.minutesLeft(nowMs: Long): Int = roundedUpMinutes(deadlineMs - nowMs)

fun AppTimer.leftMs(nowMs: Long): Long = (deadlineMs - nowMs).coerceAtLeast(0)

/** La part de l'anneau de la bulle encore pleine, de 1 au lancement à 0 à l'échéance. */
fun AppTimer.remainingFraction(nowMs: Long): Float {
    val durationMs = deadlineMs - startMs
    if (durationMs <= 0) return 0f
    return ((deadlineMs - nowMs).toFloat() / durationMs).coerceIn(0f, 1f)
}
