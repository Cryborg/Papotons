package com.wobblebot.papotons.domain

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList

/**
 * Un dossier existant que l'adulte peut poser sur un emplacement libre : la nouvelle case ouvrira la
 * même grille. [screenNames] : les écrans d'où on l'atteint, dans l'ordre des onglets. [pictogramId]
 * et [category] : ceux d'une case qui l'ouvre déjà, de préférence une qui a un picto, repris par
 * défaut. [isOtherSize] : aucun des écrans d'où on l'atteint n'a la taille de l'écran affiché.
 */
@Immutable
data class FolderChoice(
    val boardId: Long,
    val name: String,
    val screenNames: ImmutableList<String>,
    val pictogramId: Long?,
    val category: WordCategory?,
    val rowCount: Int,
    val columnCount: Int,
    val isOtherSize: Boolean,
)
