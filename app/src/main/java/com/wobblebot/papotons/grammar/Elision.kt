package com.wobblebot.papotons.grammar

import androidx.compose.runtime.Immutable
import com.wobblebot.papotons.domain.Picture
import com.wobblebot.papotons.domain.WordCategory
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import java.util.Locale

private const val ELIDABLE_SUBJECT = "je"
private const val APOSTROPHE = '\''
/** Typed by the adult in a label (« jusqu’à »): worth the straight apostrophe. */
private const val TYPOGRAPHIC_APOSTROPHE = '’'
private const val LETTER_H = 'h'
private const val LETTER_Y = 'y'
private const val WORD_SEPARATOR = ' '
/** Before « ? », as in the vocabulary (« quoi ? »): a line never starts with a lone « ? ». */
private const val NO_BREAK_SPACE = '\u00a0'

/** The word the « ? » button adds at the end of the sentence. */
const val QUESTION_MARK = "?"
/** Voyelles en tête de mot (partagées avec les tests du vocabulaire). */
internal const val VOWELS = "aàâäeéèêëiîïoôöuùûüyÿœæ"
/** Les mots d'une case, séparés par une espace ou une espace insécable (« quoi ? », « avoir besoin »). */
internal fun splitWords(text: String): List<String> = text.split(' ', NO_BREAK_SPACE)

/**
 * Terminaisons de l'infinitif : « je aller » ne devient pas « j'aller ». Elles écartent aussi les
 * formes conjuguées en -re (« j'adore », « j'ouvre ») : mieux vaut « je adore » qu'un « j' » faux.
 */
private val INFINITIVE_ENDINGS = listOf("er", "ir", "re")

/**
 * Word starts that, despite a vowel or an h, let nothing elide before them: aspirated h (« le
 * hibou », « je hurle »), « onze », « oui ». The only such list, read by the rule of « je » too. A
 * start must take no word with a mute h: « héros » leaves « héroïne », and « hall » would take
 * « hallucination ». Accepted: « huit » takes « huitre » spelt without its circumflex.
 */
private val CONSONANT_SOUND_STARTS = listOf(
    "hach", "hai", "haï", "halte", "hamac", "hamburger", "hamster", "hanche", "hand", "hangar", "hant", "hareng", "haricot",
    "harcel", "harcèl", "harn", "harp", "hasard", "hât", "haut", "hérisson", "héron", "héros", "hêtre", "heurt", "hibou", "hip-hop", "hiss", "hoch", "hockey",
    "homard", "hont", "hoquet", "hors", "hot dog", "hot-dog", "hotte", "housse", "houx", "hublot", "huit", "hurl", "hutte",
    "onz", "oui",
)

/** Only these words change their form: a « la » cell filed as a noun (the musical note) stays. */
private val GRAMMATICAL_CATEGORIES = setOf(WordCategory.PEOPLE, WordCategory.LITTLE_WORD, WordCategory.NEGATION, WordCategory.QUESTION)

/** Lose their vowel before a vowel sound: « la » « eau » → « l'eau ». */
private val ELIDING_WORDS = setOf("le", "la", "de", "ne", "que", "me", "te", "se")
private val LE_OR_LA = setOf("le", "la")
/** Before these, « le » or « la » can only be a pronoun after its verb, kept whole: « donner la à maman », « mets le ici ». */
private val LITTLE_WORDS_AFTER_PRONOUN = setOf("à", "au", "aux", "avec", "avant", "après", "aussi", "en", "encore", "et", "ici", "ou", "où")
private const val DEMONSTRATIVE = "ce"
private val DEMONSTRATIVE_LIAISON_CATEGORIES = setOf(WordCategory.NOUN, WordCategory.DESCRIPTOR)
private const val CONDITIONAL = "si"
private val ELIDING_CONDITIONAL_BEFORE = setOf("il", "ils")
private val ELIDING_SUBJECT_BEFORE = setOf("en", "y")

/** Before a vowel sound: « ma école » → « mon école », « ce avion » → « cet avion ». */
private val LIAISON_FORMS = mapOf("ma" to "mon", "ta" to "ton", "sa" to "son", DEMONSTRATIVE to "cet")

/** Preposition and article merged, unless a verb follows (« à le faire »). */
private val CONTRACTIONS = mapOf(
    ("à" to "le") to "au",
    ("à" to "les") to "aux",
    ("de" to "le") to "du",
    ("de" to "les") to "des",
)

/**
 * A word of the current sentence, as touched. [isConjugated]: surely a conjugated form (the table says so,
 * not its ending), taken in the forms page or agreed with its subject. [isFromFormsPage]: taken in the forms
 * page, its infinitive included; agreement never touches it.
 */
data class SentenceWord(
    val label: String,
    val category: WordCategory?,
    val picture: Picture?,
    val isConjugated: Boolean = false,
    val isFromFormsPage: Boolean = false,
)

/**
 * Un mot de la phrase tel qu'il s'affiche et se dit, avec l'image de chaque case touchée qui en a
 * une : une élision en garde jusqu'à deux (« j'ai » : celle de « je », puis celle du verbe).
 */
@Immutable
data class SentenceToken(val text: String, val pictures: ImmutableList<Picture>)

/**
 * The words to show and say. A touched word only changes its form, it never becomes another word:
 * - « je » before a conjugated verb starting with a vowel becomes « j' » joined to the verb
 *   (« j'ai »). Before an infinitive (« je aller ») or another word (« je eau ») nothing changes:
 *   the voice must say what was touched. A form of the forms page elides before a mute h too
 *   (« j'habite ») and in -re (« j'ouvre »); « je » also elides before « en » and « y ».
 * - A pronoun, a little word, a negation or a question word elides before a vowel sound (« l'eau », « parce
 *   qu'il », « s'il »), merges (« au parc », « des chats ») or takes its liaison form (« mon
 *   école », « cet avion »). Elision comes before merging: « à l'arbre ».
 * A merged word keeps the picture of each touched cell that has one.
 */
fun sentenceTokens(words: List<SentenceWord>): List<SentenceToken> = buildList {
    // An elided word (« qu' ») waits for the word after it, worked out first: « parce qu'au parc ».
    var elidedText = ""
    var elidedPictures = emptyList<Picture>()
    var index = 0
    while (index < words.size) {
        val word = words[index]
        val next = words.getOrNull(index + 1)
        val contraction = next?.let { word.contractionWith(it, followedBy = words.getOrNull(index + 2)) }
        val touched = if (contraction != null) listOfNotNull(word, next) else listOf(word)
        val pictures = elidedPictures + touched.mapNotNull { it.picture }
        index += touched.size
        if (contraction == null && next != null && word.elidesBefore(next)) {
            elidedText += word.label.dropLast(1) + APOSTROPHE
            elidedPictures = pictures
        } else {
            add(SentenceToken(elidedText + (contraction ?: next?.let(word::liaisonFormBefore) ?: word.label), pictures.toImmutableList()))
            elidedText = ""
            elidedPictures = emptyList()
        }
    }
}

/** La phrase en texte : la même pour la voix et pour TalkBack. */
fun sentenceText(tokens: List<SentenceToken>): String = buildString {
    tokens.forEachIndexed { index, token ->
        if (index > 0) append(if (token.text == QUESTION_MARK) NO_BREAK_SPACE else WORD_SEPARATOR)
        append(token.text)
    }
}

/** True when the last word ends with « ? »: the one of the button, or a word such as « quoi ? ». */
fun endsWithQuestion(words: List<SentenceWord>): Boolean = words.lastOrNull()?.label?.let(::isQuestion) == true

/** True when [text] ends with « ? », trailing spaces aside: the voice says it as a question. */
fun isQuestion(text: String): Boolean = text.trimEnd().endsWith(QUESTION_MARK)

/**
 * True when [text] starts with a vowel sound: a vowel or a mute h, but « y » before a vowel
 * (« yaourt ») and the starts of [CONSONANT_SOUND_STARTS] sound like a consonant.
 */
internal fun startsWithVowelSound(text: String): Boolean {
    val lowercase = text.lowercase(Locale.FRENCH)
    if (CONSONANT_SOUND_STARTS.any(lowercase::startsWith)) return false
    val word = splitWords(lowercase).first()
    return when (word.firstOrNull()) {
        null -> false
        LETTER_H -> true
        LETTER_Y -> word.length == 1 || word[1] !in VOWELS
        else -> word.first() in VOWELS
    }
}

/** The last word of the label, after its last apostrophe: « que » of « parce que », « à » of « jusqu'à ». */
private val SentenceWord.tail: String
    get() = label.takeLastWhile { it != WORD_SEPARATOR && it != NO_BREAK_SPACE && it != APOSTROPHE && it != TYPOGRAPHIC_APOSTROPHE }

private val SentenceWord.lowercaseTail: String get() = tail.lowercase(Locale.FRENCH)

internal val SentenceWord.wholeLowercase: String get() = label.trim().lowercase(Locale.FRENCH)

private val SentenceWord.isGrammatical: Boolean get() = category in GRAMMATICAL_CATEGORIES

/** The label with its tail replaced by [replacement], capital kept (« À » « le » → « Au »). */
private fun SentenceWord.withTail(replacement: String): String {
    val shown = if (tail.firstOrNull()?.isUpperCase() == true) replacement.replaceFirstChar { it.titlecase(Locale.FRENCH) } else replacement
    return label.dropLast(tail.length) + shown
}

private fun SentenceWord.contractionWith(next: SentenceWord, followedBy: SentenceWord?): String? {
    if (!isGrammatical || !next.isGrammatical || followedBy?.category == WordCategory.VERB) return null
    val contracted = CONTRACTIONS[lowercaseTail to next.wholeLowercase] ?: return null
    // « à le arbre »: « le » elides into « arbre » and « à » stays.
    if (followedBy != null && next.elidesBefore(followedBy)) return null
    return withTail(contracted)
}

private fun SentenceWord.elidesBefore(next: SentenceWord): Boolean {
    val tail = lowercaseTail
    if (tail == ELIDABLE_SUBJECT) return next.isElidingVerb() || next.wholeLowercase in ELIDING_SUBJECT_BEFORE
    if (!isGrammatical) return false
    return when (tail) {
        CONDITIONAL -> next.wholeLowercase in ELIDING_CONDITIONAL_BEFORE
        // « ce » « est » → « c'est »; before a noun « cet », its liaison form.
        DEMONSTRATIVE -> next.isElidingVerb()
        in ELIDING_WORDS -> startsWithVowelSound(next.label) && !(tail in LE_OR_LA && next.startsAfterPronoun())
        else -> false
    }
}

private fun SentenceWord.startsAfterPronoun(): Boolean =
    category != WordCategory.NOUN && splitWords(wholeLowercase).first() in LITTLE_WORDS_AFTER_PRONOUN

private fun SentenceWord.liaisonFormBefore(next: SentenceWord): String? {
    if (!isGrammatical || !startsWithVowelSound(next.label)) return null
    // « cet » only before a noun or a descriptor: neither « cet aller », « cet à » nor, typed, « cet est ».
    if (lowercaseTail == DEMONSTRATIVE && next.category !in DEMONSTRATIVE_LIAISON_CATEGORIES) return null
    return LIAISON_FORMS[lowercaseTail]?.let(::withTail)
}

private fun SentenceWord.isElidingVerb(): Boolean {
    if (category != WordCategory.VERB) return false
    if (isConjugated) return startsWithVowelSound(label)
    // A grid label is not known to be conjugated: no elision before its h.
    val startsWithVowel = label.firstOrNull()?.lowercaseChar() != LETTER_H && startsWithVowelSound(label)
    // The first word alone: « aller vite » or « aller ! » stay infinitives.
    val firstWord = splitWords(label).first().trimEnd { !it.isLetter() }
    val isInfinitive = INFINITIVE_ENDINGS.any { firstWord.endsWith(it, ignoreCase = true) }
    return startsWithVowel && !isInfinitive
}
