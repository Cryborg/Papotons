package com.wobblebot.papotons.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.wobblebot.papotons.domain.WordCategory

// Thème clair et contrasté : les grilles de communication se lisent mieux sur fond clair.
internal val PapotonsLightColorScheme = lightColorScheme(
    primary = Color(0xFF1F5FAD),
    onPrimary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF1A1A1A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1A1A),
    // Case mot et fond de la barre de message.
    surfaceVariant = Color(0xFFEEF2F7),
    onSurfaceVariant = Color(0xFF4A4A4A),
    // Contour des cases : au moins 3:1 sur la page et sur chacun des fonds de catégorie.
    outline = Color(0xFF5F6875),
    // Case dossier sans catégorie.
    // Also the Settings notice of reset preferences.
    secondaryContainer = Color(0xFFFFE7A8),
    onSecondaryContainer = Color(0xFF3B2C00),
    // Alerte « voix indisponible ».
    error = Color(0xFFB3261E),
    // Settings notice of lost caregivers.
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
    // Réglages : pastilles des grilles et carte de l'utilisateur ouvert (sinon les violets par défaut de Material).
    primaryContainer = Color(0xFFDCE8F7),
    onPrimaryContainer = Color(0xFF0B2E57),
    // Réglages : pastilles des personnes (utilisateurs, accompagnants).
    tertiaryContainer = Color(0xFFE6DFF6),
    onTertiaryContainer = Color(0xFF33256B),
    // Fonds des Card et des feuilles de Material : gris bleutés de la palette, pas les violets par défaut.
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F9FC),
    surfaceContainer = Color(0xFFF1F4F9),
    surfaceContainerHigh = Color(0xFFEBEFF5),
    surfaceContainerHighest = Color(0xFFE4E9F0),
    // Contour des OutlinedButton : au moins 3:1 sur blanc et sur le fond gris des Réglages (frontière d'un contrôle).
    outlineVariant = Color(0xFF7E8693),
)

// Same roles as the light one. What carries a pictogram stays light (LightCellColors): the black
// strokes of the ARASAAC pictograms would vanish on a dark background.
internal val PapotonsDarkColorScheme = darkColorScheme(
    primary = Color(0xFFA8C8F0),
    onPrimary = Color(0xFF0B2E57),
    background = Color(0xFF15181C),
    onBackground = Color(0xFFE8EAED),
    surface = Color(0xFF15181C),
    onSurface = Color(0xFFE8EAED),
    surfaceVariant = Color(0xFF2B3038),
    onSurfaceVariant = Color(0xFFC3C8D0),
    outline = Color(0xFF8B95A2),
    secondaryContainer = Color(0xFF5C4700),
    onSecondaryContainer = Color(0xFFFFE7A8),
    error = Color(0xFFFFB4AB),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFFFDAD6),
    primaryContainer = Color(0xFF1F4673),
    onPrimaryContainer = Color(0xFFDCE8F7),
    tertiaryContainer = Color(0xFF463A72),
    onTertiaryContainer = Color(0xFFE6DFF6),
    surfaceContainerLowest = Color(0xFF101215),
    surfaceContainerLow = Color(0xFF1A1D22),
    surfaceContainer = Color(0xFF1E2227),
    surfaceContainerHigh = Color(0xFF262A30),
    surfaceContainerHighest = Color(0xFF30353C),
    outlineVariant = Color(0xFF8B95A2),
)

// Code couleur de Goossens modifié (Fitzgerald) : un fond par catégorie de mot. Pastels clairs,
// pour que le libellé (onSurface) reste au-dessus de 4,5:1 et le contour au-dessus de 3:1.
private val PeopleBackground = Color(0xFFFFF1A8)
private val VerbBackground = Color(0xFFCDEFC2)
private val DescriptorBackground = Color(0xFFCBE2FA)
private val NounBackground = Color(0xFFFFD9B0)
private val SocialBackground = Color(0xFFF8CFE3)
private val QuestionBackground = Color(0xFFE2D3F5)
private val NegationBackground = Color(0xFFF7C4BF)
private val LittleWordBackground = Color(0xFFECEFF2)

// Barre du bas en mode accompagnant : fixes, hors du schéma clair ou sombre, car elles signalent le
// mode et non le thème. Contenu à 4,5:1 au moins, contours des onglets à 3:1 (ThemeColorsTest).
val CaregiverModeBackground = Color(0xFFFFC94D)
val CaregiverModeContent = Color(0xFF2E2100)

/** Fond d'une case selon la catégorie de son mot (lu aussi par tools/arasaac pour sa planche). */
fun wordCategoryBackground(category: WordCategory): Color = when (category) {
    WordCategory.PEOPLE -> PeopleBackground
    WordCategory.VERB -> VerbBackground
    WordCategory.DESCRIPTOR -> DescriptorBackground
    WordCategory.NOUN -> NounBackground
    WordCategory.SOCIAL -> SocialBackground
    WordCategory.QUESTION -> QuestionBackground
    WordCategory.NEGATION -> NegationBackground
    WordCategory.LITTLE_WORD -> LittleWordBackground
}

/** Opacity of a control that does not answer (Material 3's disabled content). */
const val DISABLED_ALPHA = 0.38f

/** The app's theme is dark: read by the windows of full-screen dialogs for their system bar icons. */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

@Composable
fun PapotonsTheme(isDark: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalIsDarkTheme provides isDark) {
        MaterialTheme(colorScheme = if (isDark) PapotonsDarkColorScheme else PapotonsLightColorScheme, content = content)
    }
}

/**
 * The light colours for what carries a pictogram (cells, sentence, keyboard, preview), whatever the
 * theme. Only acts on what reads the scheme inside it (background, label, outline): a pictogram drawn
 * straight on the page stays on the dark background.
 */
@Composable
fun LightCellColors(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = PapotonsLightColorScheme, content = content)
}
