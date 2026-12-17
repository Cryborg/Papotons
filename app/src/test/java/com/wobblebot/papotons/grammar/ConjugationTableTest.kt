package com.wobblebot.papotons.grammar

import com.wobblebot.papotons.data.board.CoreVocabulary
import com.wobblebot.papotons.domain.WordCategory
import com.wobblebot.papotons.grammar.GrammaticalPerson.FIRST_PLURAL
import com.wobblebot.papotons.grammar.GrammaticalPerson.FIRST_SINGULAR
import com.wobblebot.papotons.grammar.GrammaticalPerson.SECOND_PLURAL
import com.wobblebot.papotons.grammar.GrammaticalPerson.THIRD_PLURAL
import com.wobblebot.papotons.grammar.GrammaticalPerson.THIRD_SINGULAR
import com.wobblebot.papotons.resourceStrings
import com.wobblebot.papotons.stringNamesById
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ConjugationTableTest {
    /** Le vrai fichier embarqué : les tests tournent depuis le dossier du module. */
    private val table = ConjugationTable.parse(File("src/main/assets/conjugations.tsv").readText())

    private fun forms(label: String) = checkNotNull(table.formsOf(label)) { "no forms for $label" }

    /** One-word tenses, whose forms start with the verb itself. */
    private val simpleTenses = listOf(Tense.PRESENT, Tense.IMPERFECT, Tense.FUTURE)

    @Test
    fun `the bundled table is well formed`() {
        assertEquals(emptyList<Int>(), table.malformedLines)
    }

    @Test
    fun `a conjugated label finds its verb, each form at its tense and person`() {
        val vouloir = forms("veux")

        assertEquals("vouloir", vouloir.infinitive)
        // Personnes et temps différents à chaque fois : une inversion de lignes ou de colonnes rougit.
        assertEquals("ai voulu", vouloir.form(Tense.PAST_COMPOUND, FIRST_SINGULAR))
        assertEquals("vouliez", vouloir.form(Tense.IMPERFECT, SECOND_PLURAL))
        assertEquals("veut", vouloir.form(Tense.PRESENT, THIRD_SINGULAR))
        assertEquals("allons vouloir", vouloir.form(Tense.NEAR_FUTURE, FIRST_PLURAL))
        assertEquals("voudront", vouloir.form(Tense.FUTURE, THIRD_PLURAL))
    }

    @Test
    fun `an infinitive label finds its verb`() {
        assertEquals("mangeons", forms("manger").form(Tense.PRESENT, FIRST_PLURAL))
    }

    @Test
    fun `a compound label finds its own verb, not its auxiliary`() {
        val manger = forms("ai mangé")

        assertEquals("manger", manger.infinitive)
        assertEquals("mangeait", manger.form(Tense.IMPERFECT, THIRD_SINGULAR))
        assertEquals("sommes tombés", forms("vais tomber").form(Tense.PAST_COMPOUND, FIRST_PLURAL))
    }

    @Test
    fun `a phrase conjugates its first word and keeps the rest`() {
        val avoirBesoin = forms("avoir besoin")

        assertEquals("avoir besoin", avoirBesoin.infinitive)
        assertEquals("avaient besoin", avoirBesoin.form(Tense.IMPERFECT, THIRD_PLURAL))
        assertEquals("vais avoir besoin", avoirBesoin.form(Tense.NEAR_FUTURE, FIRST_SINGULAR))
        assertEquals("ai eu besoin", avoirBesoin.form(Tense.PAST_COMPOUND, FIRST_SINGULAR))
        // Seule la ponctuation finale tombe : un nombre en fin de case reste dans chaque forme.
        assertEquals("compte jusqu'à 10", forms("compter jusqu'à 10 !").form(Tense.PRESENT, FIRST_SINGULAR))
    }

    @Test
    fun `a form shared by two verbs goes to the more frequent one`() {
        // « suis » : être et suivre. Être vient d'abord dans la table.
        assertEquals("être", forms("suis").infinitive)
    }

    @Test
    fun `case, final punctuation and a non breaking space do not matter`() {
        assertEquals("manger", forms("Manger !").infinitive)
        assertEquals("avoir besoin", forms("avoir\u00a0besoin").infinitive)
    }

    @Test
    fun `a label outside the table has no forms`() {
        assertNull(table.formsOf("ubériser"))
        assertNull(table.formsOf("eau"))
        assertNull(table.formsOf(""))
        assertNull(table.formsOf(" ! "))
    }

    @Test
    fun `a form shared by two verbs of the table is a choice, not an accident`() {
        // Chaque forme partagée est rendue au premier verbe de la table : la liste est figée ici pour
        // qu'un verbe ajouté qui en crée une nouvelle soit décidé, pas subi.
        val lines = File("src/main/assets/conjugations.tsv").readLines().filter { it.isNotEmpty() }
        val owners = HashMap<String, MutableSet<String>>()
        for (line in lines) {
            val infinitive = line.substringBefore('\t')
            val forms = checkNotNull(table.formsOf(infinitive))
            for (tense in simpleTenses) {
                for (person in GrammaticalPerson.entries) owners.getOrPut(forms.form(tense, person)) { mutableSetOf() } += infinitive
            }
        }

        assertEquals(mapOf("suis" to setOf("être", "suivre")), owners.filterValues { it.size > 1 })
    }

    @Test
    fun `a duplicated infinitive is set aside and the first one is kept`() {
        val first = (listOf("aimer") + List(30) { "a$it" }).joinToString("\t")
        val second = (listOf("aimer") + List(30) { "b$it" }).joinToString("\t")
        val parsed = ConjugationTable.parse("$first\n$second\n")

        assertEquals(listOf(2), parsed.malformedLines)
        assertEquals("a12", parsed.formsOf("aimer")?.form(Tense.PRESENT, FIRST_SINGULAR))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `verb forms of the wrong size cannot exist`() {
        VerbForms("aimer", persistentListOf("aime"))
    }

    @Test
    fun `a line with the wrong column count is set aside and the others are read`() {
        val good = (listOf("aimer") + List(30) { "f$it" }).joinToString("\t")
        val short = "jouer\tjoue"
        val parsed = ConjugationTable.parse("$short\n$good\n")

        assertEquals(listOf(1), parsed.malformedLines)
        assertEquals(1, parsed.verbCount)
        assertEquals("f12", parsed.formsOf("aimer")?.form(Tense.PRESENT, FIRST_SINGULAR))
    }

    @Test
    fun `every verb of the core vocabulary has its forms`() {
        val french = resourceStrings("values", "strings_vocabulary.xml")
        val vocabulary = CoreVocabulary.build { id -> checkNotNull(french[stringNamesById[id]]) { "no French text for $id" } }
        val verbs = vocabulary.cells.filter { WordCategory.fromStoredName(it.category) == WordCategory.VERB }.map { it.label }

        // Les verbes d'intention conjugués de l'accueil, et l'infinitif qu'on attend pour chacun.
        val expected = mapOf("veux" to "vouloir", "peux" to "pouvoir", "aime" to "aimer", "vais" to "aller", "suis" to "être", "ai" to "avoir")
        // Sans quoi un vocabulaire mal lu (aucun verbe) passerait la boucle sans rien vérifier.
        assertTrue(verbs.containsAll(expected.keys))
        for (label in verbs) {
            assertEquals(label, expected[label] ?: label, table.formsOf(label)?.infinitive)
        }
    }

    @Test
    fun `the table follows the order of verbs txt`() {
        // L'ordre décide d'une forme partagée (« suis ») : une liste modifiée sans régénérer la table rougit ici.
        val listed = File("../tools/grammar/verbs.txt").readLines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val generated = File("src/main/assets/conjugations.tsv").readLines().filter { it.isNotEmpty() }.map { it.substringBefore('\t') }

        assertEquals(listed, generated)
    }

    @Test
    fun `every verb of the table starting with h is classified, and its simple forms with it`() {
        // A verb in h added to the table forces a decision here on « je » before its forms: mute h
        // (« j'habite ») or aspirated, to add to the starts of CONSONANT_SOUND_STARTS (« je hurle »).
        val expected = mapOf("habiter" to true, "habiller" to true)
        val generated = File("src/main/assets/conjugations.tsv").readLines().filter { it.isNotEmpty() }.map { it.substringBefore('\t') }
        val hVerbs = generated.filter { it.startsWith("h") }

        assertEquals(expected, hVerbs.associateWith(::startsWithVowelSound))
        for (verb in hVerbs) {
            for (tense in simpleTenses) {
                for (person in GrammaticalPerson.entries) {
                    val form = forms(verb).form(tense, person)
                    assertEquals(form, startsWithVowelSound(verb), startsWithVowelSound(form))
                }
            }
        }
    }

    @Test
    fun `a form at another person keeps the tense touched`() {
        assertEquals("veut", table.formAt("veux", THIRD_SINGULAR))
        assertEquals("voulait", table.formAt("voulais", THIRD_SINGULAR))
        assertEquals("voudrons", table.formAt("voudra", FIRST_PLURAL))
    }

    @Test
    fun `an infinitive goes to the present`() {
        assertEquals("mange", table.formAt("manger", FIRST_SINGULAR))
        assertEquals("prenez", table.formAt("prendre", SECOND_PLURAL))
    }

    @Test
    fun `only the head changes, capital, complement and punctuation kept`() {
        assertEquals("a besoin", table.formAt("ai besoin", THIRD_SINGULAR))
        assertEquals(" veut", table.formAt(" veux", THIRD_SINGULAR))
        assertEquals("Veut\u00a0pas !", table.formAt("Veux\u00a0pas !", THIRD_SINGULAR))
    }

    @Test
    fun `a compound form agrees as a whole`() {
        assertEquals("sommes tombés", table.formAt("est tombé", FIRST_PLURAL))
        assertEquals("Est allé !", table.formAt("Sont allés !", THIRD_SINGULAR))
        assertEquals("a mangé une pomme", table.formAt("ai mangé une pomme", THIRD_SINGULAR))
        assertEquals("allons dormir", table.formAt("vais dormir", FIRST_PLURAL))
    }

    @Test
    fun `a form shared by two verbs agrees as the more frequent one`() {
        assertEquals("est", table.formAt("suis", THIRD_SINGULAR))
    }

    @Test
    fun `a label outside the table has no form at another person`() {
        assertNull(table.formAt("pomme", THIRD_SINGULAR))
        assertNull(table.formAt("", THIRD_SINGULAR))
    }
}
