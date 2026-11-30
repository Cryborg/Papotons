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

fun appTimer(nowMs: Long, minutes: Int): AppTimer = AppTimer(startMs = nowMs, deadlineMs = nowMs + minutes * MILLIS_PER_MINUTE)

/**
 * Un mode kiosque d'un gestionnaire d'appareil empêche toute sortie ; sans l'autorisation de
 * s'afficher par-dessus, Papotons ne pourrait pas revenir seule à la fin du temps.
 */
fun appAvailability(isInstalled: Boolean, canDrawOverlays: Boolean, isKioskLocked: Boolean): AppAvailability = when {
    isKioskLocked -> AppAvailability.KioskLocked
    !isInstalled -> AppAvailability.NotInstalled
    !canDrawOverlays -> AppAvailability.ReturnNotAllowed
    else -> AppAvailability.Available
}

/** Une seule appli à la fois. */
fun canLaunchApp(availability: AppAvailability, isSessionRunning: Boolean): Boolean =
    !isSessionRunning && availability == AppAvailability.Available

/**
 * Le bouton Applis de la barre du bas : jamais en édition (la liste se règle dans les Réglages), ni
 * avant la première grille, ni sans appli, sauf page ouverte (il la ferme).
 */
fun isAppsButtonShown(isEditing: Boolean, isBoardLoaded: Boolean, hasApps: Boolean, isPageOpen: Boolean): Boolean =
    !isEditing && isBoardLoaded && (hasApps || isPageOpen)

fun AppTimer.isOver(nowMs: Long): Boolean = nowMs >= deadlineMs

/** Arrondi au-dessus : « il reste 1 minute » jusqu'à la dernière seconde. */
fun AppTimer.minutesLeft(nowMs: Long): Int = ((deadlineMs - nowMs).coerceAtLeast(0) + MILLIS_PER_MINUTE - 1).div(MILLIS_PER_MINUTE).toInt()

/** La part de l'anneau de la bulle encore pleine, de 1 au lancement à 0 à l'échéance. */
fun AppTimer.remainingFraction(nowMs: Long): Float {
    val durationMs = deadlineMs - startMs
    if (durationMs <= 0) return 0f
    return ((deadlineMs - nowMs).toFloat() / durationMs).coerceIn(0f, 1f)
}
