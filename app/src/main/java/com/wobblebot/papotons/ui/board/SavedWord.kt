package com.wobblebot.papotons.ui.board

import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.domain.storedPhotoFile
import com.wobblebot.papotons.domain.storedPictogramId
import com.wobblebot.papotons.domain.storedPicture
import com.wobblebot.papotons.grammar.SentenceWord
import java.io.Serializable

/**
 * Un mot de la phrase en cours, tel qu'il passe la mort du processus (`SavedStateHandle`). La
 * catégorie voyage par son nom, comme en base : un nom inconnu se relit sans couleur. Nom et
 * champs gardés tels quels par R8 (`proguard-rules.pro`) : sérialisés, ils doivent se relire.
 */
internal data class SavedWord(
    val label: String,
    val categoryName: String?,
    val pictogramId: Long?,
    // Ajouté après coup : un état sauvé sans ce champ se relit avec `null` (sérialisation Java).
    val photoFile: String? = null,
    // A state saved without these fields reads them back as `false` (Java serialization).
    val isConjugated: Boolean = false,
    val isFromFormsPage: Boolean = false,
) : Serializable {
    fun toSentenceWord() =
        SentenceWord(label, WordCategory.fromStoredName(categoryName), storedPicture(photoFile, pictogramId), isConjugated, isFromFormsPage)

    companion object {
        private const val serialVersionUID = 1L

        fun from(word: SentenceWord) =
            SavedWord(word.label, word.category?.name, word.picture.storedPictogramId, word.picture.storedPhotoFile, word.isConjugated, word.isFromFormsPage)
    }
}
