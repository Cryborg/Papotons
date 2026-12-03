package com.wobblebot.papotons.ui.board

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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

/** The keys that press a button, as foundation's `clickable` reads them. */
private val ACTIVATION_KEYS = setOf(Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar)

/**
 * The current sentence, « ? » that ends it as a question, and its erase buttons, as tall as the top bar.
 * Touching the sentence says it: no separate button, which would squeeze one more target next to its neighbours.
 * A long press, even on an empty line, opens or closes the sentences already said; while they are open,
 * touching the line closes them without saying anything.
 */
@Composable
fun MessageBar(
    words: ImmutableList<SentenceToken>,
    onSpeak: () -> Unit,
    isHistoryOpen: Boolean,
    onToggleHistory: () -> Unit,
    onAskQuestion: () -> Unit,
    hasQuestionButton: Boolean,
    onDeleteLastWord: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasWords = words.isNotEmpty()
    val tapLabel = stringResource(if (isHistoryOpen) R.string.sentence_history_close else R.string.message_speak)
    val openHistoryLabel = stringResource(R.string.sentence_history_open)
    val openHistoryState = stringResource(R.string.sentence_history_shown)
    val canTap = hasWords || isHistoryOpen
    val onTap = if (isHistoryOpen) onToggleHistory else onSpeak
    val interactionSource = remember { MutableInteractionSource() }
    // Read by the gesture without restarting it: a recomposition mid-press must not cut a long press.
    val currentCanTap by rememberUpdatedState(canTap)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnToggleHistory by rememberUpdatedState(onToggleHistory)
    var isKeyLongPress by remember { mutableStateOf(false) }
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
                modifier = Modifier
                    // At least one target wide, kept by the home and « ? » thresholds of `BoardTopBar`.
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(top = barMetrics.topPadding, bottom = barMetrics.bottomPadding)
                    // Not a `clickable`, which would offer an empty line a tap that does nothing: TalkBack reads
                    // the whole sentence, then the actions set here; the keys a `clickable` handles are handled
                    // below, a long key press opening the sentences already said as a long touch does.
                    .semantics(mergeDescendants = true) {
                        contentDescription = sentence
                        role = Role.Button
                        if (canTap) {
                            onClick(label = tapLabel) {
                                onTap()
                                true
                            }
                        }
                        if (isHistoryOpen) {
                            stateDescription = openHistoryState
                        } else {
                            onLongClick(label = openHistoryLabel) {
                                onToggleHistory()
                                true
                            }
                        }
                    }
                    .clip(BoardCardShape)
                    .indication(interactionSource, ripple())
                    .onKeyEvent { event ->
                        if (event.key !in ACTIVATION_KEYS) return@onKeyEvent false
                        // Acts on the release only: opened on the long press, the list would take the focus and
                        // the release would choose its first sentence in place of the line.
                        when (event.type) {
                            KeyEventType.KeyDown -> {
                                if (event.nativeKeyEvent.repeatCount == 0) isKeyLongPress = false
                                if (event.nativeKeyEvent.isLongPress) isKeyLongPress = true
                            }
                            KeyEventType.KeyUp -> when {
                                isKeyLongPress -> currentOnToggleHistory()
                                currentCanTap -> currentOnTap()
                            }
                        }
                        true
                    }
                    .focusable(interactionSource = interactionSource)
                    .pointerInput(interactionSource) {
                        detectTapGestures(
                            onPress = { offset ->
                                val press = PressInteraction.Press(offset)
                                interactionSource.emit(press)
                                interactionSource.emit(if (tryAwaitRelease()) PressInteraction.Release(press) else PressInteraction.Cancel(press))
                            },
                            onTap = { if (currentCanTap) currentOnTap() },
                            onLongPress = { currentOnToggleHistory() },
                        )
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
        items(words) { word -> SentenceWord(word, isCompact, Modifier.fillMaxHeight()) }
    }
}

/** A word as the sentence line shows it, there and in the sentences already said: the same size in both. */
@Composable
internal fun SentenceWord(word: SentenceToken, isCompact: Boolean, modifier: Modifier) {
    if (isCompact) CompactSentenceWordCard(word, modifier) else SentenceWordCard(word, modifier)
}

/** Comme dans une case : picto dessus, mot centré dessous. */
@Composable
private fun SentenceWordCard(word: SentenceToken, modifier: Modifier) {
    Column(
        modifier = modifier.padding(vertical = WORD_VERTICAL_PADDING),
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
private fun CompactSentenceWordCard(word: SentenceToken, modifier: Modifier) {
    Row(
        modifier = modifier.padding(vertical = WORD_VERTICAL_PADDING),
        horizontalArrangement = Arrangement.spacedBy(COMPACT_WORD_PICTURE_SPACING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (picture in word.pictures) {
            CellPicture(picture, Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
        }
        Text(text = word.text, style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
    }
}
