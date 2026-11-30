package com.wobblebot.papotons.ui.board

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R
import com.wobblebot.papotons.speech.SpeechStatus

/**
 * Hauteur fixe : ce qui s'affiche ou disparaît ici (boutons d'un dossier, alerte, mots de la phrase)
 * ne doit jamais déplacer la grille. Après publication, la changer déplacerait toutes les cases à
 * l'écran (invariant 3).
 */
private val TOP_BAR_HEIGHT = 104.dp
private val BAR_HORIZONTAL_PADDING = 8.dp
private val ALERT_ICON_SPACING = 8.dp
private val ALERT_MAX_WIDTH = 200.dp
private const val ALERT_MAX_LINES = 2
/**
 * En dessous, l'alerte n'est plus qu'une icône : écrite, elle ne laisserait presque rien à la phrase
 * (téléphone, écran partagé), et les boutons de la phrase finiraient l'un sur l'autre.
 */
private val WRITTEN_ALERT_MIN_BAR_WIDTH = 720.dp

/**
 * Below (phone in portrait), a folder shows back but not home: with an alert and « ? », the sentence,
 * touched to say it, would soon be narrower than a target. The layout test at the threshold checks it.
 */
internal val BOTH_NAVIGATION_BUTTONS_MIN_BAR_WIDTH = 416.dp

/** Below (zoomed phone), no « ? »: same reason, once home is already gone. */
internal val QUESTION_BUTTON_MIN_BAR_WIDTH = 360.dp

/**
 * The only bar above the grid: navigation, alerts and the current sentence ([message], which shows « ? »
 * when the width allows). Settings are not here, next to the child's buttons, but in the adults' bar
 * ([BoardAdultBar]). No written title: every line saved goes to the cells.
 */
@Composable
fun BoardTopBar(
    canGoBack: Boolean,
    speechStatus: SpeechStatus,
    hasLostBoards: Boolean,
    isMuted: Boolean,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onSpeechAlertClick: () -> Unit,
    onMutedAlertClick: () -> Unit,
    onLostBoardsAlertClick: () -> Unit,
    modifier: Modifier = Modifier,
    message: @Composable RowScope.(hasQuestionButton: Boolean) -> Unit,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(TOP_BAR_HEIGHT)
            .padding(horizontal = BAR_HORIZONTAL_PADDING),
    ) {
        val isAlertWritten = maxWidth >= WRITTEN_ALERT_MIN_BAR_WIDTH
        // Set by the width (window minus side insets), never by the state: nothing moves under the finger.
        // In pixels: in dp, rounding the padding would miss the threshold at some densities.
        val density = LocalDensity.current
        val outerBarWidth = constraints.maxWidth + with(density) { BAR_HORIZONTAL_PADDING.roundToPx() } * 2
        val hasHomeButton = outerBarWidth >= with(density) { BOTH_NAVIGATION_BUTTONS_MIN_BAR_WIDTH.roundToPx() }
        val hasQuestionButton = outerBarWidth >= with(density) { QUESTION_BUTTON_MIN_BAR_WIDTH.roundToPx() }
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canGoBack) {
                ChildIconButton(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.board_back), onBack)
                if (hasHomeButton) ChildIconButton(painterResource(R.drawable.ic_home), stringResource(R.string.board_home), onHome)
            }
            // Alerts sit between navigation and the sentence: when one comes or goes, only the sentence
            // changes width. « ? », the erase buttons and the right edge of the sentence never move under
            // the finger: that is where touching the sentence to say it stays stable.
            for (alert in visibleAlerts(isAlertWritten, speechStatus, isMuted, hasLostBoards)) {
                when (alert) {
                    TopBarAlert.Speech -> SpeechAlert(speechStatus, isAlertWritten, onSpeechAlertClick)
                    // Haut-parleur barré : un appui monte le son, c'est ce qu'il faut même si c'est la
                    // personne elle-même qui le touche.
                    TopBarAlert.Muted -> ChildIconButton(
                        painterResource(R.drawable.ic_volume_off),
                        stringResource(R.string.volume_muted_alert),
                        onMutedAlertClick,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    // Icône propre (dossier barré) : elle ne se confond pas avec l'alerte de voix.
                    TopBarAlert.LostBoards -> ChildIconButton(
                        painterResource(R.drawable.ic_folder_off),
                        stringResource(R.string.lost_boards_alert),
                        onLostBoardsAlertClick,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            message(hasQuestionButton)
        }
    }
}

@Composable
private fun SpeechAlert(speechStatus: SpeechStatus, isWritten: Boolean, onClick: () -> Unit) {
    val alertLabel = stringResource(speechAlertLabel(speechStatus))
    if (isWritten) {
        // Plafonnée : agrandie (police à 200 %), elle prendrait sinon toute la place de la phrase.
        ChildButton(onClick = onClick, modifier = Modifier.widthIn(max = ALERT_MAX_WIDTH)) {
            Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.width(ALERT_ICON_SPACING))
            Text(
                text = alertLabel,
                // Le style qu'imposait `TextButton` : plus compact, deux lignes tiennent dans la carte.
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error,
                maxLines = ALERT_MAX_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        ChildIconButton(painterResource(R.drawable.ic_warning), alertLabel, onClick, tint = MaterialTheme.colorScheme.error)
    }
}

enum class TopBarAlert { Speech, Muted, LostBoards }

/**
 * Les alertes à montrer, dans l'ordre. Barre étroite : la plus importante seule, deux de plus ne
 * laisseraient plus de place aux boutons de la phrase. Par importance : voix en panne (on ne parle
 * plus), son coupé (on parle sans être entendu), voix française manquante (l'appli parle quand
 * même), grilles perdues (pour l'adulte, jusqu'à acquittement). Barre large : toutes, dans un ordre
 * fixe : une alerte ne passe pas devant une autre quand l'état de la voix change.
 */
fun visibleAlerts(isBarWide: Boolean, speechStatus: SpeechStatus, isMuted: Boolean, hasLostBoards: Boolean): List<TopBarAlert> {
    if (isBarWide) {
        return buildList {
            if (speechStatus.needsAttention) add(TopBarAlert.Speech)
            if (isMuted) add(TopBarAlert.Muted)
            if (hasLostBoards) add(TopBarAlert.LostBoards)
        }
    }
    val mostImportant = when {
        speechStatus == SpeechStatus.Unavailable -> TopBarAlert.Speech
        isMuted -> TopBarAlert.Muted
        speechStatus == SpeechStatus.LanguageMissing -> TopBarAlert.Speech
        hasLostBoards -> TopBarAlert.LostBoards
        else -> null
    }
    return listOfNotNull(mostImportant)
}

/** Deux pannes, deux textes : une voix à installer n'est pas un moteur qui ne répond plus. */
@StringRes
fun speechAlertLabel(status: SpeechStatus): Int =
    if (status == SpeechStatus.LanguageMissing) R.string.speech_language_missing else R.string.speech_unavailable
