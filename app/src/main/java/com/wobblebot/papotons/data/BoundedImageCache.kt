package com.wobblebot.papotons.data

import com.wobblebot.papotons.domain.BoardSize
import java.io.File

/** La phrase et la barre du bas, en plus des cases de l'écran. */
private const val IMAGES_BEYOND_SCREEN = 40

/**
 * Plus que le plus grand écran et la phrase : les images d'un même écran ne se chassent pas entre
 * elles, sinon chaque case chassée se redécode et chasse la suivante, sans fin. Vaut pour les photos
 * des cases, les pictos téléchargés et les icônes des applis.
 */
internal val MAX_DECODED_IMAGES = BoardSize.entries.maxOf { it.homeRowCount * it.homeColumnCount } + IMAGES_BEYOND_SCREEN

/**
 * Ajoute [key] en ordre d'arrivée ; au-delà de [maxSize], les plus anciennement ajoutées sortent
 * (une case qui les affiche encore les redécode).
 */
internal fun <K, V> Map<K, V>.plusEvictingOldest(key: K, value: V, maxSize: Int = MAX_DECODED_IMAGES): Map<K, V> {
    val updated = LinkedHashMap(this)
    updated[key] = value
    while (updated.size > maxSize) updated.remove(updated.keys.first())
    return updated
}

/**
 * Marks [key] as an image that failed to decode, unless [file] was replaced since [modifiedAt]: a write
 * renames the good image over it, then clears the mark. Checked again once marked, so a write landing
 * between the check and the mark still wins. True if this call set the mark and it stays; false if
 * the key was already marked.
 */
internal fun <K> MutableSet<K>.markUnreadableUnlessReplaced(key: K, file: File, modifiedAt: Long): Boolean {
    val isSameFile = { file.isFile && file.lastModified() == modifiedAt }
    if (!isSameFile() || !add(key)) return false
    if (isSameFile()) return true
    remove(key)
    return false
}
