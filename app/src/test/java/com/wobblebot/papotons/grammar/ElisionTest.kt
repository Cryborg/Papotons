package com.wobblebot.papotons.grammar

import com.wobblebot.papotons.data.board.CoreVocabulary
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.resourceStrings
import com.wobblebot.papotons.stringNamesById
import org.junit.Assert.assertEquals
import org.junit.Test

class ElisionTest {
    private fun verb(label: String) = SentenceWord(label, WordCategory.VERB, picture = null)
    private fun word(label: String, category: WordCategory? = null) = SentenceWord(label, category, picture = null)
    private val subject = word("je", WordCategory.PEOPLE)

    private fun texts(words: List<SentenceWord>) = sentenceTokens(words).map { it.text }

    private fun afterSubject(verbLabel: String) = texts(listOf(subject, verb(verbLabel)))

    @Test
    fun `the sentence text joins the shown words with a space, elision included`() {
        assertEquals("j'ai faim", sentenceText(sentenceTokens(listOf(subject, verb("ai"), word("faim", WordCategory.NOUN)))))
        assertEquals("", sentenceText(emptyList()))
    }

    @Test
    fun `je before a conjugated verb starting with a vowel is elided`() {
        assertEquals(listOf("j'ai", "faim"), texts(listOf(subject, verb("ai"), word("faim", WordCategory.NOUN))))
        assertEquals(listOf("j'aime"), afterSubject("aime"))
        assertEquals(listOf("j'écoute"), afterSubject("écoute"))
        assertEquals(listOf("j'imagine"), afterSubject("imagine"))
        assertEquals(listOf("j'utilise"), afterSubject("utilise"))
        assertEquals(listOf("j'Écoute"), afterSubject("Écoute"))
    }

    @Test
    fun `je before an infinitive stays as touched`() {
        // « j'aller » n'existe pas : un infinitif garde « je » tel qu'il a été touché.
        for (infinitive in listOf("aller", "écouter", "aider", "arrêter", "ouvrir", "attendre", "aller vite", "aller !")) {
            assertEquals(infinitive, listOf("je", infinitive), afterSubject(infinitive))
        }
    }

    @Test
    fun `je before a consonant stays`() {
        assertEquals(listOf("je", "veux"), afterSubject("veux"))
    }

    @Test
    fun `je before a word that is not a verb stays as touched`() {
        // La voix doit dire ce qui a été touché : « j'eau » ferait disparaître le « je ».
        assertEquals(listOf("je", "eau"), texts(listOf(subject, word("eau", WordCategory.NOUN))))
        assertEquals(listOf("je", "elle"), texts(listOf(subject, word("elle", WordCategory.PEOPLE))))
    }

    @Test
    fun `je before a word starting with h stays`() {
        assertEquals(listOf("je", "habite"), afterSubject("habite"))
    }

    @Test
    fun `je before a form taken from the forms page is elided, even with h or -re`() {
        fun conjugated(label: String) = SentenceWord(label, WordCategory.VERB, picture = null, isConjugated = true)

        assertEquals(listOf("j'habite"), texts(listOf(subject, conjugated("habite"))))
        assertEquals(listOf("j'ouvre"), texts(listOf(subject, conjugated("ouvre"))))
        assertEquals(listOf("je", "vais ouvrir"), texts(listOf(subject, conjugated("vais ouvrir"))))
    }

    @Test
    fun `je at the end of the sentence stays`() {
        assertEquals(listOf("veux", "je"), texts(listOf(verb("veux"), subject)))
    }

    @Test
    fun `each word keeps the pictogram of its cell and an elision keeps both`() {
        val tokens = sentenceTokens(
            listOf(
                SentenceWord("je", WordCategory.PEOPLE, picture = Picture.Pictogram(10)),
                SentenceWord("ai", WordCategory.VERB, picture = Picture.Pictogram(20)),
                SentenceWord("faim", WordCategory.NOUN, picture = Picture.Pictogram(30)),
                SentenceWord("vite", null, picture = null),
                SentenceWord("je", WordCategory.PEOPLE, picture = null),
                SentenceWord("aime", WordCategory.VERB, picture = Picture.Pictogram(40)),
            ),
        )

        assertEquals(listOf(listOf(10L, 20L), listOf(30L), emptyList(), listOf(40L)), tokens.map { token -> token.pictures.map { (it as Picture.Pictogram).id } })
    }

    @Test
    fun `a typed je without a category is elided as before`() {
        assertEquals(listOf("j'ai"), texts(listOf(word("je"), verb("ai"))))
    }

    @Test
    fun `a capital Je keeps its capital`() {
        assertEquals(listOf("J'ai"), texts(listOf(word("Je", WordCategory.PEOPLE), verb("ai"))))
    }

    @Test
    fun `two subjects are each handled`() {
        assertEquals(
            listOf("j'ai", "je", "veux", "j'aime"),
            texts(listOf(subject, verb("ai"), subject, verb("veux"), subject, verb("aime"))),
        )
    }

    @Test
    fun `every French verb of the core vocabulary that starts with a vowel is said right after je`() {
        // Le vrai texte français : une forme ajoutée au vocabulaire oblige à décider de son élision ici.
        val french = resourceStrings("values", "strings_vocabulary.xml")
        val vocabulary = CoreVocabulary.build { id -> checkNotNull(french[stringNamesById[id]]) { "no French text for $id" } }
        val expected = mapOf(
            "aime" to listOf("j'aime"),
            "ai" to listOf("j'ai"),
            "aller" to listOf("je", "aller"),
            "écouter" to listOf("je", "écouter"),
            "aider" to listOf("je", "aider"),
            "arrêter" to listOf("je", "arrêter"),
        )
        val vowelVerbs = vocabulary.cells
            .filter { WordCategory.fromStoredName(it.category) == WordCategory.VERB }
            .map { it.label }
            .filter { it.first().lowercaseChar() in VOWELS }
        assertEquals(expected.keys, vowelVerbs.toSet())
        for (label in vowelVerbs) {
            assertEquals(label, expected.getValue(label), afterSubject(label))
        }
    }

    private fun little(label: String) = word(label, WordCategory.LITTLE_WORD)
    private fun noun(label: String) = word(label, WordCategory.NOUN)

    @Test
    fun `an article or a little word is elided before a vowel sound`() {
        assertEquals(listOf("l'eau"), texts(listOf(little("la"), noun("eau"))))
        assertEquals(listOf("l'hôpital"), texts(listOf(little("le"), noun("hôpital"))))
        assertEquals(listOf("d'eau"), texts(listOf(little("de"), noun("eau"))))
        assertEquals(listOf("n'y"), texts(listOf(word("ne", WordCategory.NEGATION), word("y", WordCategory.PEOPLE))))
        assertEquals(listOf("je", "l'aime"), texts(listOf(subject, word("le", WordCategory.PEOPLE), verb("aime"))))
        assertEquals(listOf("m'aide"), texts(listOf(word("me", WordCategory.PEOPLE), verb("aide"))))
        assertEquals(listOf("t'aime"), texts(listOf(word("te", WordCategory.PEOPLE), verb("aime"))))
        assertEquals(listOf("s'habille"), texts(listOf(word("se", WordCategory.PEOPLE), verb("habille"))))
        assertEquals(listOf("parce qu'il"), texts(listOf(little("parce que"), word("il", WordCategory.PEOPLE))))
    }

    @Test
    fun `le or la after its verb stays whole before a preposition or an adverb`() {
        assertEquals(listOf("donner", "la", "à", "maman"), texts(listOf(verb("donner"), little("la"), little("à"), word("maman", WordCategory.PEOPLE))))
        assertEquals(listOf("mets", "le", "ici"), texts(listOf(verb("mets"), word("le", WordCategory.PEOPLE), little("ici"))))
        assertEquals(listOf("mets", "la", "en haut"), texts(listOf(verb("mets"), little("la"), little("en haut"))))
        assertEquals(listOf("mets", "la", "à côté"), texts(listOf(verb("mets"), little("la"), little("à côté"))))
        assertEquals(listOf("mets", "le", "où ?"), texts(listOf(verb("mets"), little("le"), word("où ?", WordCategory.QUESTION))))
        assertEquals(listOf("l'autre"), texts(listOf(little("le"), little("autre"))))
        assertEquals(listOf("l'avant"), texts(listOf(little("le"), noun("avant"))))
    }

    @Test
    fun `an aspirated h, a y before a vowel, onze and oui keep the word whole`() {
        assertEquals(listOf("le", "hibou"), texts(listOf(little("le"), noun("hibou"))))
        assertEquals(listOf("le", "hiboux"), texts(listOf(little("le"), noun("hiboux"))))
        assertEquals(listOf("le", "yaourt"), texts(listOf(little("le"), noun("yaourt"))))
        assertEquals(listOf("le", "onze"), texts(listOf(little("le"), noun("onze"))))
        assertEquals(listOf("le", "oui"), texts(listOf(little("le"), noun("oui"))))
        assertEquals(listOf("l'héroïne"), texts(listOf(little("la"), noun("héroïne"))))
    }

    @Test
    fun `each aspirated h start keeps its words whole, and no mute h word is taken`() {
        // One real word per start of the list, then mute h words close to a start (« honneur », « huile », « horloge »).
        val aspirated = listOf(
            "hache", "haine", "haïr", "hamac", "hamburger", "hamster", "hanche", "handicap", "hangar", "hanter", "harceler", "harcèle", "hareng", "haricot", "harnais", "harpe",
            "hasard", "hâte", "haut", "halte", "hérisson", "héron", "héros", "hêtre", "heurter", "hibou", "hip-hop", "hisser", "hochet", "hockey", "homard",
            "honte", "hoquet", "hors", "hot dog", "hot-dog", "hotte", "housse", "houx", "hublot", "huit", "hurler", "hutte",
        )
        for (word in aspirated) {
            assertEquals(word, listOf("le", word), texts(listOf(little("le"), noun(word))))
        }
        val mute = listOf("habit", "haltère", "hélicoptère", "herbe", "heure", "histoire", "hiver", "homme", "honneur", "horloge", "hôtel", "huile", "humain")
        for (word in mute) {
            assertEquals(word, listOf("l'$word"), texts(listOf(little("le"), noun(word))))
        }
    }

    @Test
    fun `a question word elides like a little word`() {
        val pronoun = word("il", WordCategory.PEOPLE)

        assertEquals(listOf("est-ce qu'il", "veut"), texts(listOf(word("est-ce que", WordCategory.QUESTION), pronoun, verb("veut"))))
        assertEquals(listOf("où ?", "il"), texts(listOf(word("où ?", WordCategory.QUESTION), pronoun)))
    }

    @Test
    fun `si is elided before il and ils only`() {
        assertEquals(listOf("s'il"), texts(listOf(little("si"), word("il", WordCategory.PEOPLE))))
        assertEquals(listOf("s'ils"), texts(listOf(little("si"), word("ils", WordCategory.PEOPLE))))
        assertEquals(listOf("si", "elle"), texts(listOf(little("si"), word("elle", WordCategory.PEOPLE))))
    }

    @Test
    fun `je is elided before en and y, not before a word that starts with en`() {
        assertEquals(listOf("j'en", "veux"), texts(listOf(subject, word("en", WordCategory.PEOPLE), verb("veux"))))
        assertEquals(listOf("j'y", "vais"), texts(listOf(subject, word("y", WordCategory.PEOPLE), verb("vais"))))
        assertEquals(listOf("je", "en colère"), texts(listOf(subject, word("en colère", WordCategory.DESCRIPTOR))))
    }

    @Test
    fun `je before a form with an aspirated h taken from the forms page stays`() {
        assertEquals(listOf("je", "hurle"), texts(listOf(subject, SentenceWord("hurle", WordCategory.VERB, picture = null, isConjugated = true))))
    }

    @Test
    fun `a with le or les and de with le or les are contracted, unless a verb follows`() {
        assertEquals(listOf("au", "parc"), texts(listOf(little("à"), little("le"), noun("parc"))))
        assertEquals(listOf("aux", "amis"), texts(listOf(little("à"), little("les"), noun("amis"))))
        assertEquals(listOf("du", "yaourt"), texts(listOf(little("de"), little("le"), noun("yaourt"))))
        assertEquals(listOf("des", "chats"), texts(listOf(little("de"), little("les"), noun("chats"))))
        assertEquals(listOf("du"), texts(listOf(little("de"), little("le"))))
        assertEquals(listOf("à", "le", "faire"), texts(listOf(little("à"), word("le", WordCategory.PEOPLE), verb("faire"))))
        assertEquals(listOf("de", "les", "voir"), texts(listOf(little("de"), word("les", WordCategory.PEOPLE), verb("voir"))))
        assertEquals(listOf("à", "la", "maison"), texts(listOf(little("à"), little("la"), noun("maison"))))
    }

    @Test
    fun `the elision comes before the contraction`() {
        assertEquals(listOf("à", "l'arbre"), texts(listOf(little("à"), little("le"), noun("arbre"))))
        assertEquals(listOf("de", "l'eau"), texts(listOf(little("de"), little("le"), noun("eau"))))
    }

    @Test
    fun `the last word of a cell is contracted, after an apostrophe too`() {
        assertEquals(listOf("à côté du", "lit"), texts(listOf(little("à côté de"), little("le"), noun("lit"))))
        assertEquals(listOf("jusqu’au", "parc"), texts(listOf(little("jusqu’à"), little("le"), noun("parc"))))
        assertEquals(listOf("jusqu'aux", "vacances"), texts(listOf(little("jusqu'à"), little("les"), noun("vacances"))))
    }

    @Test
    fun `an elided word joins the word after it once that one is merged`() {
        val tokens = sentenceTokens(
            listOf(
                SentenceWord("parce que", WordCategory.LITTLE_WORD, Picture.Pictogram(1)),
                SentenceWord("à", WordCategory.LITTLE_WORD, Picture.Pictogram(2)),
                SentenceWord("le", WordCategory.LITTLE_WORD, Picture.Pictogram(3)),
                SentenceWord("parc", WordCategory.NOUN, Picture.Pictogram(4)),
            ),
        )

        assertEquals(listOf("parce qu'au", "parc"), tokens.map { it.text })
        assertEquals(listOf(listOf(1L, 2L, 3L), listOf(4L)), tokens.map { token -> token.pictures.map { (it as Picture.Pictogram).id } })
        assertEquals(listOf("qu'aux", "enfants"), texts(listOf(little("que"), little("à"), little("les"), noun("enfants"))))
    }

    @Test
    fun `two elisions in a row join the same word with all their pictures`() {
        val tokens = sentenceTokens(
            listOf(
                SentenceWord("parce que", WordCategory.LITTLE_WORD, Picture.Pictogram(1)),
                SentenceWord("à la", WordCategory.LITTLE_WORD, Picture.Pictogram(2)),
                SentenceWord("école", WordCategory.NOUN, Picture.Pictogram(3)),
            ),
        )

        assertEquals(listOf("parce qu'à l'école"), tokens.map { it.text })
        assertEquals(listOf(listOf(1L, 2L, 3L)), tokens.map { token -> token.pictures.map { (it as Picture.Pictogram).id } })
    }

    @Test
    fun `ma, ta, sa and ce take their form before a vowel sound`() {
        assertEquals(listOf("mon", "école"), texts(listOf(word("ma", WordCategory.PEOPLE), noun("école"))))
        assertEquals(listOf("ton", "amie"), texts(listOf(word("ta", WordCategory.PEOPLE), noun("amie"))))
        assertEquals(listOf("son", "histoire"), texts(listOf(word("sa", WordCategory.PEOPLE), noun("histoire"))))
        assertEquals(listOf("ma", "maison"), texts(listOf(word("ma", WordCategory.PEOPLE), noun("maison"))))
        assertEquals(listOf("ma", "hache"), texts(listOf(word("ma", WordCategory.PEOPLE), noun("hache"))))
        assertEquals(listOf("cet", "avion"), texts(listOf(little("ce"), noun("avion"))))
        assertEquals(listOf("c'est"), texts(listOf(little("ce"), verb("est"))))
        assertEquals(listOf("ce", "bateau"), texts(listOf(little("ce"), noun("bateau"))))
        assertEquals(listOf("ce", "sera"), texts(listOf(little("ce"), verb("sera"))))
        assertEquals(listOf("ce", "aller"), texts(listOf(little("ce"), verb("aller"))))
        assertEquals(listOf("ce", "est"), texts(listOf(little("ce"), word("est"))))
        assertEquals(listOf("ce", "à"), texts(listOf(little("ce"), little("à"))))
    }

    @Test
    fun `only a pronoun, a little word or a negation changes`() {
        assertEquals(listOf("la", "eau"), texts(listOf(noun("la"), noun("eau"))))
        assertEquals(listOf("le", "eau"), texts(listOf(word("le"), noun("eau"))))
        assertEquals(listOf("à", "le", "parc"), texts(listOf(little("à"), noun("le"), noun("parc"))))
        assertEquals(listOf("à", "le", "parc"), texts(listOf(noun("à"), little("le"), noun("parc"))))
        assertEquals(listOf("ma", "école"), texts(listOf(noun("ma"), noun("école"))))
    }

    @Test
    fun `the capital of a changed word stays`() {
        assertEquals(listOf("L'eau"), texts(listOf(little("La"), noun("eau"))))
        assertEquals(listOf("Au", "parc"), texts(listOf(little("À"), little("le"), noun("parc"))))
        assertEquals(listOf("Mon", "école"), texts(listOf(word("Ma", WordCategory.PEOPLE), noun("école"))))
        assertEquals(listOf("Qu'il"), texts(listOf(little("Que"), word("il", WordCategory.PEOPLE))))
    }

    @Test
    fun `a contraction keeps the pictures of both cells`() {
        val tokens = sentenceTokens(
            listOf(
                SentenceWord("à", WordCategory.LITTLE_WORD, Picture.Pictogram(1)),
                SentenceWord("le", WordCategory.LITTLE_WORD, Picture.Pictogram(2)),
                SentenceWord("parc", WordCategory.NOUN, Picture.Pictogram(3)),
            ),
        )

        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), tokens.map { token -> token.pictures.map { (it as Picture.Pictogram).id } })
    }

    @Test
    fun `every word of the core vocabulary starting with h or y, or caught by the consonant starts, is classified`() {
        // Such a word added to the vocabulary forces a decision here on its elision (« l'hôpital », « le yaourt », « le oui »).
        val french = resourceStrings("values", "strings_vocabulary.xml")
        val vocabulary = CoreVocabulary.build { id -> checkNotNull(french[stringNamesById[id]]) { "no French text for $id" } }
        val classified = vocabulary.cells.map { it.label }
            .filter { it.first().lowercaseChar() in "hy" || startsWithVowelSound(it) != (it.first().lowercaseChar() in VOWELS) }
            .associateWith(::startsWithVowelSound)

        assertEquals(mapOf("hôpital" to true, "yaourt" to false, "oui" to false), classified)
    }

    @Test
    fun `an elision keeps a photo and a pictogram in order`() {
        val tokens = sentenceTokens(
            listOf(
                SentenceWord("je", WordCategory.PEOPLE, Picture.Photo("moi.jpg")),
                SentenceWord("ai", WordCategory.VERB, Picture.Pictogram(20)),
            ),
        )

        assertEquals(listOf(listOf(Picture.Photo("moi.jpg"), Picture.Pictogram(20))), tokens.map { it.pictures })
    }

    @Test
    fun `a question mark is joined to the word before it by a no-break space, other words by a space`() {
        val question = listOf(word("tu"), verb("veux"), word(QUESTION_MARK))

        assertEquals("tu veux\u00a0?", sentenceText(sentenceTokens(question)))
        assertEquals("tu veux", sentenceText(sentenceTokens(question.dropLast(1))))
        assertEquals(QUESTION_MARK, sentenceText(sentenceTokens(listOf(word(QUESTION_MARK)))))
    }

    @Test
    fun `a sentence ends with a question when its last word ends with a question mark`() {
        assertEquals(false, endsWithQuestion(emptyList()))
        assertEquals(false, endsWithQuestion(listOf(verb("manger"))))
        assertEquals(true, endsWithQuestion(listOf(verb("manger"), word(QUESTION_MARK))))
        assertEquals(true, endsWithQuestion(listOf(word("quoi\u00a0?"))))
        assertEquals(true, endsWithQuestion(listOf(word("là ?\u00a0 "))))
        // Only the end counts: a « ? » inside the last word, or in an earlier word, is not a question.
        assertEquals(false, endsWithQuestion(listOf(word("quoi\u00a0? oui"))))
        assertEquals(false, endsWithQuestion(listOf(word("quoi\u00a0?"), verb("manger"))))
    }

    @Test
    fun `the spoken sentence of a question is a question`() {
        val question = listOf(word("tu"), verb("veux"), word(QUESTION_MARK))

        assertEquals(true, isQuestion(sentenceText(sentenceTokens(question))))
        assertEquals(false, isQuestion(sentenceText(sentenceTokens(question.dropLast(1)))))
        assertEquals(false, isQuestion("? oui"))
    }
}
