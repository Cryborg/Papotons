package com.wobblebot.papotons.keyboard

/** Every row of the keyboard spans this many columns, whatever the layout: switching moves no key. */
const val KEYBOARD_COLUMN_COUNT = 10

const val APOSTROPHE_KEY = '\''
const val HYPHEN_KEY = '-'

/** The digits row, shared by both layouts. */
val DIGIT_KEYS: List<Char> = "1234567890".toList()

/**
 * The letter rows of each layout. The last row is shorter and centred; both layouts share every row
 * size, so the two only differ by the labels of their keys.
 */
enum class KeyboardLayout(val letterRows: List<List<Char>>) {
    AZERTY(rows("azertyuiop", "qsdfghjklm", "wxcvbn$APOSTROPHE_KEY$HYPHEN_KEY")),
    ALPHABETICAL(rows("abcdefghij", "klmnopqrst", "uvwxyz$APOSTROPHE_KEY$HYPHEN_KEY")),
    ;

    /** The other layout: the switch key goes back and forth. */
    fun switched(): KeyboardLayout = if (this == AZERTY) ALPHABETICAL else AZERTY

    companion object {
        val DEFAULT = AZERTY

        /** An unknown stored name falls back to [DEFAULT]. */
        fun fromStoredName(name: String?): KeyboardLayout = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

private fun rows(vararg rows: String): List<List<Char>> = rows.map { it.toList() }

/** What a long press on a letter offers, the letter itself first. */
val ACCENT_VARIANTS: Map<Char, List<Char>> = mapOf(
    'a' to "aàâæ",
    'c' to "cç",
    'e' to "eéèêë",
    'i' to "iîï",
    'o' to "oôœ",
    'u' to "uùûü",
    'y' to "yÿ",
).mapValues { (_, variants) -> variants.toList() }

/**
 * The word being typed, and the letter whose variants replace the digits row (`null`: the digits
 * show). Each key returns the next state; nothing here speaks or writes the sentence.
 */
data class KeyboardInput(val text: String = "", val variantsOf: Char? = null) {
    /** The word that would enter the sentence: `null` without a letter or a digit (a lone `'` is not a word). */
    val word: String? get() = text.trim().takeIf { word -> word.any(Char::isLetterOrDigit) }

    /** What replaces the digits row, `null`: the digits. */
    val variants: List<Char>? get() = variantsOf?.let(ACCENT_VARIANTS::get)

    /** A key tapped: typed, and the digits come back. */
    fun type(key: Char): KeyboardInput = KeyboardInput(text + key)

    /**
     * Types the key like a tap, so a press held too long by mistake still types what was meant, and
     * opens the variants of a letter that has some.
     */
    fun longPress(key: Char): KeyboardInput = type(key).copy(variantsOf = key.takeIf { it in ACCENT_VARIANTS })

    /** A variant replaces the letter the long press typed. */
    fun chooseVariant(variant: Char): KeyboardInput = if (variantsOf == null) this else KeyboardInput(text.dropLast(1) + variant)

    fun closeVariants(): KeyboardInput = copy(variantsOf = null)

    fun deleteLast(): KeyboardInput = KeyboardInput(text.dropLast(1))
}
