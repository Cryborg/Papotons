package com.wobblebot.papotons.domain

import androidx.compose.runtime.Immutable

/** Les temps d'utilisation qu'une case Appli peut porter, en minutes. */
val APP_MINUTES_RANGE = 1..60

/** Au-delà, Android ne nomme aucun paquet. */
private const val MAX_APP_PACKAGE_LENGTH = 255

private val APP_PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

/** L'appli qu'une case lance (son paquet), pour [minutes]. */
@Immutable
data class AppLink(val packageName: String, val minutes: Int)

/**
 * Ce que la base et la sauvegarde acceptent : une case sans appli, ou une appli entière (paquet de forme
 * valide et temps dans [APP_MINUTES_RANGE]) qui n'est pas un dossier. Une seule règle pour l'écriture,
 * l'export, la restauration et la récupération d'une copie abîmée.
 */
fun isValidApp(packageName: String?, minutes: Int?, linkedBoardId: Long?): Boolean = when {
    packageName == null && minutes == null -> true
    packageName == null || minutes == null || linkedBoardId != null -> false
    else -> packageName.length <= MAX_APP_PACKAGE_LENGTH && APP_PACKAGE_NAME.matches(packageName) && minutes in APP_MINUTES_RANGE
}
