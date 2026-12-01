package com.wobblebot.papotons.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.wobblebot.papotons.domain.WordCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MIN_TEXT_CONTRAST = 4.5f
private const val MIN_BORDER_CONTRAST = 3f
private const val LUMINANCE_OFFSET = 0.05f

/** Lisibilité des cases en basse vision : libellé à 4,5:1 et contour à 3:1 sur chaque fond. */
class ThemeColorsTest {
    private val scheme = PapotonsLightColorScheme
    /** Tous les fonds de case : les huit catégories, plus le dossier et le mot sans catégorie. */
    private val backgrounds: Map<Any, Color> = WordCategory.entries.associateWith(::wordCategoryBackground) +
        mapOf("folder without category" to scheme.secondaryContainer, "word without category" to scheme.surfaceVariant)

    private fun contrast(first: Color, second: Color): Float {
        val lighter = maxOf(first.luminance(), second.luminance())
        val darker = minOf(first.luminance(), second.luminance())
        return (lighter + LUMINANCE_OFFSET) / (darker + LUMINANCE_OFFSET)
    }

    @Test
    fun `every category has its own background`() {
        val categoryBackgrounds = WordCategory.entries.map(::wordCategoryBackground)
        assertEquals(categoryBackgrounds.size, categoryBackgrounds.toSet().size)
    }

    @Test
    fun `the message bar hint stays readable`() {
        assertTrue(contrast(scheme.onSurfaceVariant, scheme.surfaceVariant) >= MIN_TEXT_CONTRAST)
    }

    @Test
    fun `labels stay readable on every category background`() {
        for ((category, background) in backgrounds) {
            assertTrue("$category: ${contrast(scheme.onSurface, background)}", contrast(scheme.onSurface, background) >= MIN_TEXT_CONTRAST)
        }
    }

    @Test
    fun `cell borders stay visible on every background and on the page`() {
        for ((category, background) in backgrounds + ("page" to scheme.background)) {
            assertTrue("$category: ${contrast(scheme.outline, background)}", contrast(scheme.outline, background) >= MIN_BORDER_CONTRAST)
        }
    }

    private val dark = PapotonsDarkColorScheme
    private val darkSurfaces = mapOf(
        "background" to dark.background,
        "surface" to dark.surface,
        "lowest" to dark.surfaceContainerLowest,
        "low" to dark.surfaceContainerLow,
        "container" to dark.surfaceContainer,
        "high" to dark.surfaceContainerHigh,
        "highest" to dark.surfaceContainerHighest,
        // Background of the Settings, under their cards.
        "variant" to dark.surfaceVariant,
    )

    private fun assertContrast(label: String, first: Color, second: Color, minimum: Float) {
        assertTrue("$label: ${contrast(first, second)}", contrast(first, second) >= minimum)
    }

    @Test
    fun `dark text stays readable on every dark surface`() {
        for ((name, surface) in darkSurfaces) {
            assertContrast("text on $name", dark.onSurface, surface, MIN_TEXT_CONTRAST)
            assertContrast("secondary text on $name", dark.onSurfaceVariant, surface, MIN_TEXT_CONTRAST)
            assertContrast("primary on $name", dark.primary, surface, MIN_TEXT_CONTRAST)
            assertContrast("error on $name", dark.error, surface, MIN_TEXT_CONTRAST)
        }
    }

    @Test
    fun `dark containers keep their text readable`() {
        assertContrast("on primary", dark.onPrimary, dark.primary, MIN_TEXT_CONTRAST)
        assertContrast("primary container", dark.onPrimaryContainer, dark.primaryContainer, MIN_TEXT_CONTRAST)
        assertContrast("secondary container", dark.onSecondaryContainer, dark.secondaryContainer, MIN_TEXT_CONTRAST)
        assertContrast("tertiary container", dark.onTertiaryContainer, dark.tertiaryContainer, MIN_TEXT_CONTRAST)
        assertContrast("error container", dark.onErrorContainer, dark.errorContainer, MIN_TEXT_CONTRAST)
    }

    @Test
    fun `dark outlines and the light cell borders stay visible on the dark page`() {
        for ((name, surface) in darkSurfaces) {
            assertContrast("outline on $name", dark.outline, surface, MIN_BORDER_CONTRAST)
            assertContrast("outline variant on $name", dark.outlineVariant, surface, MIN_BORDER_CONTRAST)
        }
        assertContrast("light cell border on the dark page", scheme.outline, dark.background, MIN_BORDER_CONTRAST)
    }

    /** The amber bar takes the light scheme in both themes (BoardAdultBar): its tabs are checked on it. */
    @Test
    fun `the caregiver mode bar stays readable and its tabs stay visible`() {
        assertContrast("content", CaregiverModeContent, CaregiverModeBackground, MIN_TEXT_CONTRAST)
        for (edge in listOf(scheme.outline, scheme.primary)) {
            assertContrast("$edge", edge, CaregiverModeBackground, MIN_BORDER_CONTRAST)
        }
    }
}
