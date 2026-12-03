package com.wobblebot.papotons.data.history

import androidx.room.Embedded
import androidx.room.Relation
import com.wobblebot.papotons.grammar.SentenceWord

/** At most this many sentences per user: one more said drops the oldest. */
const val MAX_HISTORY_SENTENCES = 10

data class SentenceWithWords(
    @Embedded val sentence: SentenceHistoryEntity,
    @Relation(parentColumn = "id", entityColumn = "sentence_id")
    val words: List<SentenceHistoryWordEntity>,
) {
    /** A relation comes back in no particular order. */
    fun toWords(): List<SentenceWord> = words.sortedBy { it.position }.map { it.toSentenceWord() }
}

/** A sentence of the history, as the board reads it. */
data class HistorySentence(val id: Long, val words: List<SentenceWord>)
