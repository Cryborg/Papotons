package com.wobblebot.papotons.domain

import androidx.compose.runtime.Immutable

/**
 * Un écran d'un utilisateur : un onglet de l'enfant. [size] `null` : écran dont la racine n'est l'accueil
 * d'aucune taille (grille d'avant les tailles, venue d'une sauvegarde ou de la migration 4 vers 5).
 */
@Immutable
data class Screen(val id: Long, val name: String, val size: BoardSize?)
