package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wobblebot.papotons.R
import com.wobblebot.papotons.grammar.SentenceToken
import com.wobblebot.papotons.grammar.sentenceText
import com.wobblebot.papotons.ui.theme.LightCellColors
import kotlinx.collections.immutable.ImmutableList

private val SENTENCE_CONTENT_PADDING = 12.dp
private val WORD_VERTICAL_PADDING = 4.dp
private val WORD_SPACING = 12.dp
private val COMPACT_WORD_PICTURE_SPACING = 4.dp

/**
 * The current sentence, « ? » that ends it as a question, and its erase buttons, as tall as the top bar.
 * Touching the sentence says it: no separate button, which would squeeze one more target next to its neighbours.
 */
@Composable
fun MessageBar(
    words: ImmutableList<SentenceToken>,
    onSpeak: () -> Unit,
    onAskQuestion: () -> Unit,
    hasQuestionButton: Boolean,
    onDeleteLastWord: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasWords = words.isNotEmpty()
    val speakLabel = stringResource(R.string.message_speak)
    val hint = stringResource(R.string.message_hint)
    // LazyRow ne compose que les mots visibles : TalkBack lirait une phrase tronquée.
    val sentence = if (hasWords) sentenceText(words) else hint
    val barMetrics = childBarMetrics()
    Row(
        modifier = modifier.fillMaxHeight(),
        horizontalArrangement = Arrangement.spacedBy(TARGET_SPACING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The sentence holds pictograms: light, like the cells.
        LightCellColors {
            Surface(
                onClick = onSpeak,
                enabled = hasWords,
                modifier = Modifier
                    // At least one target wide, kept by the home and « ? » thresholds of `BoardTopBar`.
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(top = barMetrics.topPadding, bottom = barMetrics.bottomPadding)
                    // TalkBack lit toute la phrase, puis annonce l'action « Dire la phrase ».
                    .semantics {
                        contentDescription = sentence
                        // `Surface(onClick)` ne donne aucun rôle : sans lui, TalkBack ne dit pas « bouton ».
                        role = Role.Button
                        // L'action porte elle-même la parole, sans dépendre de sa fusion avec le `clickable` de
                        // la Surface : TalkBack et le contacteur disent la phrase (vérifié par le test instrumenté).
                        onClick(label = speakLabel) {
                            onSpeak()
                            true
                        }
                    },
                shape = BoardCardShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(BOARD_CARD_BORDER_WIDTH, MaterialTheme.colorScheme.outline),
            ) {
                if (hasWords) {
                    SentenceWords(words, isCompact = barMetrics.isCompact)
                } else {
                    Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = SENTENCE_CONTENT_PADDING)) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        if (hasQuestionButton) {
            ChildIconButton(painterResource(R.drawable.ic_question_mark), stringResource(R.string.message_question), onAskQuestion, enabled = hasWords)
        }
        ChildIconButton(painterResource(R.drawable.ic_backspace), stringResource(R.string.message_delete_last), onDeleteLastWord, enabled = hasWords)
        ChildIconButton(painterResource(R.drawable.ic_clear), stringResource(R.string.message_clear), onClear, enabled = hasWords)
    }
}

@Composable
private fun SentenceWords(words: ImmutableList<SentenceToken>, isCompact: Boolean) {
    val listState = rememberLazyListState()
    var width by remember { mutableIntStateOf(0) }
    // Le dernier mot reste toujours visible : quand il change sur place (« je » → « j'ai »), et quand
    // la phrase rétrécit (boutons d'un dossier, alerte de voix), qui garderait sinon le début.
    LaunchedEffect(words, width) {
        listState.animateScrollToItem(words.lastIndex)
    }
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { width = it.width },
        contentPadding = PaddingValues(horizontal = SENTENCE_CONTENT_PADDING),
        horizontalArrangement = Arrangement.spacedBy(WORD_SPACING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(words) { word -> if (isCompact) CompactSentenceWordCard(word) else SentenceWordCard(word) }
    }
}

/** Comme dans une case : picto dessus, mot centré dessous. */
@Composable
private fun SentenceWordCard(word: SentenceToken) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .padding(vertical = WORD_VERTICAL_PADDING),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Le picto prend la hauteur que le mot lui laisse : une police agrandie le rapetisse au lieu
        // de couper le mot. Un mot sans picto garde sa ligne, celle des autres mots.
        Row(modifier = Modifier.weight(1f)) {
            for (picture in word.pictures) {
                CellPicture(picture, Modifier.aspectRatio(1f, matchHeightConstraintsFirst = true))
            }
        }
        Text(text = word.text, style = MaterialTheme.typography.titleLarge, maxLines = 1, softWrap = false)
    }
}

/** Barre basse : picto devant le mot, sur une ligne. Dessus, il ne resterait au picto que quelques dp. */
@Composable
private fun CompactSentenceWordCard(word: SentenceToken) {
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .padding(vertical = WORD_VERTICAL_PADDING),
        horizontalArrangement = Arrangement.spacedBy(COMPACT_WORD_PICTURE_SPACING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (picture in word.pictures) {
            CellPicture(picture, Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
        }
        Text(text = word.text, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
    }
}
