package com.wobblebot.papotons.domain

import androidx.compose.runtime.Immutable

/** Les temps d'utilisation qu'une appli peut porter, en minutes. */
val APP_MINUTES_RANGE = 1..60

/** Le temps d'une appli ajoutée, à changer ensuite. */
const val DEFAULT_APP_MINUTES = 15

/** Au-delà, Android ne nomme aucun paquet. */
private const val MAX_APP_PACKAGE_LENGTH = 255

private val APP_PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

/**
 * La page des applis, une grille fixe quel que soit l'écran ouvert : une appli garde sa place d'un
 * écran à l'autre. Elle tient toute la liste d'un utilisateur.
 */
const val APPS_PAGE_ROWS = 3
const val APPS_PAGE_COLUMNS = 4
const val MAX_APPS_PER_PROFILE = APPS_PAGE_ROWS * APPS_PAGE_COLUMNS

/** Une appli que l'enfant peut ouvrir depuis la barre du bas (son paquet), pour [minutes]. */
@Immutable
data class AppLink(val packageName: String, val minutes: Int)

/**
 * Ce que la base et la sauvegarde acceptent : un paquet de forme valide et un temps dans
 * [APP_MINUTES_RANGE]. Une seule règle pour l'écriture, l'export, la restauration et la récupération
 * d'une copie abîmée.
 */
fun isValidApp(packageName: String, minutes: Int): Boolean =
    packageName.length <= MAX_APP_PACKAGE_LENGTH && APP_PACKAGE_NAME.matches(packageName) && minutes in APP_MINUTES_RANGE
