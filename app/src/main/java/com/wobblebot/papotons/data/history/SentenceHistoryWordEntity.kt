package com.wobblebot.papotons.data.history

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.domain.storedPhotoFile
import com.wobblebot.papotons.domain.storedPictogramId
import com.wobblebot.papotons.domain.storedPicture
import com.wobblebot.papotons.grammar.SentenceWord

/**
 * A word of a sentence of the history, at [position]. Its picture is read by the images sweep: a photo
 * or a downloaded pictogram that only the history still shows survives its cell.
 */
@Entity(
    tableName = "sentence_history_words",
    primaryKeys = ["sentence_id", "position"],
    foreignKeys = [
        ForeignKey(
            entity = SentenceHistoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["sentence_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SentenceHistoryWordEntity(
    @ColumnInfo(name = "sentence_id") val sentenceId: Long,
    val position: Int,
    val label: String,
    /** The name of a [WordCategory], as in `cells`: an unknown name reads back without a colour. */
    @ColumnInfo(name = "word_category") val category: String?,
    @ColumnInfo(name = "pictogram_id") val pictogramId: Long?,
    @ColumnInfo(name = "photo_file") val photoFile: String?,
    @ColumnInfo(name = "is_conjugated") val isConjugated: Boolean,
    @ColumnInfo(name = "is_from_forms_page", defaultValue = "0") val isFromFormsPage: Boolean,
) {
    fun toSentenceWord() =
        SentenceWord(label, WordCategory.fromStoredName(category), storedPicture(photoFile, pictogramId), isConjugated, isFromFormsPage)

    companion object {
        fun of(sentenceId: Long, position: Int, word: SentenceWord) = SentenceHistoryWordEntity(
            sentenceId = sentenceId,
            position = position,
            label = word.label,
            category = word.category?.name,
            pictogramId = word.picture.storedPictogramId,
            photoFile = word.picture.storedPhotoFile,
            isConjugated = word.isConjugated,
            isFromFormsPage = word.isFromFormsPage,
        )
    }
}
