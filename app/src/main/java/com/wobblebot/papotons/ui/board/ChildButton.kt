package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.ui.theme.DISABLED_ALPHA

/** Entre deux cibles voisines : un appui qui tremble ne doit pas toucher la voisine. */
internal val TARGET_SPACING = 8.dp

/** La cible minimale d'Android, en largeur : en hauteur, un bouton de l'enfant prend toute la barre. */
internal val CHILD_BUTTON_MIN_WIDTH = 48.dp

/** Sous cette hauteur de fenêtre (téléphone couché, fenêtre basse), la barre de l'enfant se resserre : la borne « compacte » de Material. */
private val COMPACT_WINDOW_HEIGHT = 480.dp

internal fun isCompactHeight(windowHeight: Dp): Boolean = windowHeight < COMPACT_WINDOW_HEIGHT

/**
 * La barre du haut, celle de l'enfant : sa hauteur et la marge de ses cibles (carte de la phrase
 * comprise, toutes de la même hauteur). Hauteur fixe pour une hauteur de fenêtre donnée : ce qui
 * s'affiche ou disparaît dans la barre (boutons d'un dossier, alerte, mots de la phrase) ne doit jamais
 * déplacer la grille, et après publication, changer sa hauteur déplacerait toutes les cases à l'écran
 * (invariant 3). La marge du bas est plus grande qu'en haut : un appui qui dépasse une
 * case du haut de la grille tombe dans le vide, pas sur « Tout effacer », qui vide la phrase sans
 * retour possible.
 */
@Immutable
internal data class ChildBarMetrics(val height: Dp, val topPadding: Dp, val bottomPadding: Dp, val isCompact: Boolean) {
    val targetHeight: Dp get() = height - topPadding - bottomPadding
}

private val REGULAR_CHILD_BAR = ChildBarMetrics(height = 104.dp, topPadding = 6.dp, bottomPadding = 20.dp, isCompact = false)

/** Fenêtre basse : la carte de la phrase garde la cible minimale (48 dp), le reste revient aux cases. */
private val COMPACT_CHILD_BAR = ChildBarMetrics(height = 64.dp, topPadding = 4.dp, bottomPadding = 12.dp, isCompact = true)

/** Fixé par la fenêtre, jamais par l'état : rien ne bouge sous le doigt. */
@Composable
internal fun childBarMetrics(): ChildBarMetrics =
    if (isCompactHeight(LocalWindowInfo.current.containerDpSize.height)) COMPACT_CHILD_BAR else REGULAR_CHILD_BAR

private val CHILD_BUTTON_HORIZONTAL_PADDING = 8.dp

/**
 * Un bouton de la barre de l'enfant : une carte au contour visible, et toute la carte est la cible,
 * ni plus ni moins. L'adulte et l'enfant voient où l'appui compte (planification motrice).
 */
@Composable
internal fun ChildButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val outline = MaterialTheme.colorScheme.outline
    val metrics = childBarMetrics()
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = BoardCardShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        // Désactivé, le contour pâlit avec l'icône : l'état se voit d'un coup d'œil.
        border = BorderStroke(BOARD_CARD_BORDER_WIDTH, if (enabled) outline else outline.copy(alpha = DISABLED_ALPHA)),
        // Le retrait est hors de la carte : la marge n'est pas touchable. `Surface(onClick)` ne pose
        // aucun rôle, contrairement à `IconButton` : TalkBack doit dire « bouton ».
        modifier = modifier
            .fillMaxHeight()
            .padding(top = metrics.topPadding, bottom = metrics.bottomPadding)
            .widthIn(min = CHILD_BUTTON_MIN_WIDTH)
            .semantics { role = Role.Button },
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = CHILD_BUTTON_HORIZONTAL_PADDING),
            content = content,
        )
    }
}

/** [ChildButton] à une icône, qui porte le nom du bouton pour TalkBack. */
@Composable
internal fun ChildIconButton(
    painter: Painter,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    ChildButton(onClick = onClick, enabled = enabled) {
        Icon(painter, contentDescription = label, tint = if (enabled) tint else tint.copy(alpha = DISABLED_ALPHA))
    }
}
