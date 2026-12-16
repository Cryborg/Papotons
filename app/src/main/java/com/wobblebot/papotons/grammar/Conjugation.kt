package com.wobblebot.papotons.grammar

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.util.Locale

/**
 * Les temps de la page des formes, dans l'ordre de ses colonnes et de `assets/conjugations.tsv`
 * (généré par `tools/grammar/generate_conjugations.py`) : changer cet ordre décale toute la table.
 */
enum class Tense { PAST_COMPOUND, IMPERFECT, PRESENT, NEAR_FUTURE, FUTURE }

/** Les personnes, dans l'ordre des lignes de la page et de la table (je, tu, il, nous, vous, ils). */
enum class GrammaticalPerson { FIRST_SINGULAR, SECOND_SINGULAR, THIRD_SINGULAR, FIRST_PLURAL, SECOND_PLURAL, THIRD_PLURAL }

private val PERSON_COUNT = GrammaticalPerson.entries.size
private val FORM_COUNT = Tense.entries.size * PERSON_COUNT

/** Une ligne de la table : l'infinitif, puis chaque forme. */
private val COLUMN_COUNT = 1 + FORM_COUNT
private const val COLUMN_SEPARATOR = '\t'

/** The order a form looks for its tense: « finis » says the present. */
private val TENSES_BY_PRIORITY = listOf(Tense.PRESENT, Tense.IMPERFECT, Tense.FUTURE, Tense.PAST_COMPOUND, Tense.NEAR_FUTURE)

/** The auxiliary and the participle or infinitive: « ai mangé », « vais manger ». */
private const val COMPOUND_WORD_COUNT = 2

/** A form of the table: its verb and its tense. */
private data class KnownForm(val infinitive: String, val tense: Tense)

/** The verb a cell starts with: its form, and the words it takes as they are written. */
private data class SpokenVerb(val form: KnownForm, val words: List<String>)

/** The words of a cell, its end punctuation aside (« veux ! »). */
private fun spokenWords(spoken: String): List<String> = splitWords(spoken.trim().trimEnd { !it.isLetterOrDigit() }).filter { it.isNotEmpty() }

/** Place d'une forme dans une ligne de la table, infinitif exclu. */
private fun formIndex(tense: Tense, person: GrammaticalPerson): Int = tense.ordinal * PERSON_COUNT + person.ordinal

/** Les formes d'un verbe, son complément compris (« avoir besoin » : « ai besoin »). */
@Immutable
data class VerbForms(
    val infinitive: String,
    /** Temps par temps, personne par personne : l'ordre de [Tense] puis de [GrammaticalPerson]. */
    private val forms: ImmutableList<String>,
) {
    init {
        require(forms.size == FORM_COUNT) { "${forms.size} forms instead of $FORM_COUNT" }
    }

    fun form(tense: Tense, person: GrammaticalPerson): String = forms[formIndex(tense, person)]
}

/** La table de conjugaison embarquée, et les numéros (à partir de 1) des lignes ignorées : mal formées ou infinitif en double. */
class ConjugationTable private constructor(
    /** Formes de chaque infinitif, dans l'ordre de la table. */
    private val formsByInfinitive: Map<String, List<String>>,
    val malformedLines: List<Int>,
) {
    /**
     * Form → the first verb of the table that has it, and its tense (the table goes by frequency: « suis » is être).
     * An infinitive comes first and says the present.
     */
    private val knownForms: Map<String, KnownForm> = buildMap {
        for (infinitive in formsByInfinitive.keys) put(infinitive, KnownForm(infinitive, Tense.PRESENT))
        for ((infinitive, forms) in formsByInfinitive) {
            for (tense in TENSES_BY_PRIORITY) {
                for (person in GrammaticalPerson.entries) {
                    putIfAbsent(forms[formIndex(tense, person)], KnownForm(infinitive, tense))
                }
            }
        }
    }

    val verbCount: Int get() = formsByInfinitive.size

    /**
     * Les formes du verbe que dit une case : elle commence par un infinitif (« manger ») ou une forme
     * (« veux », « ai mangé ») de la table, et le reste (« besoin ») suit chaque forme. `null` hors table.
     */
    fun formsOf(spoken: String): VerbForms? {
        val words = spokenWords(spoken)
        val verb = verbAtStart(words) ?: return null
        val infinitive = verb.form.infinitive
        val complement = words.drop(verb.words.size).joinToString(" ")
        fun withComplement(form: String) = if (complement.isEmpty()) form else "$form $complement"
        return VerbForms(
            infinitive = withComplement(infinitive),
            forms = formsByInfinitive.getValue(infinitive).map(::withComplement).toImmutableList(),
        )
    }

    /**
     * [spoken] with its verb at [person], in the tense it says (an infinitive says the present): « voulais »
     * at il → « voulait », « est tombé » at nous → « sommes tombés », « ai besoin » → « a besoin ». Only the
     * verb changes, its capital kept; the rest stays as written. `null` outside the table.
     */
    fun formAt(spoken: String, person: GrammaticalPerson): String? {
        val verb = verbAtStart(spokenWords(spoken)) ?: return null
        val form = formsByInfinitive.getValue(verb.form.infinitive)[formIndex(verb.form.tense, person)]
        val shown = if (verb.words.first().first().isUpperCase()) form.replaceFirstChar { it.titlecase(Locale.FRENCH) } else form
        val start = spoken.length - spoken.trimStart().length
        val end = verb.words.fold(start) { from, word -> spoken.indexOf(word, from) + word.length }
        return spoken.substring(0, start) + shown + spoken.substring(end)
    }

    /** A compound form goes before its auxiliary alone: « est tombé » is tomber, « ai besoin » is avoir. */
    private fun verbAtStart(words: List<String>): SpokenVerb? = listOf(COMPOUND_WORD_COUNT, 1).firstNotNullOfOrNull { count ->
        val start = words.take(count)
        knownForms[start.joinToString(" ").lowercase(Locale.FRENCH)]?.let { SpokenVerb(it, start) }
    }

    companion object {
        val EMPTY = ConjugationTable(emptyMap(), emptyList())

        /** Lit `assets/conjugations.tsv` : une ligne au mauvais nombre de colonnes, ou d'un infinitif déjà lu, est écartée. */
        fun parse(text: String): ConjugationTable {
            val formsByInfinitive = LinkedHashMap<String, List<String>>()
            val malformedLines = mutableListOf<Int>()
            for ((index, line) in text.lineSequence().withIndex()) {
                if (line.isEmpty()) continue
                val columns = line.split(COLUMN_SEPARATOR)
                if (columns.size != COLUMN_COUNT || columns.any { it.isBlank() } || columns.first() in formsByInfinitive) {
                    malformedLines += index + 1
                    continue
                }
                formsByInfinitive[columns.first()] = columns.drop(1)
            }
            return ConjugationTable(formsByInfinitive, malformedLines)
        }
    }
}
