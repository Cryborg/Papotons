package com.wobblebot.papotons.domain

/** The stored value of [ThemeChoice.LIGHT], also the column's default. */
const val LIGHT_THEME_STORED_VALUE = "light"

/**
 * A user's theme. Stored as [storedValue] (in the base and the `.obz`), never by name, so that
 * renaming an entry never changes a saved theme.
 */
enum class ThemeChoice(val storedValue: String) {
    LIGHT(LIGHT_THEME_STORED_VALUE),
    DARK("dark"),
    SYSTEM("system"),
    ;

    fun isDark(isSystemDark: Boolean): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        SYSTEM -> isSystemDark
    }

    companion object {
        /** Absent, from another version or scrambled: light, never a refusal. */
        fun fromStored(value: String?): ThemeChoice = entries.firstOrNull { it.storedValue == value } ?: LIGHT
    }
}
