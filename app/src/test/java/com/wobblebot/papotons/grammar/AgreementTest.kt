package com.wobblebot.papotons.grammar

import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.domain.WordCategory
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class AgreementTest {
    private val table = ConjugationTable.parse(File("src/main/assets/conjugations.tsv").readText())

    private fun person(label: String) = SentenceWord(label, WordCategory.PEOPLE, picture = null)
    private fun verb(label: String) = SentenceWord(label, WordCategory.VERB, picture = null)
    private fun little(label: String) = SentenceWord(label, WordCategory.LITTLE_WORD, picture = null)

    /** Touched words → the sentence shown, agreed then elided. */
    private fun shown(vararg words: SentenceWord) = sentenceText(shownSentence(words.toList(), table))

    @Test
    fun `without the option nothing changes`() {
        assertEquals("il veux", sentenceText(shownSentence(listOf(person("il"), verb("veux")), agreementTable = null)))
    }

    @Test
    fun `the verb takes the person of a pronoun or of a person`() {
        assertEquals("il veut", shown(person("il"), verb("veux")))
        assertEquals("maman veut", shown(person("maman"), verb("veux")))
        assertEquals("ma maman veut", shown(person("ma"), person("maman"), verb("veux")))
        assertEquals("nous voulons", shown(person("nous"), verb("veux")))
    }

    @Test
    fun `each subject pronoun gives its own person`() {
        assertEquals("tu manges", shown(person("tu"), verb("manger")))
        assertEquals("moi j'ai", shown(person("moi je"), verb("ai")))
        assertEquals("Moi, je mange", shown(person("Moi, je"), verb("manger")))
        assertEquals("mon copain veut", shown(person("mon copain"), verb("veux")))
        assertEquals("elle mange", shown(person("elle"), verb("manger")))
        assertEquals("on mange", shown(person("on"), verb("manger")))
        assertEquals("vous mangez", shown(person("vous"), verb("manger")))
        assertEquals("ils veulent", shown(person("ils"), verb("veux")))
        assertEquals("elles mangent", shown(person("elles"), verb("manger")))
    }

    @Test
    fun `a form right already stays`() {
        assertEquals("tu veux", shown(person("tu"), verb("veux")))
        assertEquals("je veux", shown(person("je"), verb("veux")))
    }

    @Test
    fun `the tense touched is kept and an infinitive goes to the present`() {
        assertEquals("il voulait", shown(person("il"), verb("voulais")))
        assertEquals("je mange", shown(person("je"), verb("manger")))
        assertEquals("il est", shown(person("il"), verb("suis")))
    }

    @Test
    fun `an agreed verb is conjugated, so je elides before it`() {
        assertEquals("j'ouvre", shown(person("je"), verb("ouvrir")))
        // Right already, but from the grid: only agreeing tells it is a conjugated form.
        assertEquals("j'habite", shown(person("je"), verb("habite")))
    }

    @Test
    fun `ne and object pronouns between the subject and the verb are skipped`() {
        assertEquals("il ne veut", shown(person("il"), little("ne"), verb("veux")))
        assertEquals("je vous aime", shown(person("je"), person("vous"), verb("aime")))
        assertEquals("il nous aide", shown(person("il"), person("nous"), verb("aide")))
        assertEquals("tu lui dis", shown(person("tu"), person("lui"), verb("dis")))
        assertEquals("vous le prenez", shown(person("vous"), little("le"), verb("prendre")))
    }

    @Test
    fun `with nothing else before the verb the leftmost nous or vous is the subject`() {
        assertEquals("nous lui parlons", shown(person("nous"), person("lui"), verb("parle")))
        assertEquals("vous nous aidez", shown(person("vous"), person("nous"), verb("aide")))
    }

    @Test
    fun `only the first verb of a clause agrees`() {
        assertEquals("il veut manger", shown(person("il"), verb("veux"), verb("manger")))
        assertEquals("je veux maman manger", shown(person("je"), verb("veux"), person("maman"), verb("manger")))
        assertEquals("je veux manger et boire", shown(person("je"), verb("veux"), verb("manger"), little("et"), verb("boire")))
    }

    @Test
    fun `each clause agrees with its own subject`() {
        assertEquals("je mange et il boit", shown(person("je"), verb("manger"), little("et"), person("il"), verb("boire")))
        assertEquals("je mange mais il boit", shown(person("je"), verb("manger"), little("mais"), person("il"), verb("boire")))
        // Nothing before the verb in its clause: the « nous » skipped is the subject, not the « je » of the clause before.
        assertEquals("je mange et nous parlons", shown(person("je"), verb("manger"), little("et"), person("nous"), verb("parle")))
        assertEquals("je pleure parce qu'il a mal", shown(person("je"), verb("pleurer"), little("parce que"), person("il"), verb("ai mal")))
    }

    @Test
    fun `no agreement without a clear singular subject`() {
        assertEquals("maman et papa veux", shown(person("maman"), little("et"), person("papa"), verb("veux")))
        assertEquals("il et elle veux", shown(person("il"), little("et"), person("elle"), verb("veux")))
        assertEquals("Léa et papa veux", shown(SentenceWord("Léa", category = null, picture = null), little("et"), person("papa"), verb("veux")))
        assertEquals("moi et vous manger", shown(person("moi"), little("et"), person("vous"), verb("manger")))
        assertEquals("moi et ma sœur veux", shown(person("moi"), little("et"), person("ma"), person("sœur"), verb("veux")))
        assertEquals("papa et maman veux", shown(person("papa et maman"), verb("veux")))
        assertEquals("maman et elle veux", shown(person("maman et elle"), verb("veux")))
        assertEquals("moi aussi veux", shown(person("moi aussi"), verb("veux")))
        assertEquals("à moi jouer", shown(person("à moi"), verb("jouer")))
        assertEquals("chez nous dormir", shown(person("chez nous"), verb("dormir")))
        assertEquals("eux veux", shown(person("eux"), verb("veux")))
        assertEquals("moi veux", shown(person("moi"), verb("veux")))
        assertEquals("copains veux", shown(person("copains"), verb("veux")))
        assertEquals("les bébé veux", shown(little("les"), person("bébé"), verb("veux")))
        assertEquals("Thomas veux", shown(person("Thomas"), verb("veux")))
        assertEquals("Félix veux", shown(person("Félix"), verb("veux")))
        assertEquals("des copain veux", shown(little("des"), person("copain"), verb("veux")))
        assertEquals("pomme veux", shown(SentenceWord("pomme", WordCategory.NOUN, picture = null), verb("veux")))
        assertEquals("veux manger", shown(verb("veux"), verb("manger")))
    }

    @Test
    fun `a word typed or taken in the forms page never changes`() {
        assertEquals("il veux", shown(person("il"), SentenceWord("veux", category = null, picture = null)))
        val pageForm = SentenceWord("voulais", WordCategory.VERB, picture = null, isConjugated = true, isFromFormsPage = true)
        assertEquals("il voulais", shown(person("il"), pageForm))
        val pageInfinitive = SentenceWord("manger", WordCategory.VERB, picture = null, isFromFormsPage = true)
        assertEquals("il manger", shown(person("il"), pageInfinitive))
    }

    @Test
    fun `a person after a preposition is not the subject`() {
        assertEquals("avec maman jouer", shown(little("avec"), person("maman"), verb("jouer")))
        assertEquals("avec elle jouer", shown(little("avec"), person("elle"), verb("jouer")))
        assertEquals("où il va", shown(SentenceWord("où", WordCategory.QUESTION, picture = null), person("il"), verb("aller")))
        assertEquals("avec ma maman jouer", shown(little("avec"), little("ma"), person("maman"), verb("jouer")))
    }

    @Test
    fun `two people side by side do not agree`() {
        assertEquals("il elle veux", shown(person("il"), person("elle"), verb("veux")))
        assertEquals("papa maman veux", shown(person("papa"), person("maman"), verb("veux")))
    }

    @Test
    fun `a pronoun never joined by et agrees after it`() {
        assertEquals(
            "je joue avec papa et je mange",
            shown(person("je"), verb("jouer"), little("avec"), person("papa"), little("et"), person("je"), verb("manger")),
        )
    }

    @Test
    fun `a single person after a leading et agrees`() {
        assertEquals("et papa veut", shown(little("et"), person("papa"), verb("veux")))
    }

    @Test
    fun `a verb outside the table stays and the next verb does not take its place`() {
        assertEquals("il zigouiller veux", shown(person("il"), verb("zigouiller"), verb("veux")))
    }

    @Test
    fun `agreeing changes only the label of the verb, pictures and order kept`() {
        val picture = Picture.Pictogram(7)
        val words = listOf(person("Il"), SentenceWord("Veux", WordCategory.VERB, picture))
        assertEquals(
            listOf(person("Il"), SentenceWord("Veut", WordCategory.VERB, picture, isConjugated = true)),
            agreeWithSubjects(words, table),
        )
    }
}
