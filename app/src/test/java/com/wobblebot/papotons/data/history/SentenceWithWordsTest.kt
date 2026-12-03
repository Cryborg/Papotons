package com.wobblebot.papotons.data.history

import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.grammar.SentenceWord
import org.junit.Assert.assertEquals
import org.junit.Test

class SentenceWithWordsTest {
    @Test
    fun `the words of a sentence come back in their place, whatever order the database gives`() {
        val words = listOf(
            SentenceWord("je", WordCategory.PEOPLE, Picture.Pictogram(6632)),
            SentenceWord("ai", WordCategory.VERB, Picture.Photo("cell-9.jpg"), isConjugated = true, isFromFormsPage = true),
            // The infinitive of the forms page: taken there, not conjugated.
            SentenceWord("manger", WordCategory.VERB, picture = null, isFromFormsPage = true),
            SentenceWord("faim", category = null, picture = null),
        )
        val rows = words.mapIndexed { position, word -> SentenceHistoryWordEntity.of(sentenceId = 1, position, word) }

        val read = SentenceWithWords(SentenceHistoryEntity(id = 1, profileId = 1), rows.reversed()).toWords()

        assertEquals(words, read)
    }
}
