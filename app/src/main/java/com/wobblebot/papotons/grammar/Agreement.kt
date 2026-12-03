package com.wobblebot.papotons.grammar

import com.wobblebot.papotons.domain.WordCategory

private val SUBJECT_PERSONS = mapOf(
    "je" to GrammaticalPerson.FIRST_SINGULAR,
    "tu" to GrammaticalPerson.SECOND_SINGULAR,
    "il" to GrammaticalPerson.THIRD_SINGULAR,
    "elle" to GrammaticalPerson.THIRD_SINGULAR,
    "on" to GrammaticalPerson.THIRD_SINGULAR,
    "nous" to GrammaticalPerson.FIRST_PLURAL,
    "vous" to GrammaticalPerson.SECOND_PLURAL,
    "ils" to GrammaticalPerson.THIRD_PLURAL,
    "elles" to GrammaticalPerson.THIRD_PLURAL,
)

/** Between the subject and its verb: « ne » and the object pronouns (« il nous aide », « je le prends »). */
private val SKIPPED_BEFORE_VERB = setOf("ne", "me", "te", "se", "le", "la", "les", "lui", "nous", "vous", "leur", "en", "y")

/** Each starts a clause, with its own verb and subject. */
private val CLAUSE_STARTS = setOf("et", "mais", "parce que")
private const val AND = "et"

/** People words that are never a subject of the third person: stressed pronouns and possessives. */
private val NOT_SUBJECTS = setOf("moi", "toi", "eux", "mon", "ma", "ton", "ta", "son", "sa", "notre", "votre")

/** Never joined to another subject by « et » (« papa et il » is not French): always agreed. */
private val CLITIC_SUBJECTS = setOf("je", "tu", "il", "ils", "on")

/** Before the subject pronoun of the same cell: « moi je », « lui il ». */
private val STRESSED_PRONOUNS = setOf("moi", "toi", "lui", "elle", "nous", "vous", "eux", "elles")

/** Before the person, in the same cell or not: « mon copain », « la » « maîtresse ». */
private val SINGULAR_DETERMINERS = setOf("le", "la", "un", "une", "mon", "ma", "ton", "ta", "son", "sa", "notre", "votre", "leur", "ce", "cette")

private val PLURAL_ENDINGS = listOf("s", "x")

/** The words to show and say: agreed with their subjects when [agreementTable] is given, then elided. */
fun shownSentence(words: List<SentenceWord>, agreementTable: ConjugationTable?): List<SentenceToken> =
    sentenceTokens(if (agreementTable == null) words else agreeWithSubjects(words, agreementTable))

/**
 * The first verb of each clause takes the person of its subject, in the tense touched: « il » « veux »
 * → « il veut », « je » « manger » → « je mange ». The verbs after it stay as touched (« il veut
 * manger »), and so does a word taken in the forms page. Same words, same order, same pictures: only
 * the label of an agreed verb changes, marked conjugated even when it was right already, so that « je »
 * elides before it.
 */
fun agreeWithSubjects(words: List<SentenceWord>, table: ConjugationTable): List<SentenceWord> {
    val agreed = words.toMutableList()
    var clauseStart = 0
    var hasVerb = false
    words.forEachIndexed { index, word ->
        if (word.wholeLowercase in CLAUSE_STARTS) {
            clauseStart = index + 1
            hasVerb = false
        } else if (word.category == WordCategory.VERB && !hasVerb) {
            hasVerb = true
            val person = if (word.isFromFormsPage) null else subjectPerson(words, clauseStart, index)
            val form = person?.let { table.formAt(word.label, it) }
            if (form != null) agreed[index] = word.copy(label = form, isConjugated = true)
        }
    }
    return agreed
}

/**
 * The person of the subject of the verb at [verbIndex], or `null` when unsure. The subject heads its clause:
 * only a singular determiner or a question word may come before it, so that neither « avec maman jouer »,
 * « papa maman veux » nor « les bébé veux » agree.
 */
private fun subjectPerson(words: List<SentenceWord>, clauseStart: Int, verbIndex: Int): GrammaticalPerson? {
    val subjectIndex = subjectIndex(words, clauseStart, verbIndex) ?: return null
    val isClauseHead = (clauseStart until subjectIndex).all {
        words[it].wholeLowercase in SINGULAR_DETERMINERS || words[it].category == WordCategory.QUESTION
    }
    if (!isClauseHead) return null
    val subject = words[subjectIndex]
    if (splitWords(subject.wholeLowercase).last() !in CLITIC_SUBJECTS && isJoinedByAnd(words, clauseStart)) return null
    return pronounPerson(subject) ?: GrammaticalPerson.THIRD_SINGULAR.takeIf { isSingularPerson(subject) }
}

/**
 * The first word before the verb that is neither « ne » nor an object pronoun. With nothing else before
 * the verb, the leftmost « nous » or « vous » skipped (« nous lui parle »).
 */
private fun subjectIndex(words: List<SentenceWord>, clauseStart: Int, verbIndex: Int): Int? {
    var leftmostSkipped: Int? = null
    for (index in verbIndex - 1 downTo clauseStart) {
        val text = words[index].wholeLowercase
        if (text !in SKIPPED_BEFORE_VERB) return index
        if (text in SUBJECT_PERSONS) leftmostSkipped = index
    }
    return leftmostSkipped
}

/**
 * Maybe two subjects (« maman et papa », « Léa et elle »): the clause starts with « et » after anything but
 * a verb, read across the cut. « je mange et papa boit » agrees.
 */
private fun isJoinedByAnd(words: List<SentenceWord>, clauseStart: Int): Boolean {
    if (words.getOrNull(clauseStart - 1)?.wholeLowercase != AND) return false
    val before = words.getOrNull(clauseStart - 2) ?: return false
    return before.category != WordCategory.VERB
}

/** A subject pronoun, alone or after stressed pronouns in its cell (« moi je », « Moi, je »); never « chez nous », « moi aussi ». */
private fun pronounPerson(word: SentenceWord): GrammaticalPerson? {
    val cellWords = splitWords(word.wholeLowercase)
    return SUBJECT_PERSONS[cellWords.last()]?.takeIf {
        cellWords.dropLast(1).all { stressed -> stressed.trimEnd { !it.isLetter() } in STRESSED_PRONOUNS }
    }
}

/**
 * « maman », « mon copain », a first name; never a name in -s or -x (« Thomas »), which could be plural, nor
 * « copains », nor a cell such as « papa et maman » or « à moi ».
 */
private fun isSingularPerson(word: SentenceWord): Boolean {
    val cellWords = splitWords(word.wholeLowercase)
    val person = cellWords.last()
    return word.category == WordCategory.PEOPLE &&
        cellWords.dropLast(1).all { it in SINGULAR_DETERMINERS } &&
        person !in NOT_SUBJECTS &&
        PLURAL_ENDINGS.none(person::endsWith)
}
